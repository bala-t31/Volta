package app.volta.ui.screens

import android.app.Activity
import android.app.AlarmManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.provider.MediaStore
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.volta.R
import app.volta.data.AppSettings
import app.volta.data.BatterySnapshot
import app.volta.data.ClockStyle
import app.volta.data.NightMode
import app.volta.ui.components.BatteryMeter
import app.volta.ui.components.GlassIconButton
import app.volta.ui.components.RollingText
import app.volta.ui.components.Ring
import app.volta.ui.theme.VoltaType
import app.volta.util.Format
import app.volta.util.rememberHaptics
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Colors for Standby. Night mode turns everything deep red so it's easy on sleepy eyes. */
data class StandbyLook(
    val accent: Color,
    val text: Color,
    val subtle: Color,
    val card: Color,
    val track: Color,
    val night: Boolean,
)

private val NightRed = Color(0xFFFF2D20)

fun standbyLook(settings: AppSettings, accent: Color, hour: Int): StandbyLook {
    val night = when (settings.nightMode) {
        NightMode.Always -> true
        NightMode.Auto -> hour >= 22 || hour < 6
        NightMode.Off -> false
    }
    return if (night) {
        StandbyLook(NightRed, NightRed.copy(alpha = 0.92f), NightRed.copy(alpha = 0.5f), Color(0xFF160404), NightRed.copy(alpha = 0.16f), true)
    } else {
        StandbyLook(accent, Color.White.copy(alpha = 0.94f), Color(0xFF8E8E93), Color(0xFF111113), Color.White.copy(alpha = 0.12f), false)
    }
}

@Composable
fun rememberNow(): State<LocalDateTime> = produceState(LocalDateTime.now()) {
    while (true) {
        value = LocalDateTime.now()
        delay(1000L - System.currentTimeMillis() % 1000L)
    }
}

/**
 * iPhone-style StandBy: landscape, four swipeable pages (clock + battery, giant clock,
 * analog, ambient aurora), red night mode, gentle burn-in drift. Tap anywhere to exit.
 */
@Composable
fun StandbyScreen(s: BatterySnapshot?, settings: AppSettings, accent: Color, onExit: () -> Unit) {
    val view = LocalView.current
    val context = LocalContext.current
    val haptics = rememberHaptics()
    var torchOn by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        val window = context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            view.keepScreenOn = false
            controller?.show(WindowInsetsCompat.Type.systemBars())
            if (torchOn) setTorch(context, false)
        }
    }
    DisposableEffect(settings.landscape) {
        val activity = context.findActivity()
        if (settings.landscape) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            if (settings.landscape) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val now by rememberNow()
    val look = standbyLook(settings, accent, now.hour)
    val pager = rememberPagerState(pageCount = { 4 })
    var firstPage by remember { mutableStateOf(true) }
    LaunchedEffect(pager.currentPage) {
        if (firstPage) firstPage = false else haptics.tick()
    }

    val driftX by animateDpAsState(((now.minute * 7) % 13 - 6).dp, tween(4000), label = "driftX")
    val driftY by animateDpAsState(((now.minute * 5) % 11 - 5).dp, tween(4000), label = "driftY")

    val level = s?.level ?: 0
    val charging = s?.isPluggedIn == true
    val headline = s?.let { Format.headline(it) } ?: ""
    val detail = s?.let {
        if (it.isPluggedIn) "${Format.watts(it.watts)} W · ${Format.temp(it.temperatureC)}°C" else "${Format.temp(it.temperatureC)}°C"
    } ?: ""

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(remember { MutableInteractionSource() }, indication = null) {
                        haptics.click()
                        onExit()
                    }
                    .padding(horizontal = 36.dp, vertical = 24.dp)
                    .offset(x = driftX, y = driftY),
                contentAlignment = Alignment.Center,
            ) {
                when (page) {
                    0 -> ClockBatteryPage(level, charging, headline, detail, settings, look, now, 1f)
                    1 -> GiantClockPage(settings, look, now, level, charging)
                    2 -> AnalogPage(level, look, now)
                    else -> AmbientPage(level, charging, headline, look)
                }
            }
        }

        // Page dots
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            repeat(4) { i ->
                val c by animateColorAsState(if (i == pager.currentPage) look.text else look.track, label = "dot")
                Box(Modifier.size(6.dp).clip(CircleShape).background(c))
            }
        }

        if (settings.showShortcuts) {
            Column(
                Modifier.align(Alignment.CenterEnd).navigationBarsPadding().padding(end = 18.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                GlassIconButton(
                    R.drawable.ic_flashlight, "Flashlight",
                    onClick = { torchOn = !torchOn; setTorch(context, torchOn) },
                    size = 52.dp, tint = look.text, active = torchOn,
                )
                GlassIconButton(
                    R.drawable.ic_camera, "Camera",
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    },
                    size = 52.dp, tint = look.text,
                )
            }
        }

        if (settings.dimming > 0) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = settings.dimming / 100f * 0.85f }
                    .background(Color.Black),
            )
        }
    }
}

