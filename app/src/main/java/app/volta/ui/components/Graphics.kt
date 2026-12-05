package app.volta.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import app.volta.ui.theme.Volta
import app.volta.ui.theme.VoltaMotion
import kotlin.math.PI
import kotlin.math.sin

/** The signature element: a battery that fills with gently moving liquid. */
@Composable
fun LiquidBattery(
    level: Int,
    charging: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val c = Volta.colors
    val fill by animateFloatAsState(level.coerceIn(0, 100) / 100f, VoltaMotion.smooth(), label = "fill")
    val amplitude by animateFloatAsState(if (charging) 1f else 0.3f, VoltaMotion.smooth(), label = "amp")
    val transition = rememberInfiniteTransition(label = "liquid")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(if (charging) 2400 else 7000, easing = LinearEasing)),
        label = "phase",
    )

    Canvas(modifier) {
        val capH = size.height * 0.045f
        val capW = size.width * 0.38f
        val gap = 3.dp.toPx()
        drawRoundRect(
            color = c.textTertiary.copy(alpha = 0.7f),
            topLeft = Offset((size.width - capW) / 2f, 0f),
            size = Size(capW, capH),
            cornerRadius = CornerRadius(capH / 2f),
        )

        val body = Rect(0f, capH + gap, size.width, size.height)
        val bodyPath = Path().apply {
            addRoundRect(RoundRect(body, CornerRadius(size.width * 0.3f)))
        }

        clipPath(bodyPath) {
            drawRect(c.fillMuted.copy(alpha = if (c.isDark) 0.6f else 1f), topLeft = body.topLeft, size = body.size)

            val surface = body.bottom - body.height * fill
            val amp = 4.5.dp.toPx() * amplitude

            fun wave(offset: Float, stretch: Float): Path = Path().apply {
                moveTo(body.left, body.bottom)
                val steps = 36
                for (i in 0..steps) {
                    val t = i / steps.toFloat()
                    val x = body.left + body.width * t
                    val y = surface + sin(phase + offset + t * 2f * PI.toFloat() * stretch) * amp
                    lineTo(x, y)
                }
                lineTo(body.right, body.bottom)
                close()
            }

            drawPath(wave(PI.toFloat(), 1.1f), color.copy(alpha = 0.35f))
            drawPath(
                wave(0f, 1.3f),
                Brush.verticalGradient(
                    listOf(color.copy(alpha = 0.82f), color),
                    startY = surface,
                    endY = body.bottom,
                ),
            )
            // Glassy highlight along the left edge.
            drawRect(
                Brush.horizontalGradient(
                    listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                    startX = body.left,
                    endX = body.left + body.width * 0.35f,
                ),
                topLeft = body.topLeft,
                size = body.size,
            )
        }
        drawPath(bodyPath, c.textPrimary.copy(alpha = 0.08f), style = Stroke(1.dp.toPx()))
    }
}

/** Smooth area chart of charging watts. */
@Composable
fun ChargeCurve(samples: List<Float>, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (samples.size < 2) return@Canvas
        val top = (samples.max() * 1.2f).coerceAtLeast(1f)
        val stepX = size.width / (samples.size - 1)
        val pts = samples.mapIndexed { i, v -> Offset(i * stepX, size.height - (v / top) * size.height) }

        val line = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            for (i in 1 until pts.size) {
                val p0 = pts[i - 1]
                val p1 = pts[i]
                val mid = (p0.x + p1.x) / 2f
                cubicTo(mid, p0.y, mid, p1.y, p1.x, p1.y)
            }
        }
        val area = Path().apply {
            addPath(line)
            lineTo(pts.last().x, size.height)
            lineTo(pts.first().x, size.height)
            close()
        }
        drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.30f), color.copy(alpha = 0f))))
        drawPath(line, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color.copy(alpha = 0.25f), 8.dp.toPx(), pts.last())
        drawCircle(color, 4.dp.toPx(), pts.last())
    }
}

/** Thin progress ring used in Standby and Health. */
@Composable
fun Ring(progress: Float, color: Color, track: Color, modifier: Modifier = Modifier, width: Float = 6f) {
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), VoltaMotion.smooth(), label = "ring")
    Canvas(modifier) {
        val stroke = width.dp.toPx()
        val inset = stroke / 2f
        val arcSize = Size(size.width - stroke, size.height - stroke)
        drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
        drawArc(color, -90f, 360f * animated, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}

/**
 * Battery level over the last 24 hours. Charging stretches are drawn in the accent,
 * discharging in a neutral tone, with hour guides at 0/50/100 %.
 */
@Composable
fun LevelChart(
    points: List<Pair<Long, Int>>,
    charging: List<Boolean>,
    from: Long,
    to: Long,
    accent: Color,
    neutral: Color,
    grid: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val span = (to - from).coerceAtLeast(1L).toFloat()
        for (g in listOf(0f, 0.5f, 1f)) {
            val y = size.height * (1f - g)
            drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
        }
        if (points.size < 2) return@Canvas
        fun pos(i: Int) = Offset(
            ((points[i].first - from) / span).coerceIn(0f, 1f) * size.width,
            size.height * (1f - points[i].second / 100f),
        )
        // Area under the line.
        val area = Path().apply {
            moveTo(pos(0).x, size.height)
            for (i in points.indices) lineTo(pos(i).x, pos(i).y)
            lineTo(pos(points.lastIndex).x, size.height)
            close()
        }
        drawPath(area, Brush.verticalGradient(listOf(neutral.copy(alpha = 0.18f), neutral.copy(alpha = 0f))))
        // Line, colored per segment.
        for (i in 1 until points.size) {
            val c = if (charging.getOrElse(i) { false }) accent else neutral
            drawLine(c, pos(i - 1), pos(i), strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
        }
        val last = pos(points.lastIndex)
        drawCircle(accent.copy(alpha = 0.25f), 7.dp.toPx(), last)
        drawCircle(accent, 3.5.dp.toPx(), last)
    }
}

/** Simple line for the long-term health trend (values in percent or mAh). */
@Composable
fun TrendChart(values: List<Float>, color: Color, grid: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
        if (values.size < 2) return@Canvas
        val min = values.min() * 0.98f
        val max = values.max() * 1.02f
        val range = (max - min).coerceAtLeast(0.001f)
        val step = size.width / (values.size - 1)
        val pts = values.mapIndexed { i, v -> Offset(i * step, size.height - (v - min) / range * size.height) }
        val line = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            for (i in 1 until pts.size) {
                val p0 = pts[i - 1]; val p1 = pts[i]; val mid = (p0.x + p1.x) / 2f
                cubicTo(mid, p0.y, mid, p1.y, p1.x, p1.y)
            }
        }
        drawPath(line, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color, 4.dp.toPx(), pts.last())
    }
}
