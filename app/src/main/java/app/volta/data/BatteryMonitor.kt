package app.volta.data

import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Single source of truth for live battery state, shared by the UI and the service. */
class BatteryMonitor(private val reader: BatteryReader) {

    private val _snapshot = MutableStateFlow<BatterySnapshot?>(null)
    val snapshot: StateFlow<BatterySnapshot?> = _snapshot.asStateFlow()

    /** Watts samples for the current charging session (about one per second). */
    private val _wattHistory = MutableStateFlow<List<Float>>(emptyList())
    val wattHistory: StateFlow<List<Float>> = _wattHistory.asStateFlow()

    private var smoothedCurrent: Float? = null
    private var lastPlugged: Boolean? = null
    private var lastSampleAt = 0L

    @Synchronized
    fun refresh(sticky: Intent? = null): BatterySnapshot? {
        val raw = reader.read(sticky) ?: return null

        if (lastPlugged != raw.isPluggedIn) {
            smoothedCurrent = null
            _wattHistory.value = emptyList()
            lastPlugged = raw.isPluggedIn
        }

        val smoothed = smoothedCurrent?.let { it + SMOOTHING * (raw.currentMa - it) }
            ?: raw.currentMa.toFloat()
        smoothedCurrent = smoothed

        val snapshot = raw.copy(avgCurrentMa = smoothed.roundToInt())
        _snapshot.value = snapshot

        if (snapshot.isPluggedIn && snapshot.timestamp - lastSampleAt >= 900) {
            lastSampleAt = snapshot.timestamp
            _wattHistory.update { (it + snapshot.watts).takeLast(MAX_SAMPLES) }
        }
        return snapshot
    }

    private companion object {
        const val SMOOTHING = 0.2f
        const val MAX_SAMPLES = 180
    }
}

/** True when charging power swings a lot — a sign of a worn cable or weak charger. */
fun List<Float>.looksUnstable(): Boolean {
    if (size < 20) return false
    val window = takeLast(30)
    val mean = window.average()
    if (mean < 1.0) return false
    val variance = window.sumOf { (it - mean) * (it - mean) } / window.size
    return sqrt(variance) / mean > 0.35
}
