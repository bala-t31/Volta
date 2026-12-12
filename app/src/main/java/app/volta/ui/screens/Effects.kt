package app.volta.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.volta.R
import app.volta.ui.components.IconBadge
import app.volta.ui.components.pressable
import app.volta.ui.theme.Volta
import app.volta.ui.theme.VoltaType
import app.volta.util.rememberHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Full-screen "you just plugged in" moment: rings flow out from the center, then fade. */
@Composable
fun ChargingRipple(level: Int, accent: Color, onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    var visible by remember { mutableStateOf(true) }
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(450), label = "rippleAlpha")
    val boltScale = remember { Animatable(0.4f) }

    LaunchedEffect(Unit) {
        launch { boltScale.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
        progress.animateTo(1f, tween(1700, easing = LinearEasing))
        visible = false
        delay(450)
        onDone()
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha }
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(remember { MutableInteractionSource() }, indication = null) { visible = false },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val maxR = size.maxDimension * 0.75f
            for (i in 0 until 3) {
                val p = (progress.value * 1.25f - i * 0.18f).coerceIn(0f, 1f)
                if (p > 0f) {
                    drawCircle(
                        accent.copy(alpha = (1f - p) * 0.7f),
                        radius = maxR * p,
                        style = Stroke(width = 6.dp.toPx() * (1f - p) + 1f),
                    )
                }
            }
            drawCircle(accent.copy(alpha = 0.18f), radius = 120.dp.toPx() * boltScale.value)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                painterResource(R.drawable.ic_bolt), null, tint = accent,
                modifier = Modifier.size(84.dp).graphicsLayer { scaleX = boltScale.value; scaleY = boltScale.value },
            )
            Spacer(Modifier.height(10.dp))
            Text("Charging · $level%", style = VoltaType.title, color = Color.White)
        }
    }
}

/** Shown once after an update, listing what's new. */
@Composable
fun WhatsNewSheet(version: String, onClose: () -> Unit) {
    val c = Volta.colors
    val haptics = rememberHaptics()
    val items = listOf(
        Triple(R.drawable.ic_moon, "A brand-new Standby", "Landscape, four swipeable pages, flip and neon clocks, and a calm red night mode."),
        Triple(R.drawable.ic_bell, "Calmer notifications", "Fewer pings, one alert at a time, and quiet hours from 11 PM to 7 AM."),
        Triple(R.drawable.ic_bolt, "A little plug-in moment", "A soft ripple and double-tap when you connect a charger."),
        Triple(R.drawable.ic_settings, "Standby presets", "Minimal, Neon, Flip, Night and Liquid — one tap each."),
    )
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(c.card)
                .clickable(remember { MutableInteractionSource() }, indication = null) { }
                .navigationBarsPadding()
                .padding(24.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(40.dp).height(5.dp).clip(CircleShape).background(c.fillMuted))
            Spacer(Modifier.height(18.dp))
            Text("WHAT'S NEW IN $version", style = VoltaType.label, color = c.accent)
            Spacer(Modifier.height(4.dp))
            Text("Volta just got calmer and prettier", style = VoltaType.title, color = c.textPrimary)
            Spacer(Modifier.height(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                items.forEach { (icon, title, text) ->
                    Row(verticalAlignment = Alignment.Top) {
                        IconBadge(icon, c.accent)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(title, style = VoltaType.bodyStrong, color = c.textPrimary)
                            Text(text, style = VoltaType.caption, color = c.textSecondary)
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .pressable(onPress = { haptics.confirm() }, onClick = onClose)
                    .clip(CircleShape)
                    .background(c.accent)
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Continue", style = VoltaType.bodyStrong, color = c.onAccent)
            }
        }
    }
}
