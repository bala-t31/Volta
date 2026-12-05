package app.volta.alarms

import android.content.Context
import app.volta.data.BatterySnapshot
import app.volta.service.Notifications
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class AlarmSettings(
    val chargeLimitOn: Boolean = true,
    val chargeLimit: Int = 80,
    val lowOn: Boolean = true,
    val lowLevel: Int = 20,
    val hotOn: Boolean = true,
    val hotTemp: Int = 40,
)

class AlarmStore(context: Context) {
    private val prefs = context.getSharedPreferences("alarms", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AlarmSettings> = _settings.asStateFlow()

    fun update(transform: (AlarmSettings) -> AlarmSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit()
            .putBoolean("limitOn", next.chargeLimitOn).putInt("limit", next.chargeLimit)
            .putBoolean("lowOn", next.lowOn).putInt("low", next.lowLevel)
            .putBoolean("hotOn", next.hotOn).putInt("hot", next.hotTemp)
            .apply()
    }

    private fun load(): AlarmSettings {
        val d = AlarmSettings()
        return AlarmSettings(
            chargeLimitOn = prefs.getBoolean("limitOn", d.chargeLimitOn),
            chargeLimit = prefs.getInt("limit", d.chargeLimit),
            lowOn = prefs.getBoolean("lowOn", d.lowOn),
            lowLevel = prefs.getInt("low", d.lowLevel),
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

    fun check(s: BatterySnapshot) {
        val a = store.settings.value

        if (!s.isPluggedIn || s.level < a.chargeLimit) limitFired = false
        if (a.chargeLimitOn && s.isPluggedIn && s.level >= a.chargeLimit && !limitFired) {
            limitFired = true
            Notifications.alert(
                context, ID_LIMIT,
                "Unplug now · ${s.level}%",
                "Your charge limit is ${a.chargeLimit}%. Unplugging now keeps the battery healthier.",
            )
        }

        if (s.isPluggedIn || s.level > a.lowLevel + 2) lowFired = false
        if (a.lowOn && !s.isPluggedIn && s.level <= a.lowLevel && !lowFired) {
            lowFired = true
            Notifications.alert(
                context, ID_LOW,
                "Battery low · ${s.level}%",
                "Plug in soon. Deep drains are hard on the battery.",
            )
        }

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
    }
}
