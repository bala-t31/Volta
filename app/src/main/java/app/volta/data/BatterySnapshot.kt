package app.volta.data

import android.os.BatteryManager
import kotlin.math.abs

enum class ChargeStatus {
    Charging, Discharging, NotCharging, Full, Unknown;

    companion object {
        fun from(value: Int): ChargeStatus = when (value) {
            BatteryManager.BATTERY_STATUS_CHARGING -> Charging
            BatteryManager.BATTERY_STATUS_DISCHARGING -> Discharging
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> NotCharging
            BatteryManager.BATTERY_STATUS_FULL -> Full
            else -> Unknown
        }
    }
}

enum class PlugType(val label: String) {
    None("On battery"),
    Ac("Wall charger"),
    Usb("USB"),
    Wireless("Wireless"),
    Dock("Dock");

    companion object {
        private const val PLUGGED_DOCK = 8 // BatteryManager.BATTERY_PLUGGED_DOCK (API 33)

        fun from(value: Int): PlugType = when {
            (value and BatteryManager.BATTERY_PLUGGED_AC) != 0 -> Ac
            (value and BatteryManager.BATTERY_PLUGGED_USB) != 0 -> Usb
            (value and BatteryManager.BATTERY_PLUGGED_WIRELESS) != 0 -> Wireless
            (value and PLUGGED_DOCK) != 0 -> Dock
            else -> None
        }

        fun fromName(name: String): PlugType = entries.firstOrNull { it.name == name } ?: None
    }
}

enum class BatteryHealth(val label: String) {
    Good("Good"),
    Overheat("Overheating"),
    Dead("Dead"),
    OverVoltage("Over voltage"),
    Failure("Failure"),
    Cold("Cold"),
    Unknown("Unknown");

    companion object {
        fun from(value: Int): BatteryHealth = when (value) {
            BatteryManager.BATTERY_HEALTH_GOOD -> Good
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> Overheat
            BatteryManager.BATTERY_HEALTH_DEAD -> Dead
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> OverVoltage
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> Failure
            BatteryManager.BATTERY_HEALTH_COLD -> Cold
            else -> Unknown
        }
    }
}

/**
 * One reading of the battery. [currentMa] is positive while charging and negative while
 * discharging. [avgCurrentMa] is a smoothed version used for time estimates.
 */
data class BatterySnapshot(
    val timestamp: Long,
    val level: Int,
    val status: ChargeStatus,
    val plug: PlugType,
    val health: BatteryHealth,
    val temperatureC: Float,
    val voltageMv: Int,
    val currentMa: Int,
    val avgCurrentMa: Int,
    val chargeCounterMah: Int?,
    val cycleCount: Int?,
    val technology: String,
    val designCapacityMah: Int?,
    val systemTimeToFullMs: Long?,
) {
    val isPluggedIn: Boolean get() = plug != PlugType.None
    val isFull: Boolean get() = isPluggedIn && (status == ChargeStatus.Full || level >= 100)

    /** Power flowing into (or out of) the battery, in watts. Always positive. */
    val watts: Float get() = abs(voltageMv.toLong() * currentMa) / 1_000_000f

    /** Full-charge capacity as the fuel gauge currently sees it. */
    val estimatedFullCapacityMah: Int?
        get() = chargeCounterMah?.takeIf { level in 10..100 }?.let { it * 100 / level }

    val estimatedHealthPercent: Int?
        get() {
            val estimate = estimatedFullCapacityMah ?: return null
            val design = designCapacityMah ?: return null
            return (estimate * 100 / design).coerceIn(1, 110)
        }

    val timeToFullMs: Long?
        get() {
            if (!isPluggedIn || isFull) return null
            systemTimeToFullMs?.let { return it }
            val capacity = estimatedFullCapacityMah ?: designCapacityMah ?: return null
            if (avgCurrentMa < 50) return null
            val remainingMah = capacity * (100 - level) / 100f
            return (remainingMah / avgCurrentMa * 3_600_000L).toLong()
        }

    val timeLeftMs: Long?
        get() {
            if (isPluggedIn) return null
            val counter = chargeCounterMah ?: return null
            val drain = -avgCurrentMa
            if (drain < 30) return null
            return (counter.toFloat() / drain * 3_600_000L).toLong()
                .coerceAtMost(99L * 3_600_000L)
        }
}
