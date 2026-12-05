package app.volta.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import app.volta.data.MeterStyle
import app.volta.ui.theme.VoltaMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Battery meter in one of six styles, used by Standby and the Settings previews.
 * Scales to whatever square size it's given.
 */
@Composable
fun BatteryMeter(
    style: MeterStyle,
    level: Int,
    charging: Boolean,
    color: Color,
    track: Color,
    modifier: Modifier = Modifier,
    text: String? = null,
    textStyle: TextStyle? = null,
    textColor: Color = Color.White,
) {
    val progress by animateFloatAsState(level.coerceIn(0, 100) / 100f, VoltaMotion.smooth(), label = "meter")
    val transition = rememberInfiniteTransition(label = "meterAnim")
    val phase by transition.animateFloat(
        0f, (2 * PI).toFloat(),
        infiniteRepeatable(tween(if (charging) 2600 else 8000, easing = LinearEasing)),
        label = "meterPhase",
    )

    Box(modifier, contentAlignment = Alignment.Center) {
        if (style == MeterStyle.Liquid) {
            LiquidBattery(
                level = level,
                charging = charging,
                color = color,
                modifier = Modifier.fillMaxHeight(0.86f).fillMaxWidth(0.5f),
            )
        } else {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = size.minDimension * 0.06f
                when (style) {
                    MeterStyle.Plain -> drawPlain(progress, color, track, stroke)
                    MeterStyle.Ring -> drawRing(progress, color, track, stroke)
                    MeterStyle.Ticks -> drawTicks(progress, color, track, stroke)
                    MeterStyle.Segments -> drawSegments(progress, color, track, stroke)
                    MeterStyle.Wavy -> drawWavy(progress, color, track, stroke, phase)
                    MeterStyle.Liquid -> Unit
                }
            }
        }
        if (text != null && textStyle != null && style != MeterStyle.Liquid) {
            Text(text, style = textStyle, color = textColor, modifier = Modifier.padding(2.dp))
        }
    }
}

private fun DrawScope.drawPlain(p: Float, color: Color, track: Color, stroke: Float) {
    val inset = stroke / 2
    val r = CornerRadius(size.minDimension * 0.24f)
    drawRoundRect(track, Offset(inset, inset), Size(size.width - stroke, size.height - stroke), r, style = Stroke(stroke))
    // Fill rises from the bottom inside the box.
    val innerH = (size.height - stroke * 3) * p
    drawRoundRect(
        color.copy(alpha = 0.22f),
        Offset(stroke * 1.5f, size.height - stroke * 1.5f - innerH),
        Size(size.width - stroke * 3, innerH),
        CornerRadius(size.minDimension * 0.16f),
    )
    drawRoundRect(color, Offset(inset, inset), Size(size.width - stroke, size.height - stroke), r, style = Stroke(stroke * 0.5f), alpha = 0.6f)
}

private fun DrawScope.drawRing(p: Float, color: Color, track: Color, stroke: Float) {
    val inset = stroke / 2
    val arc = Size(size.width - stroke, size.height - stroke)
    drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
    drawArc(color, -90f, 360f * p, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
}

private fun DrawScope.drawTicks(p: Float, color: Color, track: Color, stroke: Float) {
    val count = 48
    val c = center
    val outer = size.minDimension / 2
    val inner = outer - stroke * 2.2f
    for (i in 0 until count) {
        val a = (i / count.toFloat()) * 2 * PI - PI / 2
        val on = i / count.toFloat() < p
        drawLine(
            if (on) color else track,
            Offset(c.x + cos(a).toFloat() * inner, c.y + sin(a).toFloat() * inner),
            Offset(c.x + cos(a).toFloat() * outer, c.y + sin(a).toFloat() * outer),
            strokeWidth = stroke * 0.45f,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawSegments(p: Float, color: Color, track: Color, stroke: Float) {
    val segments = 10
    val gap = 8f
    val sweep = 360f / segments - gap
    val inset = stroke / 2
    val arc = Size(size.width - stroke, size.height - stroke)
    val filled = p * segments
    for (i in 0 until segments) {
        val start = -90f + i * (360f / segments) + gap / 2
        drawArc(track, start, sweep, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
        val part = (filled - i).coerceIn(0f, 1f)
        if (part > 0f) {
            drawArc(color, start, sweep * part, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
        }
    }
}

private fun DrawScope.drawWavy(p: Float, color: Color, track: Color, stroke: Float, phase: Float) {
    val c = center
    val base = size.minDimension / 2 - stroke * 1.4f
    val amp = stroke * 0.55f
    val waves = 14
    fun path(fraction: Float, moving: Boolean): Path = Path().apply {
        val steps = (240 * fraction).toInt().coerceAtLeast(2)
        for (i in 0..steps) {
            val t = i / 240f
            val a = t * 2 * PI - PI / 2
            val r = base + sin(t * 2 * PI * waves + if (moving) phase else 0f).toFloat() * amp
            val x = c.x + cos(a).toFloat() * r
            val y = c.y + sin(a).toFloat() * r
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
    }
    drawPath(path(1f, false), track, style = Stroke(stroke * 0.7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    if (p > 0.005f) {
        drawPath(path(p, true), color, style = Stroke(stroke * 0.9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
