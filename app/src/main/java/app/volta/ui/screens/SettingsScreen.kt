package app.volta.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.volta.BuildConfig
import app.volta.R
import app.volta.data.AppSettings
import app.volta.data.ClockStyle
import app.volta.data.MeterStyle
import app.volta.data.NightMode
import app.volta.data.StandbyPresets
import app.volta.data.ThemeMode
import app.volta.service.MonitorService
import app.volta.ui.components.BatteryMeter
import app.volta.ui.components.GlassIconButton
import app.volta.ui.components.SegmentedControl
import app.volta.ui.components.VoltaCard
import app.volta.ui.components.VoltaSlider
import app.volta.ui.components.VoltaSwitch
import app.volta.ui.components.pressable
import app.volta.ui.theme.AccentOptions
import app.volta.ui.theme.Volta
import app.volta.ui.theme.VoltaMotion
import app.volta.ui.theme.VoltaType
import app.volta.update.UpdateState
import app.volta.util.Export
import app.volta.util.rememberHaptics
import app.volta.volta
import kotlinx.coroutines.launch

const val DEVELOPER_INSTAGRAM = "https://www.instagram.com/bala_t31/"
private const val WEBSITE = "https://getvolta.netlify.app"
private const val GITHUB = "https://github.com/bala-t31/Volta"