// ---------------- Page 1: clock + battery widget ----------------

@Composable
fun ClockBatteryPage(
    level: Int,
    charging: Boolean,
    headline: String,
    detail: String,
    settings: AppSettings,
    look: StandbyLook,
    now: LocalDateTime,
    scale: Float,
) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val wide = maxWidth > maxHeight
        if (wide) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1.4f), contentAlignment = Alignment.CenterStart) {
                    ClockBlock(settings, look, now, scale)
                }
                Spacer(Modifier.width((20 * scale).dp))
                BatteryWidget(level, charging, headline, detail, settings, look, scale, Modifier.weight(1f).fillMaxHeight(0.86f))
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                ClockBlock(settings, look, now, scale)
                Spacer(Modifier.height((36 * scale).dp))
                BatteryWidget(level, charging, headline, detail, settings, look, scale, Modifier.fillMaxWidth(0.9f).height((230 * scale).dp))
            }
        }
    }
}

@Composable
private fun ClockBlock(settings: AppSettings, look: StandbyLook, now: LocalDateTime, scale: Float) {
    val context = LocalContext.current
    val timeFmt = remember(settings.use24h) { DateTimeFormatter.ofPattern(if (settings.use24h) "HH:mm" else "h:mm") }
    val dateFmt = remember { DateTimeFormatter.ofPattern("EEE d MMMM") }
    val nextAlarm = remember(now.minute) { nextAlarmText(context, settings.use24h) }
    val clockSp = (64 + settings.clockSize * 1.25f) * scale
    val dateSp = (14 + settings.dateSize * 0.22f) * scale

    Column {
        if (settings.showDate) {
            Text(
                now.format(dateFmt).uppercase(),
                style = VoltaType.label.copy(fontSize = dateSp.sp, lineHeight = (dateSp * 1.3f).sp, letterSpacing = (dateSp * 0.12f).sp),
                color = look.accent,
            )
            Spacer(Modifier.height((4 * scale).dp))
        }
        if (settings.showClock) {
            StyledClock(now.format(timeFmt), settings.clockStyle, clockSp, look)
        }
        if (nextAlarm != null) {
            Spacer(Modifier.height((8 * scale).dp))
            Text("⏰  $nextAlarm", style = VoltaType.subhead.copy(fontSize = (15 * scale).coerceAtLeast(8f).sp), color = look.subtle)
        }
    }
}

@Composable
private fun BatteryWidget(
    level: Int,
    charging: Boolean,
    headline: String,
    detail: String,
    settings: AppSettings,
    look: StandbyLook,
    scale: Float,
    modifier: Modifier,
) {
    Box(
        modifier
            .clip(RoundedCornerShape((34 * scale).dp))
            .background(look.card)
            .padding((18 * scale).dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BatteryMeter(
                style = settings.meter,
                level = level,
                charging = charging,
                color = look.accent,
                track = look.track,
                modifier = Modifier.size((112 * scale).coerceAtLeast(30f).dp),
                text = "$level%",
                textStyle = VoltaType.statValue.copy(fontSize = (22 * scale).coerceAtLeast(8f).sp),
                textColor = look.text,
            )
            Spacer(Modifier.height((12 * scale).dp))
            Text(
                headline,
                style = VoltaType.bodyStrong.copy(fontSize = (16 * scale).coerceAtLeast(7f).sp),
                color = look.text,
                maxLines = 1,
            )
            if (detail.isNotEmpty()) {
                Text(detail, style = VoltaType.caption.copy(fontSize = (13 * scale).coerceAtLeast(6f).sp), color = look.subtle, maxLines = 1)
            }
        }
    }
}

// ---------------- Page 2: giant clock ----------------

