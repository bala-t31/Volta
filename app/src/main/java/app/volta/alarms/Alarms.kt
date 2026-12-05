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
    val slowOn: Boolean = true,
    val slowWatts: Int = 5,
    val lowOn: Boolean = true,
    val lowLevel: Int = 20,
    val drainOn: Boolean = true,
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

/** Fires each alarm once per crossing, then re-arms when the condition clears. */
class AlarmEngine(private val context: Context, private val store: AlarmStore) {
    private var limitFired = false
    private var lowFired = false
    private var hotFired = false
    private var slowFired = false
    private var drainFired = false
    private var pluggedSince = 0L

    fun check(s: BatterySnapshot, usage: UsageTracker) {
        val a = store.settings.value

        // Healthy charge limit
        if (!s.isPluggedIn || s.level < a.chargeLimit) limitFired = false
        if (a.chargeLimitOn && s.isPluggedIn && s.level >= a.chargeLimit && !limitFired) {
            limitFired = true
            Notifications.alert(
                context, ID_LIMIT,
                "Unplug now · ${s.level}%",
                "Your healthy charge limit is ${a.chargeLimit}%. Unplugging now slows battery aging.",
            )
        }

        // Slow charger
        if (s.isPluggedIn) {
            if (pluggedSince == 0L) pluggedSince = s.timestamp
        } else {
            pluggedSince = 0L
            slowFired = false
        }
        val avgWatts = abs(s.voltageMv.toLong() * s.avgCurrentMa) / 1_000_000f
        if (a.slowOn && !slowFired && s.isPluggedIn && !s.isFull && s.level < 90 &&
            pluggedSince > 0 && s.timestamp - pluggedSince > 3 * 60_000L && avgWatts < a.slowWatts
        ) {
            slowFired = true
            Notifications.alert(
                context, ID_SLOW,
                "Slow charging · ${String.format(Locale.US, "%.1f", avgWatts)} W",
                "This charger or cable is below ${a.slowWatts} W. Try a different one for faster charging.",
            )
        }

        // Low battery
        if (s.isPluggedIn || s.level > a.lowLevel + 2) lowFired = false
        if (a.lowOn && !s.isPluggedIn && s.level <= a.lowLevel && !lowFired) {
            lowFired = true
            Notifications.alert(
                context, ID_LOW,
                "Battery low · ${s.level}%",
                "Plug in soon. Deep drains are hard on the battery.",
            )
        }

        // Fast drain while the screen is off
        val (elapsed, drop) = usage.screenOffDrain()
        if (elapsed == 0L) drainFired = false
        if (a.drainOn && !drainFired && elapsed >= 30 * 60_000L && drop >= 3) {
            val perHour = drop / (elapsed / 3_600_000f)
            if (perHour >= a.drainRate) {
                drainFired = true
                Notifications.alert(
                    context, ID_DRAIN,
                    "Fast drain · ${String.format(Locale.US, "%.0f", perHour)}% per hour",
                    "Your battery dropped $drop% with the screen off. An app may be running in the background.",
                )
            }
        }

        // High temperature
        if (s.temperatureC < a.hotTemp - 2) hotFired = false
        if (a.hotOn && s.temperatureC >= a.hotTemp && !hotFired) {
            hotFired = true
            val temp = String.format(Locale.US, "%.0f", s.temperatureC)
            Notifications.alert(
                context, ID_HOT,
                "Battery is hot · $temp°C",
                if (s.isPluggedIn) "Consider unplugging and letting it cool."
                else "Close heavy apps and let the phone cool down.",
            )
        }
    }

    private companion object {
        const val ID_LIMIT = 101
        const val ID_LOW = 102
        const val ID_HOT = 103
        const val ID_SLOW = 104
        const val ID_DRAIN = 105
    }
}
