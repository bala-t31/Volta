package app.volta.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) { System("System"), Light("Light"), Dark("Dark") }

enum class MeterStyle(val label: String) {
    Plain("Plain"), Ring("Ring"), Ticks("Ticks"), Segments("Segments"), Wavy("Wavy"), Liquid("Liquid")
}

data class AppSettings(
    val theme: ThemeMode = ThemeMode.System,
    val accent: Int = 0,
    val haptics: Boolean = true,
    val monitoring: Boolean = true,
    // Standby
    val meter: MeterStyle = MeterStyle.Ring,
    val showClock: Boolean = true,
    val clockSize: Int = 50,
    val use24h: Boolean = true,
    val showDate: Boolean = true,
    val dateSize: Int = 20,
    val showShortcuts: Boolean = false,
    val dimming: Int = 0,
)

/** Global switch read by Haptics so every tap respects the setting. */
object HapticsConfig {
    @Volatile var enabled: Boolean = true
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    init {
        HapticsConfig.enabled = _settings.value.haptics
    }

    fun update(transform: (AppSettings) -> AppSettings) {
        val s = transform(_settings.value)
        _settings.value = s
        HapticsConfig.enabled = s.haptics
        prefs.edit()
            .putString("theme", s.theme.name)
            .putInt("accent", s.accent)
            .putBoolean("haptics", s.haptics)
            .putBoolean("monitoring", s.monitoring)
            .putString("meter", s.meter.name)
            .putBoolean("showClock", s.showClock)
            .putInt("clockSize", s.clockSize)
            .putBoolean("use24h", s.use24h)
            .putBoolean("showDate", s.showDate)
            .putInt("dateSize", s.dateSize)
            .putBoolean("showShortcuts", s.showShortcuts)
            .putInt("dimming", s.dimming)
            .apply()
    }

    private fun load(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            theme = runCatching { ThemeMode.valueOf(prefs.getString("theme", d.theme.name)!!) }.getOrDefault(d.theme),
            accent = prefs.getInt("accent", d.accent),
            haptics = prefs.getBoolean("haptics", d.haptics),
            monitoring = prefs.getBoolean("monitoring", d.monitoring),
            meter = runCatching { MeterStyle.valueOf(prefs.getString("meter", d.meter.name)!!) }.getOrDefault(d.meter),
            showClock = prefs.getBoolean("showClock", d.showClock),
            clockSize = prefs.getInt("clockSize", d.clockSize),
            use24h = prefs.getBoolean("use24h", d.use24h),
            showDate = prefs.getBoolean("showDate", d.showDate),
            dateSize = prefs.getInt("dateSize", d.dateSize),
            showShortcuts = prefs.getBoolean("showShortcuts", d.showShortcuts),
            dimming = prefs.getInt("dimming", d.dimming),
        )
    }
}
