package app.volta.util

import app.volta.data.BatterySnapshot
import app.volta.data.ChargeStatus
import java.text.NumberFormat
import java.util.Locale

object Format {
    fun duration(ms: Long): String {
        val totalMin = (ms / 60_000).coerceAtLeast(0)
        val h = totalMin / 60
        val m = totalMin % 60
        return when {
            totalMin < 1 -> "<1m"
            h == 0L -> "${m}m"
            m == 0L -> "${h}h"
            else -> "${h}h ${m}m"
        }
    }

    fun watts(w: Float): String = String.format(Locale.US, "%.1f", w)

    fun temp(c: Float): String = String.format(Locale.US, "%.1f", c)

    fun volts(mv: Int): String = String.format(Locale.US, "%.2f", mv / 1000f)

    fun number(n: Int): String = NumberFormat.getIntegerInstance(Locale.US).format(n)

    /** "Full in 1h 12m", "About 8h left", "Fully charged"… */
    fun headline(s: BatterySnapshot): String = when {
        s.isFull -> "Fully charged"
        s.isPluggedIn && s.status == ChargeStatus.NotCharging -> "Plugged in, not charging"
        s.isPluggedIn -> s.timeToFullMs?.let { "Full in ${duration(it)}" } ?: "Charging"
        else -> s.timeLeftMs?.let { "About ${duration(it)} left" } ?: "On battery"
    }
}
