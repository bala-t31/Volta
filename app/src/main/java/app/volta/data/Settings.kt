package app.volta.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) { System("System"), Light("Light"), Dark("Dark") }

enum class MeterStyle(val label: String) {
    Plain("Plain"), Ring("Ring"), Ticks("Ticks"), Segments("Segments"), Wavy("Wavy"), Liquid("Liquid")
}

enum class ClockStyle(val label: String) { Thin("Thin"), Bold("Bold"), Flip("Flip"), Neon("Neon") }

enum class NightMode(val label: String) { Off("Off"), Auto("Auto"), Always("Always") }

data class AppSettings(
    val theme: ThemeMode = ThemeMode.System,
    val accent: Int = 0,
    val haptics: Boolean = true,
    val monitoring: Boolean = true,
    // Notifications
    val liveNotification: Boolean = true,
    val quietHours: Boolean = true,
    // Standby
    val clockStyle: ClockStyle = ClockStyle.Thin,
    val nightMode: NightMode = NightMode.Auto,
    val landscape: Boolean = true,
    val autoStandby: Boolean = false,
    val meter: MeterStyle = MeterStyle.Ring,
    val showClock: Boolean = true,
    val clockSize: Int = 50,
    val use24h: Boolean = true,
    val showDate: Boolean = true,
    val dateSize: Int = 20,
    val showShortcuts: Boolean = false,
    val dimming: Int = 0,
    // Bookkeeping
    val lastSeenVersion: String = "",
)

/** One-tap Standby looks. */
data class StandbyPreset(val name: String, val apply: (AppSettings) -> AppSettings)

val StandbyPresets = listOf(
    StandbyPreset("Minimal") {
        it.copy(clockStyle = ClockStyle.Thin, meter = MeterStyle.Ring, nightMode = NightMode.Auto, showDate = true, dimming = 0)
    },
    StandbyPreset("Neon") {
        it.copy(clockStyle = ClockStyle.Neon, meter = MeterStyle.Wavy, nightMode = NightMode.Off, showDate = true, dimming = 0)
    },
    StandbyPreset("Flip") {
        it.copy(clockStyle = ClockStyle.Flip, meter = MeterStyle.Segments, nightMode = NightMode.Auto, showDate = true, dimming = 0)
    },
    StandbyPreset("Night") {
        it.copy(clockStyle = ClockStyle.Thin, meter = MeterStyle.Ticks, nightMode = NightMode.Always, showDate = false, dimming = 35)
    },
    StandbyPreset("Liquid") {
        it.copy(clockStyle = ClockStyle.Bold, meter = MeterStyle.Liquid, nightMode = NightMode.Auto, showDate = true, dimming = 0)
    },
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
            .putBoolean("liveNotification", s.liveNotification)
            .putBoolean("quietHours", s.quietHours)
            .putString("clockStyle", s.clockStyle.name)
            .putString("nightMode", s.nightMode.name)
            .putBoolean("landscape", s.landscape)
            .putBoolean("autoStandby", s.autoStandby)
            .putString("meter", s.meter.name)
            .putBoolean("showClock", s.showClock)
            .putInt("clockSize", s.clockSize)
            .putBoolean("use24h", s.use24h)
            .putBoolean("showDate", s.showDate)
            .putInt("dateSize", s.dateSize)
            .putBoolean("showShortcuts", s.showShortcuts)
            .putInt("dimming", s.dimming)
            .putString("lastSeenVersion", s.lastSeenVersion)
            .apply()
    }

    private inline fun <reified E : Enum<E>> enumPref(key: String, default: E): E =
        runCatching { enumValueOf<E>(prefs.getString(key, default.name)!!) }.getOrDefault(default)

    private fun load(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            theme = enumPref("theme", d.theme),
            accent = prefs.getInt("accent", d.accent),
            haptics = prefs.getBoolean("haptics", d.haptics),
            monitoring = prefs.getBoolean("monitoring", d.monitoring),
            liveNotification = prefs.getBoolean("liveNotification", d.liveNotification),
            quietHours = prefs.getBoolean("quietHours", d.quietHours),
            clockStyle = enumPref("clockStyle", d.clockStyle),
            nightMode = enumPref("nightMode", d.nightMode),
            landscape = prefs.getBoolean("landscape", d.landscape),
            autoStandby = prefs.getBoolean("autoStandby", d.autoStandby),
            meter = enumPref("meter", d.meter),
            showClock = prefs.getBoolean("showClock", d.showClock),
            clockSize = prefs.getInt("clockSize", d.clockSize),
            use24h = prefs.getBoolean("use24h", d.use24h),
            showDate = prefs.getBoolean("showDate", d.showDate),
            dateSize = prefs.getInt("dateSize", d.dateSize),
            showShortcuts = prefs.getBoolean("showShortcuts", d.showShortcuts),
            dimming = prefs.getInt("dimming", d.dimming),
            lastSeenVersion = prefs.getString("lastSeenVersion", d.lastSeenVersion) ?: "",
        )
    }
}
