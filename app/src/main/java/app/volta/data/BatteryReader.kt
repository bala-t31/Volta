package app.volta.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Reads raw battery values and cleans up the differences between phone makers:
 * some report current in µA, some in mA, and the sign convention varies.
 */
class BatteryReader(private val context: Context) {

    private val manager: BatteryManager = context.getSystemService(BatteryManager::class.java)

    /** Learned once we see an unmistakable reading. */
    @Volatile private var microAmps: Boolean? = null
    @Volatile private var dischargeIsNegative: Boolean? = null

    val designCapacityMah: Int? by lazy { readDesignCapacity() }

    fun read(sticky: Intent? = null): BatterySnapshot? {
        val intent = sticky
            ?: context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return null

        val rawLevel = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val level = if (rawLevel >= 0 && scale > 0) {
            (rawLevel * 100f / scale).roundToInt()
        } else {
            manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        }.coerceIn(0, 100)

        val status = ChargeStatus.from(intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1))
        val plug = PlugType.from(intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0))

        var voltage = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
        if (voltage in 1..99) voltage *= 1000 // a few devices report volts

        val current = normalizeCurrent(
            raw = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW),
            status = status,
            plugged = plug != PlugType.None,
        )

        return BatterySnapshot(
            timestamp = System.currentTimeMillis(),
            level = level,
            status = status,
            plug = plug,
            health = BatteryHealth.from(intent.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)),
            temperatureC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f,
            voltageMv = voltage,
            currentMa = current,
            avgCurrentMa = current,
            chargeCounterMah = normalizeCounter(
                manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            ),
            cycleCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                intent.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1).takeIf { it >= 0 }
            } else null,
            technology = intent.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)
                ?.takeIf { it.isNotBlank() } ?: "Unknown",
            designCapacityMah = designCapacityMah,
            systemTimeToFullMs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                manager.computeChargeTimeRemaining().takeIf { it > 0 }
            } else null,
        )
    }

    private fun normalizeCurrent(raw: Int, status: ChargeStatus, plugged: Boolean): Int {
        if (raw == Int.MIN_VALUE || raw == 0) return 0
        val magnitude = abs(raw.toLong())

        // No phone pulls more than ~12 A, so anything above that must be µA.
        if (magnitude > 12_000) microAmps = true
        val isMicro = microAmps ?: (magnitude >= 10_000)
        val ma = (if (isMicro) magnitude / 1000 else magnitude).toInt()

        // Learn the sign convention from a reading we know is a discharge.
        if (!plugged && status == ChargeStatus.Discharging) dischargeIsNegative = raw < 0

        val convention = dischargeIsNegative
        return when {
            convention != null -> if ((raw < 0) == convention) -ma else ma
            plugged -> ma
            else -> -ma
        }
    }

    private fun normalizeCounter(raw: Int): Int? = when {
        raw == Int.MIN_VALUE || raw <= 0 -> null
        raw > 100_000 -> raw / 1000 // µAh
        raw >= 100 -> raw // already mAh
        else -> null
    }

    /** Design capacity isn't public API; PowerProfile works on most phones. */
    @SuppressLint("PrivateApi")
    private fun readDesignCapacity(): Int? = try {
        val cls = Class.forName("com.android.internal.os.PowerProfile")
        val profile = cls.getConstructor(Context::class.java).newInstance(context)
        val capacity = cls.getMethod("getBatteryCapacity").invoke(profile) as Double
        capacity.roundToInt().takeIf { it in 500..30_000 }
    } catch (_: Throwable) {
        null
    }
}
