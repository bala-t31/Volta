package app.volta.service

import app.volta.data.BatterySnapshot
import app.volta.data.db.ChargeSession
import app.volta.data.db.ChargeSessionDao
import kotlin.math.max

/** Turns the stream of snapshots into saved charge sessions (plug in → unplug). */
class SessionTracker(private val dao: ChargeSessionDao) {

    private var active: ChargeSession? = null
    private var lastSampleAt = 0L
    private var lastWriteAt = 0L

    suspend fun restore() {
        active = dao.getActive()
    }

    /** [screenOnBeforeMs] is the screen time of the discharge that just ended, when a charge starts. */
    suspend fun onSnapshot(s: BatterySnapshot, screenOnBeforeMs: Long?) {
        val current = active

        if (!s.isPluggedIn) {
            if (current != null) close(current, s)
            return
        }

        if (current == null) {
            val fresh = ChargeSession(
                startTime = s.timestamp,
                startLevel = s.level,
                endLevel = s.level,
                plugType = s.plug.name,
                maxTempC = s.temperatureC,
                avgTempC = s.temperatureC,
                screenOnBeforeMs = screenOnBeforeMs ?: 0L,
            )
            active = fresh.copy(id = dao.insert(fresh))
            lastSampleAt = s.timestamp
            lastWriteAt = s.timestamp
            return
        }

        // Integrate current over time to measure how much charge actually went in.
        val dtMs = if (lastSampleAt > 0) (s.timestamp - lastSampleAt).coerceIn(0L, 120_000L) else 0L
        lastSampleAt = s.timestamp
        val addedMah = if (s.currentMa > 0) s.currentMa * dtMs / 3_600_000f else 0f
        val n = current.sampleCount + 1

        // Welford's running mean/variance for power stability.
        val delta = s.watts - current.avgWatts
        val mean = current.avgWatts + delta / n
        val m2 = current.wattM2 + delta * (s.watts - mean)

        val updated = current.copy(
            endLevel = s.level,
            chargedMah = current.chargedMah + addedMah,
            peakWatts = max(current.peakWatts, s.watts),
            avgWatts = mean,
            wattM2 = m2,
            sampleCount = n,
            maxTempC = max(current.maxTempC, s.temperatureC),
            avgTempC = current.avgTempC + (s.temperatureC - current.avgTempC) / n,
        )
        active = updated

        if (s.timestamp - lastWriteAt >= 15_000) {
            lastWriteAt = s.timestamp
            // Don't overwrite a charger name the user typed meanwhile.
            val named = updated.copy(chargerName = dao.getActive()?.chargerName ?: updated.chargerName)
            active = named
            dao.update(named)
        }
    }

    private suspend fun close(session: ChargeSession, s: BatterySnapshot) {
        active = null
        lastSampleAt = 0
        // Keep a name the user may have set while charging.
        val latestName = dao.getActive()?.takeIf { it.id == session.id }?.chargerName ?: session.chargerName
        val finished = session.copy(endTime = s.timestamp, endLevel = s.level, chargerName = latestName)
        val tooShort = s.timestamp - finished.startTime < 60_000 && finished.gainedPercent <= 0
        if (tooShort) dao.delete(finished) else dao.update(finished)
    }
}
