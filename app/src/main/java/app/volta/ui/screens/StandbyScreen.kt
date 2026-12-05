package app.volta.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.text.format.DateFormat
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.volta.data.BatterySnapshot
import app.volta.ui.components.RollingText
import app.volta.ui.components.Ring
import app.volta.ui.theme.DarkVolta
import app.volta.ui.theme.VoltaType
import app.volta.util.Format
import app.volta.util.rememberHaptics
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Nightstand mode: pure black, huge clock, thin battery ring. The content drifts a few
 * dp every minute so OLED screens don't burn in. Tap anywhere to exit.
 */
@Composable
fun StandbyScreen(s: BatterySnapshot?, accent: Color, onExit: () -> Unit) {
    val view = LocalView.current
    val context = LocalContext.current
    val haptics = rememberHaptics()

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        val window = context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            view.keepScreenOn = false
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
    val formatter = remember(pattern) { DateTimeFormatter.ofPattern(pattern) }
    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalTime.now()
            delay(1000L - System.currentTimeMillis() % 1000L)
        }
    }

    val minute = now.minute
    val driftX by animateDpAsState(((minute * 7) % 13 - 6).dp, tween(4000), label = "driftX")
    val driftY by animateDpAsState(((minute * 5) % 11 - 5).dp, tween(4000), label = "driftY")

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(remember { MutableInteractionSource() }, indication = null) {
                haptics.click()
                onExit()
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.offset(x = driftX, y = driftY),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            RollingText(now.format(formatter), VoltaType.clock, Color.White.copy(alpha = 0.92f))
            if (s != null) {
                Spacer(Modifier.size(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring(
                        progress = s.level / 100f,
                        color = if (s.isPluggedIn) accent else Color.White.copy(alpha = 0.7f),
                        track = Color.White.copy(alpha = 0.12f),
                        modifier = Modifier.size(22.dp),
                        width = 3f,
                    )
                    Spacer(Modifier.width(10.dp))
                    val detail = buildString {
                        append("${s.level}%")
                        if (s.isPluggedIn) append("  ·  ${Format.watts(s.watts)} W")
                        append("  ·  ${Format.headline(s)}")
                    }
                    Text(detail, style = VoltaType.subhead, color = DarkVolta.textSecondary)
                }
            }
        }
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
