package app.volta.ui.screens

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.volta.R
import app.volta.data.PlugType
import app.volta.data.db.ChargeSession
import app.volta.ui.components.GlassIconButton
import app.volta.ui.components.pressable
import app.volta.ui.theme.Volta
import app.volta.ui.theme.VoltaType
import app.volta.util.Format
import app.volta.util.rememberHaptics
import app.volta.volta
import kotlinx.coroutines.launch

/** Bottom sheet with the full story of one charge session, and a field to name its charger. */
@Composable
fun SessionSheet(session: ChargeSession, onClose: () -> Unit) {
    val c = Volta.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val focus = LocalFocusManager.current
    var name by remember(session.id) { mutableStateOf(session.chargerName ?: "") }
    var saved by remember(session.id) { mutableStateOf(false) }

    val end = session.endTime ?: System.currentTimeMillis()
    val variation = session.powerVariation
    val stability = when {
        variation == null -> "Not enough data" to c.textSecondary
        variation < 0.15f -> "Steady" to c.accent
        variation < 0.35f -> "Some swings" to c.warning
        else -> "Unstable" to c.danger
    }
    val thermal = when {
        session.maxTempC >= 40f -> "Hot · wears the battery" to c.danger
        session.maxTempC >= 36f -> "Warm · fine" to c.warning
        else -> "Cool · ideal" to c.accent
    }

    fun save() {
        val trimmed = name.trim().ifEmpty { null }
        scope.launch {
            runCatching { context.volta.database.sessions().rename(session.id, trimmed) }
            haptics.confirm()
            saved = true
            focus.clearFocus()
        }
    }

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
                .imePadding()
                .padding(22.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(40.dp).height(5.dp).clip(CircleShape).background(c.fillMuted))
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (session.isActive) "Charging now" else relativeDate(session.startTime),
                        style = VoltaType.caption, color = c.textSecondary,
                    )
                    Text("+${session.gainedPercent.coerceAtLeast(0)}%", style = VoltaType.bigValue, color = c.textPrimary)
                    Text("${session.startLevel}% → ${session.endLevel}% in ${Format.duration(end - session.startTime)}", style = VoltaType.subhead, color = c.textSecondary)
                }
                GlassIconButton(R.drawable.ic_close, "Close", onClose, size = 40.dp)
            }

            Spacer(Modifier.height(20.dp))
            Text("NAME THIS CHARGER", style = VoltaType.label, color = c.textSecondary)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.fillMuted.copy(alpha = if (c.isDark) 0.6f else 1f))
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                ) {
                    if (name.isEmpty()) {
                        Text(PlugType.fromName(session.plugType).label + " — e.g. \"Mi 33W\"", style = VoltaType.body, color = c.textTertiary)
                    }
                    BasicTextField(
                        value = name,
                        onValueChange = { name = it.take(32); saved = false },
                        singleLine = true,
                        textStyle = VoltaType.body.copy(color = c.textPrimary),
                        cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { save() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .pressable(onClick = { save() })
                        .clip(CircleShape)
                        .background(c.accent)
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                ) {
                    Text(if (saved) "Saved" else "Save", style = VoltaType.subhead, color = c.onAccent)
                }
            }

            Spacer(Modifier.height(22.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MiniStat("Charged", "${Format.number(session.chargedMah.toInt())} mAh")
                MiniStat("Average", "${Format.watts(session.avgWatts)} W")
                MiniStat("Peak", "${Format.watts(session.peakWatts)} W")
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MiniStat("Avg temp", "${Format.temp(session.avgTempC)}°C")
                MiniStat("Max temp", "${Format.temp(session.maxTempC)}°C")
                MiniStat("Screen before", if (session.screenOnBeforeMs > 0) Format.duration(session.screenOnBeforeMs) else "—")
            }

            Spacer(Modifier.height(20.dp))
            Verdict("Power stability", stability.first, stability.second)
            Spacer(Modifier.height(10.dp))
            Verdict("Thermal impact", thermal.first, thermal.second)
        }
    }
}

@Composable
private fun Verdict(label: String, value: String, color: Color) {
    val c = Volta.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(color.copy(alpha = 0.10f))
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = VoltaType.body, color = c.textPrimary, modifier = Modifier.weight(1f))
        Text(value, style = VoltaType.subhead, color = color)
    }
}
