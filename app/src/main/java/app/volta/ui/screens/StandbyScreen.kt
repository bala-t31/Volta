package app.volta.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.provider.MediaStore
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.volta.R
import app.volta.data.AppSettings
import app.volta.data.BatterySnapshot
import app.volta.ui.components.BatteryMeter
import app.volta.ui.components.GlassIconButton
import app.volta.ui.theme.DarkVolta
import app.volta.ui.theme.VoltaType
import app.volta.util.Format
import app.volta.util.rememberHaptics
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Nightstand mode: pure black, customizable clock, date and battery meter. The content
 * drifts a few dp every minute so OLED screens don't burn in. Tap anywhere to exit.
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

    var minute by remember { mutableStateOf(LocalDateTime.now().minute) }
    LaunchedEffect(Unit) {
        while (true) {
            minute = LocalDateTime.now().minute
            delay(5_000)
        }
    }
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
        Box(Modifier.offset(x = driftX, y = driftY)) {
            StandbyContent(
                settings = settings,
                level = s?.level ?: 0,
                charging = s?.isPluggedIn == true,
                detail = s?.let {
                    buildString {
                        append("${it.level}%")
                        if (it.isPluggedIn) append("  ·  ${Format.watts(it.watts)} W")
                        append("  ·  ${Format.headline(it)}")
                    }
                } ?: "",
                accent = accent,
                scale = 1f,
            )
        }

        if (settings.showShortcuts) {
            Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                GlassIconButton(
                    R.drawable.ic_flashlight, "Flashlight",
                    onClick = { torchOn = !torchOn; setTorch(context, torchOn) },
                    size = 58.dp, tint = Color.White, active = torchOn,
                )
                GlassIconButton(
                    R.drawable.ic_camera, "Camera",
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    },
                    size = 58.dp, tint = Color.White,
                )
            }
        }

        // Screen dimming overlay (doesn't block taps).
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

/** Clock, date and meter — shared by Standby and the Settings preview. */
@Composable
fun StandbyContent(
    settings: AppSettings,
    level: Int,
    charging: Boolean,
    detail: String,
    accent: Color,
    scale: Float,
) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(1000L - System.currentTimeMillis() % 1000L)
        }
    }
    val timeFmt = remember(settings.use24h) { DateTimeFormatter.ofPattern(if (settings.use24h) "HH:mm" else "h:mm") }
    val dateFmt = remember { DateTimeFormatter.ofPattern("EEEE, d MMMM") }

    val clockSp = (60 + settings.clockSize * 1.4f) * scale
    val dateSp = (13 + settings.dateSize * 0.25f) * scale
    val meterDp = (72 * scale).coerceAtLeast(26f)

    Row(verticalAlignment = Alignment.CenterVertically) {
        BatteryMeter(
            style = settings.meter,
            level = level,
            charging = charging,
            color = accent,
            track = Color.White.copy(alpha = 0.14f),
            modifier = Modifier.size(meterDp.dp),
            text = "$level%",
            textStyle = VoltaType.caption.copy(fontSize = (13 * scale).coerceAtLeast(8f).sp),
        )
        if (settings.showClock || settings.showDate) {
            Spacer(Modifier.width((28 * scale).dp))
            Column {
                if (settings.showDate) {
                    Text(
                        now.format(dateFmt),
                        style = VoltaType.subhead.copy(fontSize = dateSp.sp, lineHeight = (dateSp * 1.25f).sp),
                        color = accent,
                    )
                }
                if (settings.showClock) {
                    Text(
                        now.format(timeFmt),
                        style = VoltaType.clock.copy(fontSize = clockSp.sp, lineHeight = (clockSp * 1.02f).sp, letterSpacing = (-clockSp * 0.045f).sp),
                        color = Color.White.copy(alpha = 0.92f),
                    )
                }
                if (detail.isNotEmpty()) {
                    Spacer(Modifier.height((6 * scale).dp))
                    Text(detail, style = VoltaType.subhead.copy(fontSize = (15 * scale).coerceAtLeast(8f).sp), color = DarkVolta.textSecondary)
                }
            }
        }
    }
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