@Composable
fun SettingsScreen(
    settings: AppSettings,
    level: Int,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onBack: () -> Unit,
) {
    val c = Volta.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val insets = WindowInsets.systemBars.asPaddingValues()
    var updateMsg by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        Modifier.fillMaxSize().background(c.background),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = insets.calculateTopPadding() + 12.dp,
            bottom = insets.calculateBottomPadding() + 40.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "top") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                GlassIconButton(R.drawable.ic_chevron_left, "Back", onBack, size = 44.dp)
                Spacer(Modifier.width(14.dp))
                Text("Settings", style = VoltaType.largeTitle, color = c.textPrimary)
            }
        }

        // ---------- Appearance ----------
        item(key = "appLabel") { Label("APPEARANCE") }
        item(key = "appearance") {
            VoltaCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                Text("Theme", style = VoltaType.bodyStrong, color = c.textPrimary)
                Spacer(Modifier.height(10.dp))
                SegmentedControl(
                    options = ThemeMode.entries.map { it.label },
                    selected = settings.theme.ordinal,
                    onSelect = { i -> onChange { it.copy(theme = ThemeMode.entries[i]) } },
                )
                Spacer(Modifier.height(20.dp))
                Text("Accent color", style = VoltaType.bodyStrong, color = c.textPrimary)
                Text(AccentOptions.getOrElse(settings.accent) { AccentOptions[0] }.name, style = VoltaType.caption, color = c.textSecondary)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    AccentOptions.forEachIndexed { i, option ->
                        val selected = i == settings.accent
                        val ring by animateFloatAsState(if (selected) 1f else 0f, VoltaMotion.lively(), label = "accent")
                        Box(
                            Modifier
                                .size(38.dp)
                                .pressable(pressedScale = 0.85f, onPress = { haptics.tick() }) { onChange { it.copy(accent = i) } }
                                .border(2.dp, (if (c.isDark) option.dark else option.light).copy(alpha = ring), CircleShape)
                                .padding(5.dp)
                                .clip(CircleShape)
                                .background(if (c.isDark) option.dark else option.light),
                        )
                    }
                }
            }
        }

        // ---------- Standby ----------
        item(key = "sbLabel") { Label("STANDBY") }
        item(key = "sbPreview") {
            StandbyPreview(settings, level)
        }
        item(key = "presets") {
            VoltaCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                Text("Presets", style = VoltaType.bodyStrong, color = c.textPrimary)
                Text("One tap to change the whole look", style = VoltaType.caption, color = c.textSecondary)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StandbyPresets.forEach { preset ->
                        Box(
                            Modifier
                                .pressable(pressedScale = 0.92f, onPress = { haptics.tick() }) { onChange(preset.apply) }
                                .clip(CircleShape)
                                .background(c.fillMuted.copy(alpha = if (c.isDark) 0.7f else 1f))
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        ) {
                            Text(preset.name, style = VoltaType.subhead, color = c.textPrimary)
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text("Clock style", style = VoltaType.bodyStrong, color = c.textPrimary)
                Spacer(Modifier.height(10.dp))
                SegmentedControl(
                    options = ClockStyle.entries.map { it.label },
                    selected = settings.clockStyle.ordinal,
                    onSelect = { i -> onChange { it.copy(clockStyle = ClockStyle.entries[i]) } },
                )
                Spacer(Modifier.height(18.dp))
                Text("Night mode", style = VoltaType.bodyStrong, color = c.textPrimary)
                Text("Turns Standby deep red in the dark. Auto: 10 PM – 6 AM", style = VoltaType.caption, color = c.textSecondary)
                Spacer(Modifier.height(10.dp))
                SegmentedControl(
                    options = NightMode.entries.map { it.label },
                    selected = settings.nightMode.ordinal,
                    onSelect = { i -> onChange { it.copy(nightMode = NightMode.entries[i]) } },
                )
            }
        }
        item(key = "sbBehaviour") {
            VoltaCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                SwitchRow("Landscape", "Rotate sideways like a nightstand clock", settings.landscape) { v -> onChange { it.copy(landscape = v) } }
                Divider()
                SwitchRow("Open when charging", "Starts Standby when you plug in with Volta open", settings.autoStandby) { v -> onChange { it.copy(autoStandby = v) } }
            }
        }
        item(key = "customLabel") { Label("CUSTOMIZE") }
        item(key = "meter") {
            VoltaCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                Text("Meter style", style = VoltaType.bodyStrong, color = c.textPrimary)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MeterStyle.entries.forEach { style ->
                        val selected = style == settings.meter
                        val border by animateColorAsState(if (selected) c.accent else Color.Transparent, label = "meterSel")
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier
                                    .size(76.dp)
                                    .pressable(pressedScale = 0.9f, onPress = { haptics.tick() }) { onChange { it.copy(meter = style) } }
                                    .border(2.dp, border, RoundedCornerShape(22.dp))
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color.Black)
                                    .padding(10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                BatteryMeter(
                                    style = style, level = level, charging = false,
                                    color = c.accent, track = Color.White.copy(alpha = 0.14f),
                                    modifier = Modifier.fillMaxSize(),
                                    text = "$level%", textStyle = VoltaType.caption.copy(fontSize = 11.sp),
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(style.label, style = VoltaType.caption, color = if (selected) c.textPrimary else c.textSecondary)
                        }
                    }
                }
            }
        }
        item(key = "clock") {
            VoltaCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                SwitchRow("Show clock", null, settings.showClock) { v -> onChange { it.copy(showClock = v) } }
                SliderRow("Clock size", settings.clockSize, 20..100, 5, settings.showClock) { v -> onChange { it.copy(clockSize = v) } }
                Divider()
                SwitchRow("24-hour format", null, settings.use24h) { v -> onChange { it.copy(use24h = v) } }
                Divider()
                SwitchRow("Show date", null, settings.showDate) { v -> onChange { it.copy(showDate = v) } }
                SliderRow("Date size", settings.dateSize, 0..100, 5, settings.showDate) { v -> onChange { it.copy(dateSize = v) } }
                Divider()
                SwitchRow("Show shortcuts", "Quick access to Flashlight and Camera", settings.showShortcuts) { v -> onChange { it.copy(showShortcuts = v) } }
                Divider()
                SliderRow("Screen dimming", settings.dimming, 0..80, 5, true) { v -> onChange { it.copy(dimming = v) } }
            }
        }

        // ---------- Notifications ----------
        item(key = "notifLabel") { Label("NOTIFICATIONS") }
        item(key = "notifs") {
            VoltaCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                SwitchRow(
                    "Live notification",
                    "Shows % and watts in the notification shade. Off keeps a simple, still notification.",
                    settings.liveNotification,
                ) { v -> onChange { it.copy(liveNotification = v) } }
                Divider()
                SwitchRow(
                    "Quiet hours",
                    "11 PM – 7 AM: alarms arrive silently, no pop-ups",
                    settings.quietHours,
                ) { v -> onChange { it.copy(quietHours = v) } }
            }
        }

        // ---------- General ----------
        item(key = "genLabel") { Label("GENERAL") }
        item(key = "general") {
            VoltaCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                SwitchRow(
                    "Active monitoring",
                    "Live notification, history, alarms and widgets. Turning this off stops all background recording.",
                    settings.monitoring,
                ) { v ->
                    onChange { it.copy(monitoring = v) }
                    if (v) MonitorService.start(context) else MonitorService.stop(context)
                }
                Divider()
                SwitchRow("Haptics", "Crisp taps on toggles, sliders and buttons", settings.haptics) { v -> onChange { it.copy(haptics = v) } }
            }
        }

        // ---------- Data ----------
        item(key = "dataLabel") { Label("DATA") }
        item(key = "data") {
            VoltaCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                ActionRow("Export history (CSV)", "Charge sessions and battery level history") {
                    scope.launch {
                        runCatching { context.startActivity(Export.historyCsv(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                }
                Divider()
                ActionRow("Check for updates", updateMsg ?: "Volta ${BuildConfig.VERSION_NAME}") {
                    updateMsg = "Checking…"
                    scope.launch {
                        val updater = context.volta.updater
                        runCatching { updater.checkIfDue(force = true) }
                        updateMsg = when (val st = updater.state.value) {
                            is UpdateState.Available -> "Version ${st.update.version} available — see the Now screen"
                            is UpdateState.Downloading -> "Downloading ${st.update.version}…"
                            is UpdateState.Ready -> "Version ${st.update.version} ready to install"
                            UpdateState.None -> "You're on the latest version"
                        }
                    }
                }
            }
        }

        // ---------- About ----------
        item(key = "aboutLabel") { Label("ABOUT") }
        item(key = "about") { AboutCard() }
        item(key = "links") {
            VoltaCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                ActionRow("Website", "getvolta.netlify.app") { open(context, WEBSITE) }
                Divider()
                ActionRow("Source on GitHub", "bala-t31/Volta") { open(context, GITHUB) }
            }
        }
        item(key = "footer") {
            Text(
                "Volta ${BuildConfig.VERSION_NAME} · Free forever. No ads, no account.",
                style = VoltaType.caption, color = c.textTertiary,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

/** Developer shout-out with photo and an Instagram feedback button. */
@Composable
private fun AboutCard() {
    val c = Volta.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    VoltaCard(Modifier.fillMaxWidth(), padding = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.developer),
                contentDescription = "Tanmoy, developer of Volta",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(68.dp)
                    .border(2.dp, c.accent, CircleShape)
                    .padding(3.dp)
                    .clip(CircleShape),
            )
            Spacer(Modifier.width(16.dp))
            Column {
                Text("Made with ♥ by", style = VoltaType.caption, color = c.textSecondary)
                Text("Tanmoy", style = VoltaType.title, color = c.textPrimary)
                Text("@bala_t31", style = VoltaType.caption, color = c.textSecondary)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "Found a bug or have an idea? I read every message.",
            style = VoltaType.caption, color = c.textSecondary,
        )
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .pressable(onPress = { haptics.click() }) { open(context, DEVELOPER_INSTAGRAM) }
                .clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(Color(0xFF833AB4), Color(0xFFE1306C), Color(0xFFF77737))))
                .padding(vertical = 13.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Send feedback on Instagram", style = VoltaType.bodyStrong, color = Color.White)
        }
    }
}

