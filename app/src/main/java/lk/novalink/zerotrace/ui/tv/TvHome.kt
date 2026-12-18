package lk.novalink.zerotrace.ui.tv

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import lk.novalink.zerotrace.core.VpnState
import lk.novalink.zerotrace.data.model.ProxyConfig
import lk.novalink.zerotrace.ui.components.ZeroTraceWordmark
import lk.novalink.zerotrace.ui.theme.ZtAccent
import lk.novalink.zerotrace.ui.theme.ZtBg
import lk.novalink.zerotrace.ui.theme.ZtDanger
import lk.novalink.zerotrace.ui.theme.ZtSuccess
import lk.novalink.zerotrace.ui.theme.ZtText
import lk.novalink.zerotrace.ui.theme.ZtTextMuted
import java.util.Locale

/** Keeps content inside the part of the picture every TV shows. */
internal val TvEdge = 48.dp

@Composable
fun TvHome(
    vpnState: VpnState,
    noInternet: Boolean,
    downloadSpeed: Long,
    uploadSpeed: Long,
    servers: List<ProxyConfig>,
    selectedId: String?,
    onToggle: () -> Unit,
    onPickServer: (ProxyConfig) -> Unit,
    onAddServer: () -> Unit,
    onSettings: () -> Unit
) {
    val selected = servers.find { it.id == selectedId }
    val connected = vpnState as? VpnState.Connected
    val busy = vpnState is VpnState.Connecting || vpnState is VpnState.Stopping
    val failed = vpnState is VpnState.Error || (connected != null && noInternet)
    val tint by animateColorAsState(
        when {
            failed -> ZtDanger
            connected != null -> ZtSuccess
            else -> ZtAccent
        }, tween(600), label = "tvTint"
    )

    // Every state uses one line of each, so nothing below moves when the state changes.
    val (title, detail) = when {
        selected == null -> "Add your first server" to "Scan a code with your phone and paste your link there."
        vpnState is VpnState.Connecting -> "Connecting…" to selected.name
        vpnState is VpnState.Stopping -> "Disconnecting…" to selected.name
        vpnState is VpnState.Error -> "Couldn't connect" to vpnState.message
        failed -> "No internet" to "This server isn't working. Choose another one below."
        connected != null -> "You're protected" to "Connected to ${selected.name}"
        else -> "Not protected" to "Press Connect to protect this TV."
    }

    val mainFocus = remember { FocusRequester() }
    LaunchedEffect(selected == null) { runCatching { mainFocus.requestFocus() } }

    Box(
        modifier = Modifier.fillMaxSize().background(ZtBg).drawBehind {
            drawRect(
                Brush.radialGradient(
                    listOf(tint.copy(alpha = 0.30f), tint.copy(alpha = 0.09f), Color.Transparent),
                    center = Offset(size.width * 0.8f, size.height * 0.4f), radius = size.height * 0.95f
                )
            )
        }
    ) {
        TvShield(
            tint = tint, busy = busy,
            mark = if (failed) ShieldMark.WARNING else if (connected != null) ShieldMark.CHECK else ShieldMark.BOLT,
            modifier = Modifier.align(Alignment.TopEnd).offset(x = (-64).dp, y = 92.dp).size(248.dp)
        )

        Column(modifier = Modifier.fillMaxSize().padding(top = 27.dp, bottom = 20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = TvEdge),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
            ) {
                ZeroTraceWordmark(showIcon = false)
                TvButton("Settings", onSettings, icon = Icons.Default.Settings, container = Color.White.copy(alpha = 0.08f))
            }

            Column(modifier = Modifier.weight(1f).padding(start = TvEdge), verticalArrangement = Arrangement.Center) {
                Text(title, color = ZtText, fontSize = 52.sp, lineHeight = 58.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp, maxLines = 1)
                Text(
                    detail, color = Color(0xFFB9B9C4), fontSize = 20.sp, lineHeight = 27.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp).widthIn(max = 560.dp)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(32.dp),
                    modifier = Modifier.padding(top = 24.dp).height(62.dp)
                ) {
                    TvButton(
                        text = when {
                            selected == null -> "Add a server"
                            vpnState is VpnState.Connecting -> "Cancel"
                            connected != null || vpnState is VpnState.Stopping -> "Disconnect"
                            vpnState is VpnState.Error -> "Try again"
                            else -> "Connect"
                        },
                        onClick = if (selected == null) onAddServer else onToggle,
                        icon = if (selected == null) Icons.Default.Add else Icons.Default.PowerSettingsNew,
                        container = if (connected != null || busy) Color.White.copy(alpha = 0.12f) else ZtAccent,
                        large = true,
                        focusRequester = mainFocus
                    )
                    if (connected != null && !failed) SessionNumbers(connected.connectedAt, downloadSpeed, uploadSpeed)
                }
            }

            if (servers.isNotEmpty()) {
                Text("Servers", color = ZtText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = TvEdge))
                ServerRow(servers, selectedId, status = if (connected == null) null else !failed, onPickServer, onAddServer)
            }
        }
    }
}

