package app.volta.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.volta.R
import app.volta.data.BatterySnapshot
import app.volta.data.looksUnstable
import app.volta.update.UpdateState
import app.volta.ui.components.ChargeCurve
import app.volta.ui.components.GlassIconButton
import app.volta.ui.components.IconBadge
import app.volta.ui.components.LiquidBattery
import app.volta.ui.components.Pill
import app.volta.ui.components.RollingText
import app.volta.ui.components.StatTile
import app.volta.ui.components.VoltaCard
import app.volta.ui.components.pressable
import app.volta.ui.theme.Volta
import app.volta.ui.theme.VoltaColors
import app.volta.ui.theme.VoltaType
import app.volta.util.Format

/** Shared page layout: large title (+ optional action), then content above the floating tab bar. */
@Composable
fun ScreenList(
    title: String,
    subtitle: String?,
    action: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val insets = WindowInsets.systemBars.asPaddingValues()
    val c = Volta.colors
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = insets.calculateTopPadding() + 16.dp,
            bottom = insets.calculateBottomPadding() + 112.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "title") {
            Row(Modifier.padding(start = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = VoltaType.largeTitle, color = c.textPrimary)
                    if (subtitle != null) {
                        Text(subtitle, style = VoltaType.subhead, color = c.textSecondary)
                    }
                }
                if (action != null) action()
            }
        }
        content()
    }
}

/** The color that represents the battery's mood right now. */
fun stateColor(s: BatterySnapshot?, c: VoltaColors): Color = when {
    s == null -> c.calmGlow
    s.temperatureC >= 40f -> c.danger
    !s.isPluggedIn && s.level <= 15 -> c.danger
    s.temperatureC >= 37f -> c.warning
    s.isPluggedIn -> c.accent
    else -> c.calmGlow
}

@Composable
fun NowScreen(
    s: BatterySnapshot?,
    watts: List<Float>,
    update: UpdateState,
    onUpdate: () -> Unit,
    screenOnMs: Long,
    lastCycleScreenOnMs: Long,
    chargeLimitOn: Boolean,
    chargeLimit: Int,
    onToggleLimit: () -> Unit,
    onStandby: () -> Unit,
    onSettings: () -> Unit,
) {
    val c = Volta.colors
    val subtitle = when {
        s == null -> null
        s.isPluggedIn -> "Charging · ${s.plug.label}"
        else -> "On battery"
    }
    ScreenList(
        title = "Volta",
        subtitle = subtitle,
        action = { GlassIconButton(R.drawable.ic_settings, "Settings", onSettings, size = 44.dp) },
    ) {
        item(key = "update") {
            AnimatedVisibility(
                visible = update !is UpdateState.None,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) { UpdateBanner(update, onUpdate) }
        }
        if (s == null) {
            item { VoltaCard(Modifier.fillMaxWidth()) { Text("Reading battery…", style = VoltaType.body, color = c.textSecondary) } }
            return@ScreenList
        }
        val color = stateColor(s, c)

        item(key = "unstable") {
            AnimatedVisibility(
                visible = s.isPluggedIn && watts.looksUnstable(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                VoltaCard(Modifier.fillMaxWidth(), padding = 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(R.drawable.ic_bolt, c.warning)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Unstable charging", style = VoltaType.bodyStrong, color = c.textPrimary)
                            Text("Power keeps jumping. Try another cable or charger.", style = VoltaType.caption, color = c.textSecondary)
                        }
                    }
                }
            }
        }

        item(key = "hero") { Hero(s, color) }

        item(key = "controls") {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                QuickControl(R.drawable.ic_moon, "Standby", false, onStandby)
                QuickControl(R.drawable.ic_bolt, "Limit $chargeLimit%", chargeLimitOn, onToggleLimit)
                QuickControl(R.drawable.ic_settings, "Settings", false, onSettings)
            }
        }

        item(key = "spec") { SpecSheet(s) }

        item(key = "curve") {
            AnimatedVisibility(
                visible = s.isPluggedIn && watts.size >= 3,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                VoltaCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("CHARGING POWER", style = VoltaType.label, color = c.textSecondary, modifier = Modifier.weight(1f))
                        Text("Peak ${Format.watts(watts.maxOrNull() ?: 0f)} W", style = VoltaType.caption, color = c.textSecondary)
                    }
                    Spacer(Modifier.height(14.dp))
                    ChargeCurve(watts, color, Modifier.fillMaxWidth().height(110.dp))
                }
            }
        }

        item(key = "screen") {
            AnimatedVisibility(
                visible = !s.isPluggedIn || lastCycleScreenOnMs > 0,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                VoltaCard(Modifier.fillMaxWidth()) {
                    Text(
                        if (s.isPluggedIn) "SCREEN TIME FROM LAST CHARGE" else "SCREEN ON SINCE LAST CHARGE",
                        style = VoltaType.label, color = c.textSecondary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        Format.duration(if (s.isPluggedIn) lastCycleScreenOnMs else screenOnMs),
                        style = VoltaType.bigValue, color = c.textPrimary,
                    )
                    if (!s.isPluggedIn && lastCycleScreenOnMs > 0) {
                        Text(
                            "Your last charge gave ${Format.duration(lastCycleScreenOnMs)} of screen time",
                            style = VoltaType.caption, color = c.textSecondary,
                        )
                    }
                }
            }
        }

        item(key = "details") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(
                    "Capacity",
                    (s.estimatedFullCapacityMah ?: s.designCapacityMah)?.let { Format.number(it) } ?: "—",
                    "mAh",
                    Modifier.weight(1f),
                    footnote = s.designCapacityMah?.let { "Design ${Format.number(it)} mAh" },
                )
                StatTile("Type", s.technology, "", Modifier.weight(1f), footnote = s.plug.label)
            }
        }
    }
}