@Composable
private fun GiantClockPage(settings: AppSettings, look: StandbyLook, now: LocalDateTime, level: Int, charging: Boolean) {
    val timeFmt = remember(settings.use24h) { DateTimeFormatter.ofPattern(if (settings.use24h) "HH:mm" else "h:mm") }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val target: Dp = minOf(maxHeight * 0.6f, maxWidth * 0.29f)
        val sp = with(LocalDensity.current) { target.toSp().value }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            StyledClock(now.format(timeFmt), settings.clockStyle, sp, look)
            Text(
                "${if (charging) "⚡ " else ""}$level%",
                style = VoltaType.subhead,
                color = look.subtle,
            )
        }
    }
}

// ---------------- Page 3: analog ----------------

@Composable
private fun AnalogPage(level: Int, look: StandbyLook, now: LocalDateTime) {
    val totalSec = now.hour * 3600 + now.minute * 60 + now.second
    // Spring on the second hand gives a soft, watch-like tick.
    val secAngle by animateFloatAsState(totalSec * 6f, spring(dampingRatio = 0.55f, stiffness = 260f), label = "sec")
    val minAngle = (now.minute + now.second / 60f) * 6f
    val hourAngle = ((now.hour % 12) + now.minute / 60f) * 30f

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val d = minOf(maxWidth, maxHeight) * 0.94f
        Box(Modifier.size(d), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2
                val c = center
                drawCircle(look.card, r)
                for (i in 0 until 60) {
                    val a = i * 6f * (PI / 180).toFloat()
                    val major = i % 5 == 0
                    val outer = r * 0.94f
                    val inner = if (major) r * 0.82f else r * 0.89f
                    drawLine(
                        if (major) look.text else look.track,
                        Offset(c.x + sin(a) * inner, c.y - cos(a) * inner),
                        Offset(c.x + sin(a) * outer, c.y - cos(a) * outer),
                        strokeWidth = if (major) r * 0.025f else r * 0.01f,
                        cap = StrokeCap.Round,
                    )
                }
                fun hand(angleDeg: Float, length: Float, width: Float, color: Color, tail: Float = 0f) {
                    val a = angleDeg * (PI / 180).toFloat()
                    drawLine(
                        color,
                        Offset(c.x - sin(a) * tail, c.y + cos(a) * tail),
                        Offset(c.x + sin(a) * length, c.y - cos(a) * length),
                        strokeWidth = width,
                        cap = StrokeCap.Round,
                    )
                }
                hand(hourAngle, r * 0.5f, r * 0.05f, look.text)
                hand(minAngle, r * 0.74f, r * 0.032f, look.text)
                hand(secAngle, r * 0.84f, r * 0.012f, look.accent, tail = r * 0.14f)
                drawCircle(look.accent, r * 0.035f)
                drawCircle(Color.Black, r * 0.014f)
            }
            Column(
                Modifier.offset(y = d * 0.24f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Ring(level / 100f, look.accent, look.track, Modifier.size(d * 0.16f), width = 3f)
                }
                Text("$level%", style = VoltaType.caption, color = look.subtle)
            }
        }
    }
}

// ---------------- Page 4: ambient aurora ----------------

@Composable
private fun AmbientPage(level: Int, charging: Boolean, headline: String, look: StandbyLook) {
    val t = rememberInfiniteTransition(label = "aurora")
    val phase by t.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(22_000, easing = LinearEasing)), label = "auroraPhase")
    val wave by t.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(if (charging) 3_000 else 9_000, easing = LinearEasing)), label = "auroraWave")
    val fill by animateFloatAsState(level / 100f, tween(1200), label = "auroraFill")
    val second = if (look.night) look.accent.copy(alpha = 0.6f) else lerp(look.accent, Color(0xFF0A84FF), 0.55f)
    val third = if (look.night) Color(0xFF7A0A05) else lerp(look.accent, Color(0xFFBF5AF2), 0.5f)

    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(36.dp)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            fun blob(color: Color, cx: Float, cy: Float, radius: Float) {
                drawCircle(
                    Brush.radialGradient(listOf(color.copy(alpha = 0.55f), Color.Transparent), Offset(cx, cy), radius),
                    radius, Offset(cx, cy),
                )
            }
            blob(look.accent, w * (0.3f + 0.15f * cos(phase)), h * (0.35f + 0.18f * sin(phase * 2)), w * 0.55f)
            blob(second, w * (0.7f + 0.15f * sin(phase + 1f)), h * (0.45f + 0.2f * cos(phase + 2f)), w * 0.5f)
            blob(third, w * (0.5f + 0.25f * sin(phase * 0.5f + 3f)), h * (0.75f + 0.1f * cos(phase + 4f)), w * 0.45f)

            // Liquid level rising from the bottom.
            val surface = h - h * fill
            val path = Path().apply {
                moveTo(0f, h)
                val steps = 48
                for (i in 0..steps) {
                    val x = w * i / steps
                    val y = surface + sin(wave + i / steps.toFloat() * 2f * PI.toFloat() * 1.5f) * h * 0.015f
                    lineTo(x, y)
                }
                lineTo(w, h)
                close()
            }
            drawPath(path, Brush.verticalGradient(listOf(look.accent.copy(alpha = 0.22f), look.accent.copy(alpha = 0.05f)), startY = surface, endY = h))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                RollingText("$level", VoltaType.heroThin.copy(fontSize = 120.sp, lineHeight = 120.sp), look.text)
                Text("%", style = VoltaType.title, color = look.subtle, modifier = Modifier.padding(bottom = 24.dp, start = 4.dp))
            }
            Text(headline, style = VoltaType.bodyStrong, color = look.text)
        }
    }
}

