package lk.novalink.zerotrace.ui.components

import android.os.Build
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import lk.novalink.zerotrace.core.DeviceKind
import lk.novalink.zerotrace.core.Feedback
import lk.novalink.zerotrace.core.UpdateManager
import lk.novalink.zerotrace.data.repository.SettingsRepository
import lk.novalink.zerotrace.ui.theme.ZtAccent
import lk.novalink.zerotrace.ui.theme.ZtBgElevated
import lk.novalink.zerotrace.ui.theme.ZtBorder
import lk.novalink.zerotrace.ui.theme.ZtText
import lk.novalink.zerotrace.ui.theme.ZtTextFaint
import lk.novalink.zerotrace.ui.theme.ZtTextMuted
import lk.novalink.zerotrace.ui.theme.ZtWarn

enum class FeedbackKind { RATING, FEATURE }

/** [onSend] gets a ready WhatsApp link. [onNever] adds "Don't ask again", for when the app raised this itself. */
@Composable
fun FeedbackDialog(kind: FeedbackKind, onSend: (String) -> Unit, onDismiss: () -> Unit, onNever: (() -> Unit)? = null) {
    val context = LocalContext.current
    val device = remember {
        "Android app v${UpdateManager.getCurrentVersionName(context)} · Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL}"
    }
    val rating = kind == FeedbackKind.RATING
    // TVs hand the message over as a QR code, which cannot hold a long text once it is URL-encoded.
    val maxText = remember { if (DeviceKind.isTv(context)) 200 else Feedback.MAX_TEXT }
    var stars by remember { mutableIntStateOf(0) }
    var text by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = ZtBgElevated,
            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().border(1.dp, ZtBorder, RoundedCornerShape(24.dp))
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    if (rating) "How is ZeroTrace working for you?" else "Request a feature",
                    color = ZtText, fontSize = 18.sp, fontWeight = FontWeight.Bold
                )
                if (rating) {
                    Row(modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        for (n in 1..5) {
                            IconButton(onClick = { stars = n }) {
                                Icon(
                                    if (n <= stars) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = if (n == 1) "1 star" else "$n stars",
                                    tint = if (n <= stars) ZtWarn else ZtTextFaint,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }
                } else {
                    Text("What should ZeroTrace do that it doesn't do today?", color = ZtTextMuted, fontSize = 13.sp)
                }
                if (!rating || stars > 0) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it.take(maxText) },
                        placeholder = {
                            Text(
                                when {
                                    !rating -> "Describe your idea"
                                    stars <= 3 -> "What should we fix?"
                                    else -> "Anything to add? (optional)"
                                },
                                color = ZtTextFaint, fontSize = 13.sp
                            )
                        },
                        minLines = 3, maxLines = 5,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ZtAccent, unfocusedBorderColor = ZtBorder,
                            focusedTextColor = ZtText, unfocusedTextColor = ZtText, cursorColor = ZtAccent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text("Opens WhatsApp with your message ready to send to our team.", color = ZtTextFaint, fontSize = 11.5.sp)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onDismiss) { Text(if (onNever != null) "Later" else "Cancel", color = ZtTextMuted) }
                    if (onNever != null) TextButton(onClick = onNever) { Text("Don't ask again", color = ZtTextMuted) }
                    Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                        Button(
                            onClick = {
                                val message = if (rating) Feedback.ratingMessage(stars, text, device) else Feedback.featureMessage(text, device)
                                onSend(Feedback.whatsappUrl(SettingsRepository.WHATSAPP_SUPPORT_URL, message))
                            },
                            enabled = if (rating) stars > 0 else text.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ZtAccent, contentColor = Color.White)
                        ) { Text("Send", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}