/** Tesla-style hero: a large glowing battery, thin oversized percentage, status. */
@Composable
private fun Hero(s: BatterySnapshot, color: Color) {
    val c = Volta.colors
    val glow by animateColorAsState(color, tween(900), label = "heroGlow")
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(width = 260.dp, height = 250.dp)
                .drawBehind {
                    drawCircle(
                        Brush.radialGradient(
                            listOf(glow.copy(alpha = if (c.isDark) 0.45f else 0.3f), Color.Transparent),
                            center = Offset(size.width / 2, size.height / 2),
                            radius = size.minDimension * 0.62f,
                        ),
                        radius = size.minDimension * 0.62f,
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            LiquidBattery(
                level = s.level,
                charging = s.isPluggedIn && !s.isFull,
                color = color,
                modifier = Modifier.size(width = 118.dp, height = 220.dp),
            )
        }
        Row(verticalAlignment = Alignment.Bottom) {
            RollingText(s.level.toString(), VoltaType.heroThin, c.textPrimary)
            Text("%", style = VoltaType.title, color = c.textSecondary, modifier = Modifier.padding(start = 4.dp, bottom = 22.dp))
        }
        Text(Format.headline(s), style = VoltaType.bodyStrong, color = c.textPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(
                text = if (s.isPluggedIn) "${Format.watts(s.watts)} W in" else "${Format.watts(s.watts)} W out",
                color = if (s.isPluggedIn) color else c.textSecondary,
                icon = R.drawable.ic_bolt,
            )
            Pill(text = "${Format.temp(s.temperatureC)}°C", color = c.textSecondary, icon = R.drawable.ic_thermo)
        }
    }
}

@Composable
private fun QuickControl(icon: Int, label: String, active: Boolean, onClick: () -> Unit) {
    val c = Volta.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        GlassIconButton(icon, label, onClick, size = 60.dp, active = active)
        Spacer(Modifier.height(6.dp))
        Text(label, style = VoltaType.caption, color = if (active) c.textPrimary else c.textSecondary)
    }
}

/** One quiet card of key numbers separated by hairlines — like a spec sheet. */
@Composable
private fun SpecSheet(s: BatterySnapshot) {
    val c = Volta.colors
    val tempColor = when {
        s.temperatureC >= 40f -> c.danger
        s.temperatureC >= 37f -> c.warning
        else -> c.textPrimary
    }
    VoltaCard(Modifier.fillMaxWidth(), padding = 0.dp) {
        Row(Modifier.fillMaxWidth()) {
            Spec("POWER", Format.watts(s.watts), "W", Modifier.weight(1f))
            Hairline()
            Spec("TEMP", Format.temp(s.temperatureC), "°C", Modifier.weight(1f), tempColor)
            Hairline()
            Spec("VOLTAGE", Format.volts(s.voltageMv), "V", Modifier.weight(1f))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.separator))
        Row(Modifier.fillMaxWidth()) {
            Spec("CURRENT", Format.number(s.currentMa), "mA", Modifier.weight(1f))
            Hairline()
            Spec(
                "HEALTH",
                s.estimatedHealthPercent?.toString() ?: s.health.label,
                if (s.estimatedHealthPercent != null) "%" else "",
                Modifier.weight(1f),
            )
            Hairline()
            Spec("CYCLES", s.cycleCount?.let { Format.number(it) } ?: "—", "", Modifier.weight(1f))
        }
    }
}

@Composable
private fun Spec(label: String, value: String, unit: String, modifier: Modifier, valueColor: Color = Volta.colors.textPrimary) {
    val c = Volta.colors
    val color by animateColorAsState(valueColor, tween(400), label = "spec")
    Column(modifier.padding(vertical = 18.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = VoltaType.label, color = c.textSecondary)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = VoltaType.statValue, color = color, maxLines = 1)
            if (unit.isNotEmpty()) {
                Text(" $unit", style = VoltaType.caption, color = c.textSecondary, modifier = Modifier.padding(bottom = 3.dp))
            }
        }
    }
}

@Composable
private fun Hairline() {
    Box(Modifier.width(1.dp).height(78.dp).background(Volta.colors.separator))
}

@Composable
private fun UpdateBanner(state: UpdateState, onUpdate: () -> Unit) {
    val c = Volta.colors
    val (title, action) = when (state) {
        is UpdateState.Available -> "Volta ${state.update.version} is available" to "Update"
        is UpdateState.Downloading -> "Downloading ${state.update.version}…" to null
        is UpdateState.Ready -> "Volta ${state.update.version} is ready" to "Install"
        UpdateState.None -> "" to null
    }
    VoltaCard(Modifier.fillMaxWidth(), padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(R.drawable.ic_bolt, c.accent)
            Spacer(Modifier.width(12.dp))
            Text(title, style = VoltaType.bodyStrong, color = c.textPrimary, modifier = Modifier.weight(1f))
            if (action != null) {
                Box(
                    Modifier
                        .pressable(onClick = onUpdate)
                        .clip(CircleShape)
                        .background(c.accent)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(action, style = VoltaType.subhead, color = c.onAccent)
                }
            }
        }
    }
}
