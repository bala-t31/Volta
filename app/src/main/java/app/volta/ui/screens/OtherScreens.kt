package app.volta.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.volta.R
import app.volta.alarms.AlarmSettings
import app.volta.data.BatterySnapshot
import app.volta.data.PlugType
import app.volta.data.db.ChargeSession
import app.volta.data.db.HealthSample
import app.volta.data.db.LevelSample
import app.volta.ui.components.IconBadge
import app.volta.ui.components.LevelChart
import app.volta.ui.components.Ring
import app.volta.ui.components.SectionLabel
import app.volta.ui.components.TrendChart
import app.volta.ui.components.VoltaCard
import app.volta.ui.components.VoltaSlider
import app.volta.ui.components.VoltaSwitch
import app.volta.ui.components.pressable
import app.volta.ui.theme.Volta
import app.volta.ui.theme.VoltaType
import app.volta.util.Format
import app.volta.util.rememberHaptics
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ---------------- History ----------------

@Composable
fun HistoryScreen(
    sessions: List<ChargeSession>,
    levels: List<LevelSample>,
    now: Long,
    onOpen: (ChargeSession) -> Unit,
) {
    val c = Volta.colors
    val finished = sessions.filter { !it.isActive }
    val subtitle = if (finished.isEmpty()) null else "${finished.size} charge sessions"
    ScreenList(title = "History", subtitle = subtitle) {
        item(key = "chart") {
            VoltaCard(Modifier.fillMaxWidth()) {
                Text("BATTERY · LAST 24 HOURS", style = VoltaType.label, color = c.textSecondary)
                Spacer(Modifier.height(14.dp))
                if (levels.size < 2) {
                    Box(Modifier.fillMaxWidth().height(130.dp), contentAlignment = Alignment.Center) {
                        Text("Your battery graph builds up as Volta runs.", style = VoltaType.caption, color = c.textSecondary)
                    }
                } else {
                    LevelChart(
                        points = levels.map { it.time to it.level },
                        charging = levels.map { it.charging },
                        from = now - 24 * 3_600_000L,
                        to = now,
                        accent = c.accent,
                        neutral = c.textSecondary,
                        grid = c.separator,
                        modifier = Modifier.fillMaxWidth().height(130.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("24h ago", style = VoltaType.caption, color = c.textTertiary, modifier = Modifier.weight(1f))
                    Dot(c.accent); Text(" Charging   ", style = VoltaType.caption, color = c.textSecondary)
                    Dot(c.textSecondary); Text(" On battery", style = VoltaType.caption, color = c.textSecondary)
                    Text("Now", style = VoltaType.caption, color = c.textTertiary, modifier = Modifier.weight(1f).padding(start = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
        }
        item(key = "sessionsLabel") { SectionLabel("CHARGE SESSIONS") }
        if (sessions.isEmpty()) {
            item(key = "empty") {
                VoltaCard(Modifier.fillMaxWidth()) {
                    Text("No sessions yet", style = VoltaType.bodyStrong, color = c.textPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Plug in your phone. Every charge is recorded automatically — speed, heat and how much went in.",
                        style = VoltaType.caption,
                        color = c.textSecondary,
                    )
                }
            }
        }
        items(sessions, key = { it.id }) { session ->
            SessionCard(session, Modifier.animateItem().pressable(pressedScale = 0.98f) { onOpen(session) })
        }
    }
}

@Composable
private fun Dot(color: Color) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(color))
}

@Composable
private fun SessionCard(s: ChargeSession, modifier: Modifier = Modifier) {
    val c = Volta.colors
    val tint = if (s.isActive) c.accent else c.textSecondary
    val end = s.endTime ?: System.currentTimeMillis()
    VoltaCard(modifier.fillMaxWidth(), padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(R.drawable.ic_bolt, if (s.isActive) c.accent else c.textPrimary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(s.chargerName ?: PlugType.fromName(s.plugType).label, style = VoltaType.bodyStrong, color = c.textPrimary)
                Text(
                    if (s.isActive) "Charging now" else relativeDate(s.startTime),
                    style = VoltaType.caption,
                    color = tint,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("+${s.gainedPercent.coerceAtLeast(0)}%", style = VoltaType.title, color = c.textPrimary)
                Text("${s.startLevel}% → ${s.endLevel}%", style = VoltaType.caption, color = c.textSecondary)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            MiniStat("Time", Format.duration(end - s.startTime))
            MiniStat("Avg", "${Format.watts(s.avgWatts)} W")
            MiniStat("Peak", "${Format.watts(s.peakWatts)} W")
            MiniStat("Max temp", "${Format.temp(s.maxTempC)}°")
        }
    }
}

@Composable
internal fun MiniStat(label: String, value: String) {
    val c = Volta.colors
    Column {
        Text(label, style = VoltaType.caption, color = c.textTertiary)
        Text(value, style = VoltaType.subhead, color = c.textPrimary)
    }
}

internal fun relativeDate(time: Long): String {
    val then = Calendar.getInstance().apply { timeInMillis = time }
    val now = Calendar.getInstance()
    val clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(time))
    val sameYear = then.get(Calendar.YEAR) == now.get(Calendar.YEAR)
    val dayDiff = now.get(Calendar.DAY_OF_YEAR) - then.get(Calendar.DAY_OF_YEAR)
    return when {
        sameYear && dayDiff == 0 -> "Today, $clock"
        sameYear && dayDiff == 1 -> "Yesterday, $clock"
        else -> SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(time))
    }
}

// ---------------- Health ----------------

private val Tips = listOf(
    "Avoid 0%" to "Letting the battery drain completely stresses the cells. Charge before it drops below 15%.",
    "80% is the sweet spot" to "Lithium-ion ages fastest when held at 100%. Unplugging around 80% can noticeably extend its life.",
    "Heat is the enemy" to "Charging above 40°C wears the battery faster. Take the case off if the phone gets hot.",
    "Don't game while charging" to "Heavy use while charging makes heat from both ends. Let it charge in peace when you can.",
    "Fast charging is fine" to "Modern phones slow down fast charging near full. What hurts more is heat, not watts.",
    "Overnight charging" to "If you charge overnight, turn on your phone's adaptive or optimized charging setting.",
    "Short top-ups are good" to "Many small charges between 30% and 80% are gentler than full 0–100% cycles.",
    "Use a good cable" to "Worn cables cause unstable power. If Volta warns about unstable charging, swap the cable.",
    "Cold slows everything" to "Below 5°C the battery reports less charge and drains faster. It recovers once warm.",
    "Storing a phone?" to "Leave it around 50% and power it off. Storing at 100% or 0% ages the battery.",
    "Wireless runs warmer" to "Wireless charging is convenient but warmer. Cables are kinder for daily charging.",
    "Screen is the big spender" to "Brightness and screen-on time cost the most. Dark mode helps on OLED screens.",
)

@Composable
fun HealthScreen(s: BatterySnapshot?, sessions: List<ChargeSession>, health: List<HealthSample>) {
    val c = Volta.colors
    val haptics = rememberHaptics()
    var tip by rememberSaveable { mutableIntStateOf((System.currentTimeMillis() / 86_400_000L % Tips.size).toInt()) }

    ScreenList(title = "Health", subtitle = "How your battery is aging") {
        item(key = "health") {
            val pct = s?.estimatedHealthPercent
            VoltaCard(Modifier.fillMaxWidth(), padding = 22.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                        Ring(
                            progress = (pct ?: 0) / 100f,
                            color = healthColor(pct),
                            track = c.fillMuted,
                            modifier = Modifier.size(96.dp),
                            width = 8f,
                        )
                        Text(pct?.let { "$it%" } ?: "—", style = VoltaType.title, color = c.textPrimary)
                    }
                    Spacer(Modifier.width(20.dp))
                    Column {
                        Text("Estimated health", style = VoltaType.bodyStrong, color = c.textPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (pct != null) {
                                "${Format.number(s?.estimatedFullCapacityMah ?: 0)} of ${Format.number(s?.designCapacityMah ?: 0)} mAh. Gets more accurate as you charge."
                            } else {
                                "Your phone doesn't share enough data yet. Keep Volta running through a few charges."
                            },
                            style = VoltaType.caption,
                            color = c.textSecondary,
                        )
                    }
                }
            }
        }

        item(key = "trend") {
            VoltaCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("HEALTH OVER TIME", style = VoltaType.label, color = c.textSecondary, modifier = Modifier.weight(1f))
                    if (health.isNotEmpty()) {
                        Text("${health.size} day${if (health.size == 1) "" else "s"}", style = VoltaType.caption, color = c.textSecondary)
                    }
                }
                Spacer(Modifier.height(14.dp))
                val values = health.map { (it.healthPercent ?: 0).toFloat() }.takeIf { v -> v.all { it > 0f } }
                    ?: health.map { it.capacityMah.toFloat() }
                if (values.size < 2) {
                    Box(Modifier.fillMaxWidth().height(90.dp), contentAlignment = Alignment.Center) {
                        Text("Volta records one reading a day. Check back in a few days.", style = VoltaType.caption, color = c.textSecondary)
                    }
                } else {
                    TrendChart(values, c.accent, c.separator, Modifier.fillMaxWidth().height(90.dp))
                    Spacer(Modifier.height(8.dp))
                    val first = health.first(); val last = health.last()
                    Text(
                        "${Format.number(first.capacityMah)} → ${Format.number(last.capacityMah)} mAh",
                        style = VoltaType.caption, color = c.textSecondary,
                    )
                }
            }
        }

        item(key = "facts") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FactCard("Cycles", s?.cycleCount?.let { Format.number(it) } ?: "—", Modifier.weight(1f))
                FactCard("Android says", s?.health?.label ?: "—", Modifier.weight(1f))
            }
        }

        val ranking = sessions
            .filter { !it.isActive && it.sampleCount >= 10 }
            .groupBy { it.chargerName ?: PlugType.fromName(it.plugType).label }
            .map { (name, list) -> Triple(name, list.map { it.avgWatts }.average().toFloat(), list.size) }
            .sortedByDescending { it.second }

        item(key = "rankLabel") { SectionLabel("CHARGER RANKING") }
        item(key = "ranking") {
            VoltaCard(Modifier.fillMaxWidth()) {
                if (ranking.isEmpty()) {
                    Text(
                        "Charge a few times and your chargers will be ranked by real speed here. Tap a session in History to name its charger.",
                        style = VoltaType.caption,
                        color = c.textSecondary,
                    )
                } else {
                    val best = ranking.first().second.coerceAtLeast(0.1f)
                    ranking.forEachIndexed { i, (name, avg, count) ->
                        if (i > 0) Spacer(Modifier.height(14.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(name, style = VoltaType.bodyStrong, color = c.textPrimary, modifier = Modifier.weight(1f))
                            Text("${Format.watts(avg)} W · $count", style = VoltaType.caption, color = c.textSecondary)
                        }
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(c.fillMuted)) {
                            Box(
                                Modifier
                                    .fillMaxWidth((avg / best).coerceIn(0.05f, 1f))
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(if (i == 0) c.accent else c.textTertiary),
                            )
                        }
                    }
                }
            }
        }

        item(key = "tipLabel") { SectionLabel("DID YOU KNOW?") }
        item(key = "tip") {
            VoltaCard(Modifier.fillMaxWidth(), padding = 18.dp) {
                Row(verticalAlignment = Alignment.Top) {
                    IconBadge(R.drawable.ic_bulb, c.accent)
                    Spacer(Modifier.width(14.dp))
                    AnimatedContent(
                        targetState = tip,
                        transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(140)) },
                        label = "tip",
                        modifier = Modifier.weight(1f),
                    ) { i ->
                        Column {
                            Text(Tips[i].first, style = VoltaType.bodyStrong, color = c.textPrimary)
                            Spacer(Modifier.height(4.dp))
                            Text(Tips[i].second, style = VoltaType.caption, color = c.textSecondary)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(c.fillMuted)
                            .pressable(pressedScale = 0.88f, onPress = { haptics.tick() }) { tip = (tip + 1) % Tips.size },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(R.drawable.ic_refresh), "Next tip", tint = c.textPrimary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun FactCard(label: String, value: String, modifier: Modifier) {
    val c = Volta.colors
    VoltaCard(modifier, padding = 16.dp) {
        Text(label, style = VoltaType.caption, color = c.textSecondary)
        Spacer(Modifier.height(6.dp))
        Text(value, style = VoltaType.statValue, color = c.textPrimary)
    }
}

@Composable
private fun healthColor(pct: Int?): Color {
    val c = Volta.colors
    return when {
        pct == null -> c.textTertiary
        pct >= 85 -> c.accent
        pct >= 70 -> c.warning
        else -> c.danger
    }
}

// ---------------- Alarms ----------------

@Composable
fun AlarmsScreen(settings: AlarmSettings, onChange: ((AlarmSettings) -> AlarmSettings) -> Unit) {
    val c = Volta.colors
    ScreenList(title = "Alarms", subtitle = "Gentle nudges that protect your battery") {
        item(key = "chargeLabel") { SectionLabel("CHARGE ALARMS") }
        item(key = "limit") {
            AlarmCard(
                icon = R.drawable.ic_bolt, tint = c.accent,
                title = "Healthy charge", description = "Alert when charging reaches ${settings.chargeLimit}%",
                enabled = settings.chargeLimitOn, onToggle = { on -> onChange { it.copy(chargeLimitOn = on) } },
                value = settings.chargeLimit, range = 50..100, step = 5, valueLabel = "${settings.chargeLimit}%",
                onValue = { v -> onChange { it.copy(chargeLimit = v) } },
            )
        }
        item(key = "slow") {
            AlarmCard(
                icon = R.drawable.ic_trend_down, tint = c.warning,
                title = "Slow charge", description = "Alert if a charger delivers under ${settings.slowWatts} W",
                enabled = settings.slowOn, onToggle = { on -> onChange { it.copy(slowOn = on) } },
                value = settings.slowWatts, range = 2..15, step = 1, valueLabel = "${settings.slowWatts} W",
                onValue = { v -> onChange { it.copy(slowWatts = v) } },
            )
        }
        item(key = "dischargeLabel") { SectionLabel("DISCHARGE ALARMS") }
        item(key = "low") {
            AlarmCard(
                icon = R.drawable.ic_bell, tint = c.warning,
                title = "Low battery", description = "Alert when battery drops to ${settings.lowLevel}%",
                enabled = settings.lowOn, onToggle = { on -> onChange { it.copy(lowOn = on) } },
                value = settings.lowLevel, range = 5..50, step = 5, valueLabel = "${settings.lowLevel}%",
                onValue = { v -> onChange { it.copy(lowLevel = v) } },
            )
        }
        item(key = "drain") {
            AlarmCard(
                icon = R.drawable.ic_phone, tint = c.warning,
                title = "Fast drain", description = "Alert if it drains over ${settings.drainRate}%/hour with the screen off",
                enabled = settings.drainOn, onToggle = { on -> onChange { it.copy(drainOn = on) } },
                value = settings.drainRate, range = 2..20, step = 1, valueLabel = "${settings.drainRate}%/h",
                onValue = { v -> onChange { it.copy(drainRate = v) } },
            )
        }
        item(key = "safetyLabel") { SectionLabel("SAFETY ALARMS") }
        item(key = "hot") {
            AlarmCard(
                icon = R.drawable.ic_thermo, tint = c.danger,
                title = "High temperature", description = "Alert when the battery reaches ${settings.hotTemp}°C",
                enabled = settings.hotOn, onToggle = { on -> onChange { it.copy(hotOn = on) } },
                value = settings.hotTemp, range = 35..50, step = 1, valueLabel = "${settings.hotTemp}°C",
                onValue = { v -> onChange { it.copy(hotTemp = v) } },
            )
        }
        item(key = "note") {
            Text(
                "Android can't stop charging for you, so Volta alerts you to unplug instead.",
                style = VoltaType.caption,
                color = c.textTertiary,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}

@Composable
private fun AlarmCard(
    icon: Int,
    tint: Color,
    title: String,
    description: String,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    value: Int,
    range: IntRange,
    step: Int,
    valueLabel: String,
    onValue: (Int) -> Unit,
) {
    val c = Volta.colors
    VoltaCard(Modifier.fillMaxWidth(), padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon, tint)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = VoltaType.bodyStrong, color = c.textPrimary)
                Text(description, style = VoltaType.caption, color = c.textSecondary)
            }
            VoltaSwitch(enabled, onToggle)
        }
        AnimatedVisibility(
            visible = enabled,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Column {
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    VoltaSlider(value, range, step, onValue, Modifier.weight(1f), accent = tint)
                    Spacer(Modifier.width(14.dp))
                    Text(valueLabel, style = VoltaType.subhead, color = c.textPrimary, modifier = Modifier.width(56.dp))
                }
            }
        }
    }
}
