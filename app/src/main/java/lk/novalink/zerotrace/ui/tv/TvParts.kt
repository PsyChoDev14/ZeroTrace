package lk.novalink.zerotrace.ui.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lk.novalink.zerotrace.ui.theme.ZtSurface2
import lk.novalink.zerotrace.ui.theme.ZtText

internal val TvInk = Color(0xFF0B0B10)
internal val TvInkMuted = Color(0xFF4A4A55)

/** Anything the remote can select: it turns white and grows, so it is obvious from across a room. */
@Composable
internal fun TvFocusable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    container: Color = ZtSurface2,
    grow: Float = 1.06f,
    focusRequester: FocusRequester? = null,
    onFocused: (() -> Unit)? = null,
    content: @Composable (focused: Boolean) -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val hasFocus by source.collectIsFocusedAsState()
    val pressed by source.collectIsPressedAsState()
    val focused = hasFocus || pressed
    val scale by animateFloatAsState(if (focused) grow else 1f, label = "tvScale")
    val color by animateColorAsState(if (focused) Color.White else container, label = "tvColor")
    Box(
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .background(color)
            // Reported at once, not on a later frame: the next key press may already be on its way.
            .onFocusChanged { if (it.isFocused) onFocused?.invoke() }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .clickable(source, indication = null, onClick = onClick)
    ) { content(focused) }
}

@Composable
internal fun TvButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    container: Color = ZtSurface2,
    large: Boolean = false,
    focusRequester: FocusRequester? = null
) {
    TvFocusable(onClick, modifier, RoundedCornerShape(50), container, focusRequester = focusRequester) { focused ->
        val ink = if (focused) TvInk else ZtText
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            // One width for every label, so the button does not resize when Connect becomes Disconnect.
            modifier = if (large) Modifier.width(232.dp).padding(vertical = 16.dp) else Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(if (large) 26.dp else 20.dp))
            Text(text, color = ink, fontSize = if (large) 22.sp else 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}
