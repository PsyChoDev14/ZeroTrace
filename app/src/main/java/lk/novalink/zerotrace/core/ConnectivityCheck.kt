package lk.novalink.zerotrace.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks that real traffic gets through once the tunnel is up. This app's own requests are not
 * excluded from the VPN, so this exercises the same path users' apps take (TUN -> tun2socks ->
 * Xray -> server), DNS included. Without it the app showed "Connected" over a dead tunnel
 * (wrong port, expired plan, server down) and users only saw "nothing loads".
 */
object ConnectivityCheck {
    private val probes = listOf(
        // HTTPS: the app's network security config blocks cleartext, so http:// probes always failed.
        "https://www.gstatic.com/generate_204",
        "https://cp.cloudflare.com/generate_204",
    )

    /**
     * Same result as [probe], capped at [seconds]: over a dead tunnel DNS lookups hang far past the socket
     * timeouts. The abandoned probe just finishes in the background.
     */
    suspend fun CoroutineScope.probeWithin(seconds: Int, probe: () -> String? = { probe(5000) }): String? {
        val running = async(Dispatchers.IO) { probe() }
        // Null means success here, so it must not be confused with withTimeoutOrNull's own null.
        val finished = withTimeoutOrNull(seconds * 1000L) { running.join(); true } ?: false
        return if (finished) running.await() else "No response within ${seconds}s"
    }

    /** Null when traffic flows, otherwise a short reason for the UI and the diagnostic report. */
    fun probe(timeoutMs: Int = 6000): String? {
        var lastError = "no probe ran"
        for (url in probes) {
            try {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = timeoutMs
                    readTimeout = timeoutMs
                    useCaches = false
                    instanceFollowRedirects = false
                }
                try {
                    val code = conn.responseCode
                    if (code in 200..399) return null
                    lastError = "HTTP $code from ${URL(url).host}"
                } finally {
                    conn.disconnect()
                }
            } catch (e: Exception) {
                lastError = "${e.javaClass.simpleName}: ${e.message ?: "no details"}"
            }
        }
        return lastError
    }
}