@Composable
private fun StandbyPreview(settings: AppSettings, level: Int) {
    val c = Volta.colors
    val now by rememberNow()
    val look = standbyLook(settings, c.accent, now.hour)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(2.1f)
            .clip(RoundedCornerShape(26.dp))
            .background(Color.Black)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        ClockBatteryPage(
            level = level,
            charging = true,
            headline = "Charging",
            detail = "Preview",
            settings = settings,
            look = look,
            now = now,
            scale = 0.42f,
        )
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = settings.dimming / 100f * 0.85f }
                .background(Color.Black),
        )
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = VoltaType.label, color = Volta.colors.textSecondary, modifier = Modifier.padding(start = 8.dp, top = 10.dp))
}

@Composable
private fun Divider() {
    Box(Modifier.padding(start = 18.dp).fillMaxWidth().height(1.dp).background(Volta.colors.separator))
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = Volta.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = VoltaType.body, color = c.textPrimary)
            if (subtitle != null) Text(subtitle, style = VoltaType.caption, color = c.textSecondary)
        }
        VoltaSwitch(checked, onChange)
    }
}

@Composable
private fun SliderRow(title: String, value: Int, range: IntRange, step: Int, enabled: Boolean, onChange: (Int) -> Unit) {
    val c = Volta.colors
    val alpha by animateFloatAsState(if (enabled) 1f else 0.35f, label = "sliderRow")
    Column(Modifier.fillMaxWidth().graphicsLayer { this.alpha = alpha }.padding(horizontal = 18.dp, vertical = 10.dp)) {
        Row {
            Text(title, style = VoltaType.body, color = c.textPrimary, modifier = Modifier.weight(1f))
            Text("$value%", style = VoltaType.subhead, color = c.textSecondary)
        }
        VoltaSlider(value, range, step, { if (enabled) onChange(it) })
    }
}

@Composable
private fun ActionRow(title: String, subtitle: String?, onClick: () -> Unit) {
    val c = Volta.colors
    val haptics = rememberHaptics()
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(pressedScale = 0.98f, onPress = { haptics.click() }, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = VoltaType.body, color = c.accent)
            if (subtitle != null) Text(subtitle, style = VoltaType.caption, color = c.textSecondary)
        }
    }
}

private fun open(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
