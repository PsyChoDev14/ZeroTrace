package lk.novalink.zerotrace.ui.components

import androidx.compose.foundation.Indication
import androidx.compose.foundation.IndicationInstance
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material.ripple.LocalRippleTheme
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material.ripple.RippleTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** On a TV the focus highlight is the cursor, so it has to be obvious; the default one is barely visible. */
@Composable
fun TvFocusProvider(isTv: Boolean, content: @Composable () -> Unit) {
    if (!isTv) return content()
    CompositionLocalProvider(
        LocalIndication provides TvFocusIndication,
        LocalRippleTheme provides TvRippleTheme, // Material buttons and switches ignore LocalIndication
        content = content
    )
}

private object TvRippleTheme : RippleTheme {
    @Composable override fun defaultColor() = Color.White
    @Composable override fun rippleAlpha() =
        RippleAlpha(draggedAlpha = 0.2f, focusedAlpha = 0.4f, hoveredAlpha = 0.1f, pressedAlpha = 0.3f)
}

private object TvFocusIndication : Indication {
    @Composable
    override fun rememberUpdatedInstance(interactionSource: InteractionSource): IndicationInstance {
        val focused = interactionSource.collectIsFocusedAsState()
        val pressed = interactionSource.collectIsPressedAsState()
        return remember(interactionSource) { Instance(focused, pressed) }
    }

    private class Instance(private val focused: State<Boolean>, private val pressed: State<Boolean>) : IndicationInstance {
        override fun ContentDrawScope.drawIndication() {
            drawContent()
            if (pressed.value) drawRect(Color.White.copy(alpha = 0.12f))
            if (focused.value) {
                val w = 3.dp.toPx()
                drawRoundRect(
                    Color.White, Offset(w / 2, w / 2), Size(size.width - w, size.height - w),
                    CornerRadius(14.dp.toPx()), Stroke(w)
                )
            }
        }
    }
}
