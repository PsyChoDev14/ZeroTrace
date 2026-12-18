package lk.novalink.zerotrace.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lk.novalink.zerotrace.ZeroTraceApp
import lk.novalink.zerotrace.core.UpdateManager
import lk.novalink.zerotrace.data.model.DnsProviders
import lk.novalink.zerotrace.data.model.DpiBypassMode
import lk.novalink.zerotrace.data.model.ProxyConfig
import lk.novalink.zerotrace.data.model.SplitTunnelMode
import lk.novalink.zerotrace.ui.theme.ZtBg
import lk.novalink.zerotrace.ui.theme.ZtDanger
import lk.novalink.zerotrace.ui.theme.ZtText
import lk.novalink.zerotrace.ui.theme.ZtTextMuted

private enum class Group(val label: String, val icon: ImageVector, val about: String) {
    DNS("Ad blocking", Icons.Default.Shield, "Who looks up websites and apps for this TV."),
    CONNECTION("Connection", Icons.Default.Bolt, "Change these only if ZeroTrace won't connect, or a device at home is unreachable."),
    APPS("Apps", Icons.Default.Apps, "Which apps on this TV use the VPN."),
    SERVERS("Servers", Icons.Default.Dns, "Servers saved on this TV."),
    HELP("Help", Icons.AutoMirrored.Filled.HelpOutline, "Updates, support and feedback.")
}

private class Choice(
    val title: String,
    val detail: String? = null,
    val checked: Boolean = false,
    val image: ImageBitmap? = null,
    val danger: Boolean = false,
    val key: String = title,
    val onClick: () -> Unit
)

