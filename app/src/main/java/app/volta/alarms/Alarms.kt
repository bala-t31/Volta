package app.volta.alarms

import android.content.Context
import app.volta.data.BatterySnapshot
import app.volta.data.UsageTracker
import app.volta.service.Notifications
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.math.abs

data class AlarmSettings(
    val chargeLimitOn: Boolean = true,
    val chargeLimit: Int = 80,
    val slowOn: Boolean = false,
    val slowWatts: Int = 5,
    val lowOn: Boolean = false,
    val lowLevel: Int = 20,
    val drainOn: Boolean = false,
    val drainRate: Int = 5,
    val hotOn: Boolean = true,
    val hotTemp: Int = 40,
)

class AlarmStore(context: Context) {
    private val prefs = context.getSharedPreferences("alarms", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AlarmSettings> = _settings.asStateFlow()

    fun update(transform: (AlarmSettings) -> AlarmSettings) {
        val n = transform(_settings.value)
        _settings.value = n
        prefs.edit()
            .putBoolean("limitOn", n.chargeLimitOn).putInt("limit", n.chargeLimit)
            .putBoolean("slowOn", n.slowOn).putInt("slow", n.slowWatts)
            .putBoolean("lowOn", n.lowOn).putInt("low", n.lowLevel)
            .putBoolean("drainOn", n.drainOn).putInt("drain", n.drainRate)
            .putBoolean("hotOn", n.hotOn).putInt("hot", n.hotTemp)
            .apply()
    }

    private fun load(): AlarmSettings {
        val d = AlarmSettings()
        return AlarmSettings(
            chargeLimitOn = prefs.getBoolean("limitOn", d.chargeLimitOn),
            chargeLimit = prefs.getInt("limit", d.chargeLimit),
            slowOn = prefs.getBoolean("slowOn", d.slowOn),
            slowWatts = prefs.getInt("slow", d.slowWatts),
            lowOn = prefs.getBoolean("lowOn", d.lowOn),
            lowLevel = prefs.getInt("low", d.lowLevel),
            drainOn = prefs.getBoolean("drainOn", d.drainOn),
            drainRate = prefs.getInt("drain", d.drainRate),
            hotOn = prefs.getBoolean("hotOn", d.hotOn),
            hotTemp = prefs.getInt("hot", d.hotTemp),
        )
    }
}

/**
 * Calm alarm logic:
 * - each alarm fires at most once per charge session / discharge, and never twice in 30 min;
 * - only "Healthy charge" and "Too hot" pop up; the rest arrive silently;
 * - all alarms share one notification slot, so they replace each other instead of stacking.
 */
class AlarmEngine(private val context: Context, private val store: AlarmStore) {
    private var limitFired = false
    private var slowFired = false
    private var lowFired = false
    private var hotFired = false
    private var drainFired = false
    private var pluggedSince = 0L
    private val lastFired = mutableMapOf<String, Long>()

    private fun cooledDown(key: String, now: Long) = now - (lastFired[key] ?: 0L) >= COOLDOWN_MS

    private fun fire(key: String, now: Long, title: String, text: String, popUp: Boolean) {
        lastFired[key] = now
        Notifications.alert(context, title, text, popUp)
    }

    fun check(s: BatterySnapshot, usage: UsageTracker) {
        val a = store.settings.value
        val now = s.timestamp

        // Re-arm per charge session.
        if (s.isPluggedIn) {
            if (pluggedSince == 0L) pluggedSince = now
            lowFired = false
        } else {
            pluggedSince = 0L
            limitFired = false
            slowFired = false
        }

        // Healthy charge limit — pops up, once per session.
        if (a.chargeLimitOn && s.isPluggedIn && s.level >= a.chargeLimit && !limitFired && cooledDown("limit", now)) {
            limitFired = true
            fire(
                "limit", now,
                "Unplug now · ${s.level}%",
                "You reached your ${a.chargeLimit}% healthy charge limit.",
                popUp = true,
            )
        }

        // Slow charger — silent, once per session, after 3 minutes of charging.
        val avgWatts = abs(s.voltageMv.toLong() * s.avgCurrentMa) / 1_000_000f
        if (a.slowOn && !slowFired && s.isPluggedIn && !s.isFull && s.level < 90 &&
            pluggedSince > 0 && now - pluggedSince > 3 * 60_000L && avgWatts < a.slowWatts && cooledDown("slow", now)
        ) {
            slowFired = true
            fire(
                "slow", now,
                "Slow charging · ${String.format(Locale.US, "%.1f", avgWatts)} W",
                "This charger is below ${a.slowWatts} W. A different one may be faster.",
                popUp = false,
            )
        }

        // Low battery — silent, once per discharge.
        if (a.lowOn && !s.isPluggedIn && s.level <= a.lowLevel && !lowFired && cooledDown("low", now)) {
            lowFired = true
            fire("low", now, "Battery low · ${s.level}%", "Plug in when you can.", popUp = false)
        }

        // Fast drain while the screen is off — silent, once per screen-off period.
        val (elapsed, drop) = usage.screenOffDrain()
        if (elapsed == 0L) drainFired = false
        if (a.drainOn && !drainFired && elapsed >= 30 * 60_000L && drop >= 3 && cooledDown("drain", now)) {
            val perHour = drop / (elapsed / 3_600_000f)
            if (perHour >= a.drainRate) {
                drainFired = true
                fire(
                    "drain", now,
                    "Fast drain · ${String.format(Locale.US, "%.0f", perHour)}%/h",
                    "Dropped $drop% with the screen off. An app may be busy in the background.",
                    popUp = false,
                )
            }
        }

        // Too hot — pops up; re-arms only after cooling 3°C below the limit.
        if (s.temperatureC < a.hotTemp - 3) hotFired = false
        if (a.hotOn && s.temperatureC >= a.hotTemp && !hotFired && cooledDown("hot", now)) {
            hotFired = true
            val temp = String.format(Locale.US, "%.0f", s.temperatureC)
            fire(
                "hot", now,
                "Battery is hot · $temp°C",
                if (s.isPluggedIn) "Consider unplugging and letting it cool." else "Let the phone cool down for a bit.",
                popUp = true,
            )
        }
    }

    private companion object {
        const val COOLDOWN_MS = 30 * 60_000L
    }
}
