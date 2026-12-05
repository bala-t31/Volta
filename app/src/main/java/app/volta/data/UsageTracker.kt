package app.volta.data

import android.content.Context
import android.os.PowerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tracks screen-on time between charges and battery drain while the screen is off.
 * Fed by the monitoring service on every tick and on screen on/off broadcasts.
 */
class UsageTracker(context: Context) {
    private val prefs = context.getSharedPreferences("usage", Context.MODE_PRIVATE)
    private val power = context.getSystemService(PowerManager::class.java)

    private val _screenOnMs = MutableStateFlow(prefs.getLong("screenOn", 0))
    /** Screen-on time since the phone was last unplugged. */
    val screenOnMs: StateFlow<Long> = _screenOnMs.asStateFlow()

    private val _lastCycleScreenOnMs = MutableStateFlow(prefs.getLong("lastCycle", 0))
    /** Screen-on time of the previous discharge (what you got from the last charge). */
    val lastCycleScreenOnMs: StateFlow<Long> = _lastCycleScreenOnMs.asStateFlow()

    private var lastTick = 0L
    private var lastInteractive = true
    private var lastPlugged: Boolean? = null
    private var lastSave = 0L

    private var screenOffSince = 0L
    private var screenOffLevel = -1
    private var screenOffNow = 0L
    private var screenOffLatestLevel = -1

    /** Returns the finished cycle's screen-on time when a charge just started, else null. */
    @Synchronized
    fun tick(s: BatterySnapshot): Long? {
        val now = s.timestamp
        val interactive = power.isInteractive
        var finishedCycle: Long? = null

        if (lastTick > 0 && lastPlugged == false && lastInteractive) {
            _screenOnMs.value += (now - lastTick).coerceIn(0L, 300_000L)
        }

        if (lastPlugged == false && s.isPluggedIn) {
            finishedCycle = _screenOnMs.value
            _lastCycleScreenOnMs.value = finishedCycle
            _screenOnMs.value = 0
            save(force = true)
        }

        // Screen-off drain window.
        if (!interactive && !s.isPluggedIn) {
            if (screenOffSince == 0L) {
                screenOffSince = now
                screenOffLevel = s.level
            }
            screenOffNow = now
            screenOffLatestLevel = s.level
        } else {
            screenOffSince = 0
            screenOffLevel = -1
        }

        lastTick = now
        lastInteractive = interactive
        lastPlugged = s.isPluggedIn
        save(force = false)
        return finishedCycle
    }

    /** (elapsedMs, percentDropped) for the current screen-off period, or (0, 0). */
    @Synchronized
    fun screenOffDrain(): Pair<Long, Int> {
        if (screenOffSince == 0L || screenOffLevel < 0) return 0L to 0
        return (screenOffNow - screenOffSince) to (screenOffLevel - screenOffLatestLevel).coerceAtLeast(0)
    }

    private fun save(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastSave < 60_000) return
        lastSave = now
        prefs.edit()
            .putLong("screenOn", _screenOnMs.value)
            .putLong("lastCycle", _lastCycleScreenOnMs.value)
            .apply()
    }
}
