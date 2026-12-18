package lk.novalink.zerotrace.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import lk.novalink.zerotrace.core.DeviceKind
import lk.novalink.zerotrace.core.PhoneLinkServer
import lk.novalink.zerotrace.ui.theme.ZtAccent
import lk.novalink.zerotrace.ui.theme.ZtBgElevated
import lk.novalink.zerotrace.ui.theme.ZtBorder
import lk.novalink.zerotrace.ui.theme.ZtText
import lk.novalink.zerotrace.ui.theme.ZtTextMuted
import lk.novalink.zerotrace.util.QrCodeGenerator

/** Opens web links. TVs have no WhatsApp and usually no browser, so there the link is shown as a QR code. */
@Composable
fun rememberLinkOpener(): (String) -> Unit {
    val context = LocalContext.current
    val isTv = remember { DeviceKind.isTv(context) }
    var qrLink by remember { mutableStateOf<String?>(null) }
    qrLink?.let { link ->
        QrDialog("Continue on your phone", "Scan this with your phone's camera.", link, caption = null, onDismiss = { qrLink = null })
    }
    return { url ->
        if (isTv) {
            qrLink = url
        } else {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (e: Exception) {
                Toast.makeText(context, "No app found to open this link", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

/** TV: receive a server or subscription link typed or pasted on a phone. [onText] runs off the main thread. */
@Composable
fun PhoneLinkDialog(onText: (String) -> String, onTypeInstead: () -> Unit, onDismiss: () -> Unit) {
    val address = remember { PhoneLinkServer.lanAddress() }
    val server = remember { PhoneLinkServer(onText) }
    DisposableEffect(server) {
        server.start()
        onDispose { server.stop() }
    }
    val url = address?.let { "http://$it:${server.port}${server.path}" }
    QrDialog(
        title = "Add a server from your phone",
        text = if (url != null) "Connect your phone to the same Wi-Fi, then scan this code and paste your link there."
        else "Connect this TV to Wi-Fi or a network cable first.",
        content = url,
        caption = url,
        onDismiss = onDismiss,
        secondary = "Type it here" to onTypeInstead
    )
}

@Composable
private fun QrDialog(
    title: String,
    text: String,
    content: String?,
    caption: String?,
    onDismiss: () -> Unit,
    secondary: Pair<String, () -> Unit>? = null
) {
    val qr = remember(content) { content?.let { QrCodeGenerator.generateQrBitmap(it)?.asImageBitmap() } }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            modifier = Modifier
                .widthIn(max = 680.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(ZtBgElevated)
                .border(1.dp, ZtBorder, RoundedCornerShape(24.dp))
                .padding(28.dp)
        ) {
            if (qr != null) {
                Image(
                    qr, contentDescription = "QR code",
                    modifier = Modifier.size(220.dp).clip(RoundedCornerShape(16.dp)).background(Color.White).padding(8.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f, fill = false)) {
                Text(title, color = ZtText, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(text, color = ZtTextMuted, fontSize = 15.sp, lineHeight = 21.sp)
                if (caption != null) Text(caption, color = ZtAccent, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onDismiss) { Text("Close", color = ZtText) }
                    if (secondary != null) TextButton(onClick = secondary.second) { Text(secondary.first, color = ZtText) }
                }
            }
        }
    }
}