/** Groups on the left, their choices on the right. Moving through the groups shows each one straight away. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TvSettings(
    dns: String, onDns: (String) -> Unit,
    dpi: DpiBypassMode, onDpi: (DpiBypassMode) -> Unit,
    bypassLan: Boolean, onBypassLan: (Boolean) -> Unit,
    splitMode: SplitTunnelMode, onSplitMode: (SplitTunnelMode) -> Unit,
    splitApps: Set<String>, onToggleApp: (String) -> Unit,
    servers: List<ProxyConfig>, onAddServer: () -> Unit, onRemove: (ProxyConfig) -> Unit,
    isConnected: Boolean,
    onUpdates: () -> Unit, onSupport: () -> Unit, onRate: () -> Unit, onFeature: () -> Unit,
    onBack: () -> Unit
) {
    var group by remember { mutableStateOf(Group.DNS) }
    var inChoices by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<String?>(null) }
    val groupFocus = remember { Group.entries.associateWith { FocusRequester() } }
    val choiceFocus = remember { FocusRequester() }
    val apps by ZeroTraceApp.instance.installedAppsRepository.installedApps.collectAsState()

    LaunchedEffect(Unit) { runCatching { groupFocus.getValue(group).requestFocus() } }
    // Back steps out of the choices first, then leaves Settings.
    BackHandler { if (inChoices) runCatching { groupFocus.getValue(group).requestFocus() } else onBack() }

    val choices = when (group) {
        Group.DNS -> DnsProviders.ALL_PROFILES.map { p ->
            val about = when (p) {
                DnsProviders.ADGUARD_ADBLOCK -> "Blocks ads and trackers"
                DnsProviders.CLOUDFLARE_SPEED -> "Fast, no blocking"
                DnsProviders.CLOUDFLARE_SECURITY -> "Blocks scam and malware sites"
                DnsProviders.GOOGLE_DNS -> "Reliable, no blocking"
                DnsProviders.QUAD9_SECURITY -> "Blocks malware sites"
                else -> p.description
            }
            Choice(p.name, about, checked = p.primaryIp == dns) { onDns(p.primaryIp) }
        }
        Group.CONNECTION -> listOf(
            Choice("Standard", "Fastest. Right for most networks.", checked = dpi == DpiBypassMode.OFF) { onDpi(DpiBypassMode.OFF) },
            Choice("Get past network blocks", "Try this if your provider blocks the VPN.", checked = dpi == DpiBypassMode.SMART_FRAGMENT) { onDpi(DpiBypassMode.SMART_FRAGMENT) },
            Choice("Strongest disguise", "For strict networks. Slower.", checked = dpi == DpiBypassMode.DEEP_STEALTH) { onDpi(DpiBypassMode.DEEP_STEALTH) },
            Choice("Reach devices on my network", if (bypassLan) "On. Casting and shared folders keep working." else "Off. Casting and shared folders may stop working.", checked = bypassLan) { onBypassLan(!bypassLan) }
        )
        Group.APPS -> listOf(
            Choice("All apps", "Everything on this TV uses the VPN.", checked = splitMode == SplitTunnelMode.OFF) { onSplitMode(SplitTunnelMode.OFF) },
            Choice("All except chosen apps", "Chosen apps use your normal internet.", checked = splitMode == SplitTunnelMode.EXCLUDE_SELECTED) { onSplitMode(SplitTunnelMode.EXCLUDE_SELECTED) },
            Choice("Only chosen apps", "Everything else uses your normal internet.", checked = splitMode == SplitTunnelMode.INCLUDE_ONLY) { onSplitMode(SplitTunnelMode.INCLUDE_ONLY) }
        ) + if (splitMode == SplitTunnelMode.OFF) emptyList() else apps.filter { !it.isSystemApp }.map { app ->
            Choice(app.appName, checked = app.packageName in splitApps, image = app.iconBitmap, key = app.packageName) { onToggleApp(app.packageName) }
        }
        Group.SERVERS -> listOf(Choice("Add a server", "Paste its link from your phone.") { onAddServer() }) + servers.map { server ->
            val sure = removing == server.id
            Choice(
                server.name, if (sure) "Press again to remove it" else "${server.protocol.name} · press to remove", danger = sure, key = server.id
            ) {
                if (sure) {
                    runCatching { groupFocus.getValue(group).requestFocus() } // the row is about to disappear
                    removing = null
                    onRemove(server)
                } else removing = server.id
            }
        }
        Group.HELP -> listOf(
            Choice("Check for updates", "You have version ${UpdateManager.getCurrentVersionName(LocalContext.current)}.", onClick = onUpdates),
            Choice("Chat with us on WhatsApp", "Opens on your phone.", onClick = onSupport),
            Choice("Rate ZeroTrace", "Tell us how it's working for you.", onClick = onRate),
            Choice("Request a feature", "Send us your idea.", onClick = onFeature)
        )
    }

    val shown = group // the group whose choices are on screen; [group] runs ahead of it until the next frame

    Row(modifier = Modifier.fillMaxSize().background(ZtBg)) {
        Column(
            modifier = Modifier.width(292.dp).fillMaxHeight().background(Color(0xFF101117)).padding(start = TvEdge, end = 20.dp, top = 40.dp, bottom = 27.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("Settings", color = ZtText, fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
            Spacer(Modifier.height(12.dp))
            Group.entries.forEach { g ->
                TvFocusable(
                    onClick = { group = g; runCatching { choiceFocus.requestFocus() } },
                    modifier = Modifier.fillMaxWidth().focusProperties {
                        // A fast Down, Right must not enter the old list as it goes away: that loses focus.
                        right = if (shown == group) choiceFocus else FocusRequester.Cancel
                        if (g == Group.entries.first()) up = FocusRequester.Cancel
                        if (g == Group.entries.last()) down = FocusRequester.Cancel
                    },
                    container = if (g == group) Color(0xFF2A3166) else Color.Transparent, grow = 1.03f,
                    focusRequester = groupFocus.getValue(g), onFocused = { group = g; removing = null }
                ) { focused ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) {
                        Icon(g.icon, contentDescription = null, tint = if (focused) TvInk else if (g == group) ZtText else ZtTextMuted, modifier = Modifier.size(22.dp))
                        Text(g.label, color = if (focused) TvInk else ZtText, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        key(group) {
            // Where Right lands: the current choice, then wherever you left off. That row is always on screen,
            // and moving focus to a row that has scrolled away would crash.
            var entry by remember { mutableStateOf(choices.indexOfFirst { it.checked }.coerceAtLeast(0)) }
            LazyColumn(
                modifier = Modifier.weight(1f).onFocusChanged { inChoices = it.hasFocus },
                contentPadding = PaddingValues(start = 40.dp, end = TvEdge, top = 40.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Text(group.label, color = ZtText, fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
                    Text(
                        if (isConnected && group in listOf(Group.DNS, Group.CONNECTION, Group.APPS)) "${group.about} Changes start the next time you connect." else group.about,
                        color = Color(0xFFA5A6B5), fontSize = 17.sp, lineHeight = 23.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                    )
                }
                itemsIndexed(choices, key = { _, c -> c.key }) { i, choice ->
                    ChoiceRow(
                        choice, if (i == entry.coerceAtMost(choices.lastIndex)) choiceFocus else null,
                        Modifier.focusProperties {
                            left = groupFocus.getValue(group)
                            right = FocusRequester.Cancel
                            if (i == 0) up = FocusRequester.Cancel
                            if (i == choices.lastIndex) down = FocusRequester.Cancel
                        }
                    ) {
                        entry = i
                        if (removing != null && removing != choice.key) removing = null
                    }
                }
            }
        }
    }
}

@Composable
private fun ChoiceRow(choice: Choice, focusRequester: FocusRequester?, modifier: Modifier, onFocused: () -> Unit) {
    TvFocusable(
        choice.onClick, modifier.fillMaxWidth(), container = Color(0xFF17181F), grow = 1.02f, focusRequester = focusRequester, onFocused = onFocused
    ) { focused ->
        Row(
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            if (choice.image != null) Image(choice.image, contentDescription = null, modifier = Modifier.size(36.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(choice.title, color = if (focused) TvInk else ZtText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (choice.detail != null) Text(
                    choice.detail, color = if (choice.danger) (if (focused) Color(0xFFC0271A) else ZtDanger) else if (focused) TvInkMuted else Color(0xFFA5A6B5),
                    fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            if (choice.checked) Icon(Icons.Default.Check, contentDescription = "Selected", tint = if (focused) TvInk else ZtText, modifier = Modifier.size(24.dp))
        }
    }
}