// ---------------- Clock styles ----------------

@Composable
fun StyledClock(time: String, style: ClockStyle, sp: Float, look: StandbyLook) {
    val base = VoltaType.clock.copy(fontSize = sp.sp, lineHeight = (sp * 1.02f).sp)
    when (style) {
        ClockStyle.Thin -> RollingText(
            time, base.copy(fontWeight = FontWeight.ExtraLight, letterSpacing = (-sp * 0.05f).sp), look.text,
        )
        ClockStyle.Bold -> RollingText(
            time, base.copy(fontWeight = FontWeight.Black, letterSpacing = (-sp * 0.045f).sp), look.text,
        )
        ClockStyle.Neon -> RollingText(
            time,
            base.copy(
                fontWeight = FontWeight.Light,
                letterSpacing = (-sp * 0.03f).sp,
                shadow = Shadow(color = look.accent, blurRadius = sp * 0.35f),
            ),
            lerp(look.accent, Color.White, if (look.night) 0f else 0.35f),
        )
        ClockStyle.Flip -> FlipClock(time, sp, look)
    }
}

@Composable
private fun FlipClock(time: String, sp: Float, look: StandbyLook) {
    val top = if (look.night) Color(0xFF2A0907) else Color(0xFF2C2C2F)
    val bottom = if (look.night) Color(0xFF1A0503) else Color(0xFF19191B)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((sp * 0.05f).dp)) {
        time.forEachIndexed { index, ch ->
            if (ch == ':') {
                Text(":", style = VoltaType.clock.copy(fontSize = (sp * 0.7f).sp, fontWeight = FontWeight.Bold), color = look.subtle)
            } else {
                androidx.compose.runtime.key(time.length - index) {
                    Box(
                        Modifier
                            .size(width = (sp * 0.68f).dp, height = (sp * 1.02f).dp)
                            .clip(RoundedCornerShape((sp * 0.11f).dp))
                            .background(Brush.verticalGradient(listOf(top, bottom))),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            targetState = ch,
                            transitionSpec = {
                                (slideInVertically(spring(dampingRatio = 0.8f, stiffness = 380f)) { -it / 2 } + fadeIn(tween(180))) togetherWith
                                    (slideOutVertically(spring(dampingRatio = 0.8f, stiffness = 380f)) { it / 2 } + fadeOut(tween(140)))
                            },
                            contentAlignment = Alignment.Center,
                            label = "flip",
                        ) { c ->
                            Text(
                                c.toString(),
                                style = VoltaType.clock.copy(fontSize = (sp * 0.8f).sp, lineHeight = (sp * 0.9f).sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp),
                                color = look.text,
                            )
                        }
                        // The split line across the middle of a flip card.
                        Box(Modifier.fillMaxWidth().height((sp * 0.02f).coerceAtLeast(1f).dp).background(Color.Black.copy(alpha = 0.7f)))
                    }
                }
            }
        }
    }
}

// ---------------- helpers ----------------

private fun nextAlarmText(context: Context, use24h: Boolean): String? {
    val next = context.getSystemService(AlarmManager::class.java)?.nextAlarmClock ?: return null
    val ms = next.triggerTime
    if (ms - System.currentTimeMillis() > 24 * 3_600_000L) return null
    val time = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault())
    return time.format(DateTimeFormatter.ofPattern(if (use24h) "HH:mm" else "h:mm a"))
}

private fun setTorch(context: Context, on: Boolean) {
    runCatching {
        val cm = context.getSystemService(CameraManager::class.java)
        val id = cm.cameraIdList.firstOrNull {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return
        cm.setTorchMode(id, on)
    }
}

private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
