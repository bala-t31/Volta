package app.volta.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import android.net.Uri
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import app.volta.BuildConfig
import app.volta.R
import app.volta.util.rememberHaptics
import app.volta.data.BatterySnapshot
import app.volta.data.looksUnstable
import app.volta.ui.components.ChargeCurve
import app.volta.ui.components.IconBadge
import app.volta.ui.components.LiquidBattery
import app.volta.ui.components.Pill
import app.volta.ui.components.RollingText
import app.volta.ui.components.StatTile
import app.volta.ui.components.VoltaCard
import app.volta.ui.theme.Volta
import app.volta.ui.theme.VoltaColors
import app.volta.ui.theme.VoltaType
import app.volta.util.Format
import app.volta.update.UpdateState
import app.volta.ui.components.pressable
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip

/** Shared page layout: large title, then cards, leaving room for the floating tab bar. */
@Composable
fun ScreenList(
    title: String,
    subtitle: String?,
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
            Column(Modifier.padding(start = 4.dp, bottom = 6.dp)) {
                Text(title, style = VoltaType.largeTitle, color = c.textPrimary)
                if (subtitle != null) {
                    Text(subtitle, style = VoltaType.subhead, color = c.textSecondary)
                }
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
    update: UpdateState = UpdateState.None,
    onUpdate: () -> Unit = {},
) {
    val c = Volta.colors
    val subtitle = when {
        s == null -> null
        s.isPluggedIn -> "Charging · ${s.plug.label}"
        else -> "On battery"
    }
    ScreenList(title = "Now", subtitle = subtitle) {
        item(key = "update") {
            AnimatedVisibility(
                visible = update !is UpdateState.None,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                UpdateBanner(update, onUpdate)
            }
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

        item(key = "hero") { HeroCard(s, color) }

        item(key = "curve") {
            AnimatedVisibility(
                visible = s.isPluggedIn && watts.size >= 3,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                VoltaCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Charging power", style = VoltaType.bodyStrong, color = c.textPrimary, modifier = Modifier.weight(1f))
                        Text("Peak ${Format.watts(watts.maxOrNull() ?: 0f)} W", style = VoltaType.caption, color = c.textSecondary)
                    }
                    Spacer(Modifier.height(14.dp))
                    ChargeCurve(watts, color, Modifier.fillMaxWidth().height(110.dp))
                }
            }
        }

        item(key = "live") {
            val tempColor = when {
                s.temperatureC >= 40f -> c.danger
                s.temperatureC >= 37f -> c.warning
                else -> c.textPrimary
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile("Temperature", Format.temp(s.temperatureC), "°C", Modifier.weight(1f), valueColor = tempColor)
                StatTile("Voltage", Format.volts(s.voltageMv), "V", Modifier.weight(1f))
                StatTile("Current", Format.number(s.currentMa), "mA", Modifier.weight(1f))
            }
        }

        item(key = "grid1") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(
                    "Health",
                    s.estimatedHealthPercent?.toString() ?: s.health.label,
                    if (s.estimatedHealthPercent != null) "%" else "",
                    Modifier.weight(1f),
                    footnote = if (s.estimatedHealthPercent != null) "Estimated" else "Reported by Android",
                )
                StatTile(
                    "Cycles",
                    s.cycleCount?.let { Format.number(it) } ?: "—",
                    "",
                    Modifier.weight(1f),
                    footnote = if (s.cycleCount == null) "Needs Android 14+" else "Charge cycles",
                )
            }
        }

        item(key = "grid2") {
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

        item(key = "developer") { DeveloperCard() }
    }
}

/** Shout-out to the developer, with a feedback link to Instagram. */
@Composable
fun DeveloperCard() {
    val c = Volta.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    VoltaCard(Modifier.fillMaxWidth().padding(top = 12.dp), padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.developer),
                contentDescription = "Tanmoy, developer of Volta",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .border(2.dp, c.accent, CircleShape),
            )
            Spacer(Modifier.width(14.dp))
            Column {
                Text("Made with ♥ by", style = VoltaType.caption, color = c.textSecondary)
                Text("Tanmoy", style = VoltaType.title, color = c.textPrimary)
                Text("@bala_t31 · Volta ${BuildConfig.VERSION_NAME}", style = VoltaType.caption, color = c.textSecondary)
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .pressable(onPress = { haptics.click() }) {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(DEVELOPER_INSTAGRAM))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
                .clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(Color(0xFF833AB4), Color(0xFFE1306C), Color(0xFFF77737))))
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Send feedback on Instagram", style = VoltaType.bodyStrong, color = Color.White)
        }
    }
}

const val DEVELOPER_INSTAGRAM = "https://www.instagram.com/bala_t31/"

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
                    Text(action, style = VoltaType.subhead, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun HeroCard(s: BatterySnapshot, color: Color) {
    val c = Volta.colors
    VoltaCard(Modifier.fillMaxWidth(), padding = 22.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LiquidBattery(
                level = s.level,
                charging = s.isPluggedIn && !s.isFull,
                color = color,
                modifier = Modifier.width(74.dp).height(136.dp),
            )
            Spacer(Modifier.width(24.dp))
            Column {
                Row(verticalAlignment = Alignment.Bottom) {
                    RollingText(s.level.toString(), VoltaType.hero, c.textPrimary)
                    Text(
                        "%",
                        style = VoltaType.title,
                        color = c.textSecondary,
                        modifier = Modifier.padding(start = 2.dp, bottom = 14.dp),
                    )
                }
                Text(Format.headline(s), style = VoltaType.bodyStrong, color = c.textPrimary)
                Spacer(Modifier.height(10.dp))
                Box {
                    Pill(
                        text = if (s.isPluggedIn) "${Format.watts(s.watts)} W in" else "${Format.watts(s.watts)} W out",
                        color = if (s.isPluggedIn) color else c.textSecondary,
                        icon = R.drawable.ic_bolt,
                    )
                }
            }
        }
    }
}
