package lk.novalink.zerotrace.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import hev.sockstun.TProxyService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import lk.novalink.zerotrace.MainActivity
import lk.novalink.zerotrace.R
import lk.novalink.zerotrace.ZeroTraceApp
import lk.novalink.zerotrace.core.VpnState
import lk.novalink.zerotrace.core.VpnTunnelManager
import lk.novalink.zerotrace.core.XrayCoreManager
import lk.novalink.zerotrace.data.model.ProxyConfig
import lk.novalink.zerotrace.parser.ConfigParser

class ZeroTraceVpnService : VpnService() {

    private var vpnInterface: ParcelFileDescriptor? = null
    private val serviceScope = CoroutineScope(Dispatchers.IO + Job())
    private var monitorJob: Job? = null

    private var currentConfig: ProxyConfig? = null
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action

        when (action) {
            ACTION_START -> {
                val app = application as? ZeroTraceApp
                val configRepo = app?.configRepository
                val settingsRepo = app?.settingsRepository

                val configId = intent.getStringExtra(EXTRA_CONFIG_ID)
                currentConfig = if (configId != null) {
                    configRepo?.configs?.value?.find { it.id == configId }
                } else {
                    configRepo?.getSelectedConfig()
                }

                if (currentConfig == null) {
                    val raw = intent.getStringExtra(EXTRA_RAW_CONFIG) ?: ""
                    currentConfig = ConfigParser.parseSingle(raw)
                }

                val bypassLan = settingsRepo?.bypassLan?.value ?: true
                val primaryDns = settingsRepo?.primaryDns?.value ?: "1.1.1.1"

                startVpnTunnel(bypassLan, primaryDns)
                return START_NOT_STICKY
            }

            ACTION_STOP -> {
                stopVpnTunnel()
                return START_NOT_STICKY
            }

            else -> return START_NOT_STICKY
        }
    }

    private fun startVpnTunnel(bypassLan: Boolean, primaryDns: String) {
        val config = currentConfig
        if (config == null) {
            VpnTunnelManager.updateState(VpnState.Error("No valid configuration found"))
            stopSelf()
            return
        }

        try {
            startForeground(NOTIFICATION_ID, buildNotification("Connecting to ${config.name}..."))
            VpnTunnelManager.updateState(VpnState.Connecting)

            val app = application as? ZeroTraceApp ?: ZeroTraceApp.instance
            val settingsRepo = app.settingsRepository
            val splitMode = settingsRepo.splitTunnelMode.value
            val splitApps = settingsRepo.splitTunnelApps.value

            val dnsProfile = lk.novalink.zerotrace.data.model.DnsProviders.findByPrimaryIp(primaryDns)
            val secondaryDns = dnsProfile?.secondaryIp ?: "8.8.8.8"

            // Configure High-Performance TUN Interface (MTU 1400 for zero 4G/5G carrier fragmentation)
            val builder = Builder()
                .setSession("ZeroTrace - ${config.name}")
                .setMtu(1400)
                .addAddress("10.233.233.2", 24)
                .addDnsServer(primaryDns)
                .addDnsServer(secondaryDns)
                .addRoute("0.0.0.0", 0)

            try {
                builder.addAddress("fd00:1:fd00:1::2", 64)
                builder.addRoute("::", 0)
            } catch (e: Exception) {
                Log.w("ZeroTraceVpnService", "Could not add IPv6 route", e)
            }

            // Split Tunneling Application Routing
            when (splitMode) {
                lk.novalink.zerotrace.data.model.SplitTunnelMode.EXCLUDE_SELECTED -> {
                    for (pkg in splitApps) {
                        try {
                            builder.addDisallowedApplication(pkg)
                        } catch (e: Exception) {
                            Log.w("ZeroTraceVpnService", "Could not disallow package: $pkg", e)
                        }
                    }
                }
                lk.novalink.zerotrace.data.model.SplitTunnelMode.INCLUDE_ONLY -> {
                    val appsToInclude = HashSet(splitApps).apply { add(packageName) }
                    for (pkg in appsToInclude) {
                        try {
                            builder.addAllowedApplication(pkg)
                        } catch (e: Exception) {
                            Log.w("ZeroTraceVpnService", "Could not allow package: $pkg", e)
                        }
                    }
                }
                lk.novalink.zerotrace.data.model.SplitTunnelMode.OFF -> {
                    // Full device tunneling
                }
            }

            // Pre-resolve server domain BEFORE establishing VPN interface so normal network DNS is available
            var resolvedServerIp: String? = null
            if (config.server.isNotEmpty() && !config.server.matches(Regex("^\\d+\\.\\d+\\.\\d+\\.\\d+$"))) {
                try {
                    val future = java.util.concurrent.Executors.newSingleThreadExecutor().submit<String> {
                        java.net.InetAddress.getByName(config.server).hostAddress
                    }
                    resolvedServerIp = future.get(3, java.util.concurrent.TimeUnit.SECONDS)
                    Log.d("ZeroTraceVpnService", "Pre-resolved server domain before TUN establish: ${config.server} -> $resolvedServerIp")
                } catch (e: Exception) {
                    Log.w("ZeroTraceVpnService", "Could not pre-resolve ${config.server} before TUN establish", e)
                }
            }

            vpnInterface = builder.establish()

            if (vpnInterface != null) {
                val tunFd = vpnInterface!!.fd

                // Start native Xray-Core and Tun2socks Bridge
                val dpiMode = settingsRepo.dpiBypassMode.value
                val utlsFp = settingsRepo.utlsFingerprint.value
                val muxOn = settingsRepo.muxEnabled.value
                val fragPkts = settingsRepo.fragmentPackets.value
                val fragLen = settingsRepo.fragmentLength.value
                val fragInt = settingsRepo.fragmentInterval.value

                val success = XrayCoreManager.startEngine(
                    context = this,
                    vpnService = this,
                    config = config,
                    tunFd = tunFd,
                    bypassLan = bypassLan,
                    primaryDns = primaryDns,
                    dpiBypassMode = dpiMode,
                    utlsFingerprint = utlsFp,
                    muxEnabled = muxOn,
                    fragmentPackets = fragPkts,
                    fragmentLength = fragLen,
                    fragmentInterval = fragInt,
                    resolvedServerIp = resolvedServerIp
                )

                if (success) {
                    VpnTunnelManager.updateState(
                        VpnState.Connected(
                            serverName = config.name,
                            serverAddress = "${config.server}:${config.port}"
                        )
                    )
                    startForeground(NOTIFICATION_ID, buildNotification("Connected to ${config.name} • NovaLink LK"))
                    startTrafficMonitor()
                    startConnectivityCheck()
                    registerNetworkCallback()
                    lk.novalink.zerotrace.core.LiveAppTrafficManager.resetSession()
                    lk.novalink.zerotrace.core.LiveAppTrafficManager.startMonitoring(this)
                    lk.novalink.zerotrace.core.TelemetryManager.recordVpnConnected(this, config)
                } else {
                    VpnTunnelManager.updateState(VpnState.Error("Failed to start Xray core"))
                    stopVpnTunnel()
                }
            } else {
                VpnTunnelManager.updateState(VpnState.Error("Failed to establish TUN interface"))
                stopSelf()
            }
        } catch (e: Exception) {
            Log.e("ZeroTraceVpnService", "VPN start failed", e)
            VpnTunnelManager.updateState(VpnState.Error(e.localizedMessage ?: "VPN start failed"))
            stopSelf()
        }
    }

    private var connectivityJob: Job? = null

    private fun startConnectivityCheck() {
        connectivityJob?.cancel()
        VpnTunnelManager.resetConnectivity()
        connectivityJob = serviceScope.launch {
            // Each attempt is capped: over a dead tunnel DNS lookups hang far past the socket timeouts
            // (the warning took ~85s to appear). The abandoned probe just finishes in the background.
            suspend fun attempt(): String? {
                val probe = async(Dispatchers.IO) { lk.novalink.zerotrace.core.ConnectivityCheck.probe(5000) }
                return withTimeoutOrNull(10_000) { listOf(probe.await()) }?.first() ?: "No response within 10s"
            }
            delay(1500) // let tun2socks and Xray finish starting
            var failure = attempt()
            if (failure != null && isActive) {
                delay(3000) // one retry: the first request can race the tunnel coming up
                failure = attempt()
            }
            if (!isActive) return@launch
            if (failure != null) Log.w("ZeroTraceVpnService", "Connectivity check failed: $failure")
            VpnTunnelManager.setConnectivityResult(failure)
        }
    }

    private fun startTrafficMonitor() {
        monitorJob?.cancel()
        val app = application as? ZeroTraceApp
        val statsRepo = app?.trafficStatsRepository

        monitorJob = serviceScope.launch {
            var lastRx = 0L
            var lastTx = 0L
            var latestDownSpeed = 0L
            var latestUpSpeed = 0L
            var heartbeatTick = 0
            // Usage is totalled in memory and saved every 30s: writing SharedPreferences twice a second
            // kept the disk busy for as long as the VPN was on.
            var pendingDown = 0L
            var pendingUp = 0L
            var pendingSeconds = 0
            fun flushStats() {
                if (pendingDown > 0 || pendingUp > 0) statsRepo?.addTraffic(pendingDown, pendingUp)
                statsRepo?.addUptimeSecond(pendingSeconds)
                pendingDown = 0L; pendingUp = 0L; pendingSeconds = 0
            }

            try {
            while (isActive) {
                delay(1000)
                try {
                    val stats = TProxyService.TProxyGetStats()
                    if (stats != null && stats.size >= 2) {
                        val currentRx = stats[0]
                        val currentTx = stats[1]

                        latestDownSpeed = if (lastRx > 0 && currentRx >= lastRx) currentRx - lastRx else 0L
                        latestUpSpeed = if (lastTx > 0 && currentTx >= lastTx) currentTx - lastTx else 0L

                        lastRx = currentRx
                        lastTx = currentTx

                        VpnTunnelManager.updateSpeed(latestDownSpeed, latestUpSpeed)
                        pendingDown += latestDownSpeed
                        pendingUp += latestUpSpeed
                        pendingSeconds++
                        if (pendingSeconds >= 30) flushStats()
                    }

                    // Telemetry heartbeat every 5 min (was 45s): each one wakes the radio, a real battery cost.
                    heartbeatTick++
                    if (heartbeatTick >= 300) {
                        heartbeatTick = 0
                        val activeAppNames = lk.novalink.zerotrace.core.LiveAppTrafficManager.liveApps.value
                            .filter { it.isTunneled && (it.isActiveNow || it.totalSessionBytes > 0) }
                            .map { it.appName }
                        val protocolStr = currentConfig?.protocol?.name?.lowercase() ?: "vpn"
                        val remarkStr = currentConfig?.name ?: "Direct Tunnel"
                        val srvStr = currentConfig?.let { "${it.server}:${it.port}" } ?: ""
                        val uptimeSec = statsRepo?.todayStats?.value?.connectionSeconds ?: 0L

                        lk.novalink.zerotrace.core.TelemetryManager.recordActiveAppsHeartbeat(
                            context = this@ZeroTraceVpnService,
                            protocol = protocolStr,
                            configRemark = remarkStr,
                            serverAddress = srvStr,
                            durationSeconds = uptimeSec,
                            downloadSpeed = latestDownSpeed,
                            uploadSpeed = latestUpSpeed,
                            activeApps = activeAppNames
                        )
                    }
                } catch (e: Throwable) {
                    // Fallback
                }
            }
            } finally {
                flushStats()
            }
        }
    }

    private fun registerNetworkCallback() {
        try {
            connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()

            networkCallback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    Log.d("ZeroTraceVpnService", "Underlying network changed/available: $network")
                }
            }
            connectivityManager?.registerNetworkCallback(request, networkCallback!!)
        } catch (e: Exception) {
            Log.w("ZeroTraceVpnService", "Failed to register network callback", e)
        }
    }

    private fun unregisterNetworkCallback() {
        try {
            networkCallback?.let { connectivityManager?.unregisterNetworkCallback(it) }
            networkCallback = null
        } catch (e: Exception) {
            // ignore
        }
    }

    fun stopVpnTunnel() {
        unregisterNetworkCallback()
        monitorJob?.cancel()
        monitorJob = null
        connectivityJob?.cancel()
        connectivityJob = null
        VpnTunnelManager.resetConnectivity()
        lk.novalink.zerotrace.core.LiveAppTrafficManager.stopMonitoring()

        // 1. Close TUN interface FIRST so any blocking native read on tunFd immediately unblocks
        try {
            vpnInterface?.close()
            vpnInterface = null
        } catch (e: Exception) {
            Log.e("ZeroTraceVpnService", "Error closing vpnInterface", e)
        }

        // 2. Stop native Xray and tun2socks in background coroutine with timeout so Main Thread never deadlocks
        serviceScope.launch {
            try {
                withTimeoutOrNull(2500L) {
                    XrayCoreManager.stopEngine()
                }
            } catch (e: Exception) {
                Log.e("ZeroTraceVpnService", "Error stopping Xray engine", e)
            }
        }

        // 3. Immediately reset speeds, notify state, remove notification, and stop service
        VpnTunnelManager.updateSpeed(0, 0)
        VpnTunnelManager.updateState(VpnState.Disconnected)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopVpnTunnel()
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    override fun onRevoke() {
        stopVpnTunnel()
        super.onRevoke()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.channel_description)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(contentText: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val disconnectIntent = Intent(this, ZeroTraceVpnService::class.java).apply {
            action = ACTION_STOP
        }
        val disconnectPendingIntent = PendingIntent.getService(
            this,
            1,
            disconnectIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_zerotrace_logo)
            .setContentTitle("ZeroTrace • NovaLink LK")
            .setContentText(contentText)
            .setOngoing(true)
            .setContentIntent(openAppPendingIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.action_disconnect),
                disconnectPendingIntent
            )
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        var instance: ZeroTraceVpnService? = null
            private set

        const val ACTION_START = "lk.novalink.zerotrace.action.START_VPN"
        const val ACTION_STOP = "lk.novalink.zerotrace.action.STOP_VPN"

        const val EXTRA_CONFIG_ID = "extra_config_id"
        const val EXTRA_SERVER_NAME = "extra_server_name"
        const val EXTRA_SERVER_HOST = "extra_server_host"
        const val EXTRA_SERVER_PORT = "extra_server_port"
        const val EXTRA_RAW_CONFIG = "extra_raw_config"

        private const val CHANNEL_ID = "zerotrace_vpn_channel"
        private const val NOTIFICATION_ID = 1001
    }
}