private const val CARDS_VISIBLE = 4
private val CardGap = 14.dp

/** Exactly four cards fit between the screen margins, and the row only stops on a card edge, so none is cut. */
@Composable
private fun ServerRow(servers: List<ProxyConfig>, selectedId: String?, status: Boolean?, onPick: (ProxyConfig) -> Unit, onAdd: () -> Unit) {
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    fun reveal(i: Int) = scope.launch {
        val first = state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > 0) 1 else 0
        val target = if (i < first) i else if (i >= first + CARDS_VISIBLE) i - CARDS_VISIBLE + 1 else first
        state.animateScrollToItem(target)
    }
    LaunchedEffect(servers.size, selectedId) { reveal(servers.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)) }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val card = (maxWidth - TvEdge * 2 - CardGap * (CARDS_VISIBLE - 1)) / CARDS_VISIBLE
        LazyRow(
            state = state,
            contentPadding = PaddingValues(horizontal = TvEdge, vertical = 12.dp), // room for the focused card to grow
            horizontalArrangement = Arrangement.spacedBy(CardGap),
            // Servers beyond the margins fade away, hinting at more without showing sliced cards.
            modifier = Modifier.fillMaxWidth().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                val edge = (TvEdge - 8.dp).toPx() / size.width
                drawRect(
                    Brush.horizontalGradient(0f to Color.Transparent, edge to Color.Black, 1f - edge to Color.Black, 1f to Color.Transparent),
                    blendMode = BlendMode.DstIn
                )
            }
        ) {
            itemsIndexed(servers, key = { _, it -> it.id }) { i, server ->
                val selected = server.id == selectedId
                ServerCard(server, card, selected, if (selected) status else null, onFocused = { reveal(i) }) { onPick(server) }
            }
            item(key = "add") {
                TvFocusable(onAdd, Modifier.size(card, CardHeight), container = Color.White.copy(alpha = 0.05f), onFocused = { reveal(servers.size) }) { focused ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = if (focused) TvInk else ZtTextMuted, modifier = Modifier.size(22.dp))
                        Text("Add server", color = if (focused) TvInk else ZtText, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

private val CardHeight = 96.dp

/** [working] is null unless this is the server in use. */
@Composable
private fun ServerCard(server: ProxyConfig, width: Dp, isSelected: Boolean, working: Boolean?, onFocused: () -> Unit, onClick: () -> Unit) {
    TvFocusable(
        onClick, Modifier.size(width, CardHeight), container = if (isSelected) Color(0xFF2A3166) else Color(0xFF1A1B22), onFocused = onFocused
    ) { focused ->
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 13.dp), verticalArrangement = Arrangement.SpaceBetween) {
            // Plan names are long, so they get two lines.
            Text(
                server.name, color = if (focused) TvInk else ZtText, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                if (working != null) Box(Modifier.size(8.dp).background(if (working) ZtSuccess else ZtDanger, CircleShape))
                Text(
                    when {
                        working == true -> "Connected"
                        working == false -> "Not working"
                        server.pingMs >= 0 -> "${server.protocol.name} · ${server.pingMs} ms"
                        else -> server.protocol.name
                    },
                    color = if (focused) TvInkMuted else Color(0xFFA5A6B5), fontSize = 14.sp, maxLines = 1, modifier = Modifier.weight(1f)
                )
                if (isSelected) Icon(Icons.Default.Check, contentDescription = "Selected", tint = if (focused) TvInk else ZtText, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun SessionNumbers(connectedAt: Long, down: Long, up: Long) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(connectedAt) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    val s = ((now - connectedAt) / 1000).coerceAtLeast(0)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Number("Time", if (s >= 3600) "%d:%02d:%02d".format(Locale.US, s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(Locale.US, s / 60, s % 60))
        Number("Download", speed(down))
        Number("Upload", speed(up))
    }
}

@Composable
private fun Number(label: String, value: String) {
    Column(modifier = Modifier.width(104.dp)) {
        Text(value, color = ZtText, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, style = TextStyle(fontFeatureSettings = "tnum"))
        Text(label, color = Color(0xFFA5A6B5), fontSize = 14.sp)
    }
}

private fun speed(bytes: Long) = if (bytes >= 1_000_000) "%.1f MB/s".format(Locale.US, bytes / 1e6) else "${bytes / 1000} KB/s"
