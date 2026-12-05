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

    suspend fun onSnapshot(s: BatterySnapshot) {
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

        val updated = current.copy(
            endLevel = s.level,
            chargedMah = current.chargedMah + addedMah,
            peakWatts = max(current.peakWatts, s.watts),
            avgWatts = current.avgWatts + (s.watts - current.avgWatts) / n,
            sampleCount = n,
            maxTempC = max(current.maxTempC, s.temperatureC),
        )
        active = updated

        if (s.timestamp - lastWriteAt >= 15_000) {
            lastWriteAt = s.timestamp
            dao.update(updated)
        }
    }

    private suspend fun close(session: ChargeSession, s: BatterySnapshot) {
        active = null
        lastSampleAt = 0
        val finished = session.copy(endTime = s.timestamp, endLevel = s.level)
        val tooShort = finished.endTime!! - finished.startTime < 60_000 && finished.gainedPercent <= 0
        if (tooShort) dao.delete(finished) else dao.update(finished)
    }
}
