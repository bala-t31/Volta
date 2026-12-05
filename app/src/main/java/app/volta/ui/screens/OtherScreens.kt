package app.volta.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.volta.R
import app.volta.alarms.AlarmSettings
import app.volta.data.BatterySnapshot
import app.volta.data.PlugType
import app.volta.data.db.ChargeSession
import app.volta.ui.components.IconBadge
import app.volta.ui.components.Ring
import app.volta.ui.components.SectionLabel
import app.volta.ui.components.VoltaCard
import app.volta.ui.components.VoltaSlider
import app.volta.ui.components.VoltaSwitch
import app.volta.ui.theme.Volta
import app.volta.ui.theme.VoltaType
import app.volta.util.Format
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ---------------- History ----------------

@Composable
fun HistoryScreen(sessions: List<ChargeSession>) {
    val c = Volta.colors
    val finished = sessions.filter { !it.isActive }
    val subtitle = if (finished.isEmpty()) null else "${finished.size} charge sessions"
    ScreenList(title = "History", subtitle = subtitle) {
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
            SessionCard(session, Modifier.animateItem())
        }
    }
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
private fun MiniStat(label: String, value: String) {
    val c = Volta.colors
    Column {
        Text(label, style = VoltaType.caption, color = c.textTertiary)
        Text(value, style = VoltaType.subhead, color = c.textPrimary)
    }
}

private fun relativeDate(time: Long): String {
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

@Composable
fun HealthScreen(s: BatterySnapshot?, sessions: List<ChargeSession>) {
    val c = Volta.colors
    ScreenList(title = "Health", subtitle = "How your battery is aging") {
        item(key = "health") {
            val pct = s?.estimatedHealthPercent
            VoltaCard(Modifier.fillMaxWidth(), padding = 22.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
                        Ring(
                            progress = (pct ?: 0) / 100f,
                            color = healthColor(pct),
                            track = c.fillMuted,
                            modifier = Modifier.size(92.dp),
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

        item(key = "rankLabel") { SectionLabel("Charger ranking") }
        item(key = "ranking") {
            VoltaCard(Modifier.fillMaxWidth()) {
                if (ranking.isEmpty()) {
                    Text(
                        "Charge a few times and your chargers will be ranked by real speed here.",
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
        item(key = "limit") {
            AlarmCard(
                icon = R.drawable.ic_bolt,
                tint = c.accent,
                title = "Charge limit",
                description = "Alert when charging reaches ${settings.chargeLimit}%",
                enabled = settings.chargeLimitOn,
                onToggle = { on -> onChange { it.copy(chargeLimitOn = on) } },
                value = settings.chargeLimit,
                range = 50..100,
                step = 5,
                valueLabel = "${settings.chargeLimit}%",
                onValue = { v -> onChange { it.copy(chargeLimit = v) } },
            )
        }
        item(key = "low") {
            AlarmCard(
                icon = R.drawable.ic_bell,
                tint = c.warning,
                title = "Low battery",
                description = "Alert when battery drops to ${settings.lowLevel}%",
                enabled = settings.lowOn,
                onToggle = { on -> onChange { it.copy(lowOn = on) } },
                value = settings.lowLevel,
                range = 5..50,
                step = 5,
                valueLabel = "${settings.lowLevel}%",
                onValue = { v -> onChange { it.copy(lowLevel = v) } },
            )
        }
        item(key = "hot") {
            AlarmCard(
                icon = R.drawable.ic_thermo,
                tint = c.danger,
                title = "High temperature",
                description = "Alert when the battery reaches ${settings.hotTemp}°C",
                enabled = settings.hotOn,
                onToggle = { on -> onChange { it.copy(hotOn = on) } },
                value = settings.hotTemp,
                range = 35..50,
                step = 1,
                valueLabel = "${settings.hotTemp}°C",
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
                    Text(valueLabel, style = VoltaType.subhead, color = c.textPrimary, modifier = Modifier.width(52.dp))
                }
            }
        }
    }
}
