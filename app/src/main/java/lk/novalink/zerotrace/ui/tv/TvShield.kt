package lk.novalink.zerotrace.ui.tv

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser

internal enum class ShieldMark { BOLT, CHECK, WARNING }

/** The ZeroTrace shield, drawn so its mark and edge can show the connection state. */
@Composable
internal fun TvShield(tint: Color, mark: ShieldMark, busy: Boolean, modifier: Modifier = Modifier) {
    val outline = remember { path("M32,5 L53,14.5 L53,35 C53,47.5 43,57.5 32,61 C21,57.5 11,47.5 11,35 L11,14.5 Z") }
    val bolt = remember { path("M33.5,19 L43,31 L35.5,31 L38.5,45 L24.5,33.5 L31.5,33.5 Z") }
    val check = remember { path("M22.5,33.5 L29.5,40.5 L42.5,25.5") }
    val light = remember { Path() }
    val measure = remember { PathMeasure().apply { setPath(outline, true) } }
    val progress = if (busy) runningLight() else 0f

    Canvas(modifier) {
        val s = size.minDimension / 64f
        scale(s, s, pivot = Offset.Zero) {
            drawPath(outline, Brush.verticalGradient(listOf(tint.copy(alpha = 0.34f), tint.copy(alpha = 0.04f)), 5f, 61f))
            drawPath(outline, if (busy) tint.copy(alpha = 0.35f) else tint, style = Stroke(1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (busy) {
                val start = progress * measure.length
                val end = start + measure.length * 0.28f
                light.reset()
                measure.getSegment(start, minOf(end, measure.length), light, true)
                if (end > measure.length) measure.getSegment(0f, end - measure.length, light, true)
                drawPath(light, Color.White, style = Stroke(1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            val ink = if (busy) tint.copy(alpha = 0.6f) else Color.White
            when (mark) {
                ShieldMark.BOLT -> drawPath(bolt, ink)
                ShieldMark.CHECK -> drawPath(check, ink, style = Stroke(4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                ShieldMark.WARNING -> {
                    drawLine(ink, Offset(32f, 21f), Offset(32f, 36f), 4f, StrokeCap.Round)
                    drawCircle(ink, 2.4f, Offset(32f, 44f))
                }
            }
        }
    }
}

// Only composed while connecting, so nothing animates while the app sits idle or connected.
@Composable
private fun runningLight(): Float {
    val v by rememberInfiniteTransition(label = "shield").animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "shieldLight")
    return v
}

private fun path(data: String) = PathParser().parsePathString(data).toPath()
