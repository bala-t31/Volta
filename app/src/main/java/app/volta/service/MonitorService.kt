package app.volta.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import app.volta.alarms.AlarmEngine
import app.volta.data.db.HealthSample
import app.volta.data.db.LevelSample
import app.volta.volta
import app.volta.widget.VoltaWidget
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate

/**
 * Keeps Volta measuring in the background: logs charge sessions and level history,
 * tracks screen time, fires alarms, refreshes widgets and the live notification.
 * Polls every 2 s while plugged in and every 30 s on battery, and wakes instantly on
 * plug/unplug and screen on/off. Stops itself if "Active monitoring" is turned off.
 */
class MonitorService : LifecycleService() {

    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            wake.trySend(Unit)
        }
    }
    private var lastTitle = ""
    private var lastText = ""
    private var lastNotifLevel = -1
    private var lastNotifPlugged: Boolean? = null
    private var lastNotifLive: Boolean? = null
    private var lastNotifAt = 0L

    private var lastSampleLevel = -1
    private var lastSamplePlugged: Boolean? = null
    private var lastSampleAt = 0L
    private var lastHealthDay = -1L
    private var lastPruneAt = 0L

    private var lastWidgetLevel = -1
    private var lastWidgetPlugged: Boolean? = null
    private var lastWidgetAt = 0L

    override fun onCreate() {
        super.onCreate()
        val c = volta

        ServiceCompat.startForeground(
            this,
            Notifications.ID_STATUS,
            Notifications.status(this, c.monitor.refresh()),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else 0,
        )

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        val tracker = SessionTracker(c.database.sessions())
        val samples = c.database.samples()
        val alarms = AlarmEngine(this, c.alarms)

        lifecycleScope.launch {
            tracker.restore()
            while (isActive) {
                if (!c.settings.settings.value.monitoring) {
                    stopSelf()
                    break
                }
                val s = c.monitor.refresh()
                if (s != null) {
                    val finishedCycle = c.usage.tick(s)
                    tracker.onSnapshot(s, finishedCycle)
                    alarms.check(s, c.usage)

                    // Level history for the 24 h chart (on change, or every 10 min).
                    if (s.level != lastSampleLevel || s.isPluggedIn != lastSamplePlugged ||
                        s.timestamp - lastSampleAt > 10 * 60_000L
                    ) {
                        lastSampleLevel = s.level
                        lastSamplePlugged = s.isPluggedIn
                        lastSampleAt = s.timestamp
                        runCatching {
                            samples.insertLevel(LevelSample(time = s.timestamp, level = s.level, charging = s.isPluggedIn, tempC = s.temperatureC))
                        }
                    }

                    // One health estimate per day for the long-term trend.
                    val today = LocalDate.now().toEpochDay()
                    val capacity = s.estimatedFullCapacityMah
                    if (today != lastHealthDay && capacity != null && s.level >= 30) {
                        lastHealthDay = today
                        runCatching { samples.upsertHealth(HealthSample(today, capacity, s.estimatedHealthPercent)) }
                    }

                    if (s.timestamp - lastPruneAt > 24 * 3_600_000L) {
                        lastPruneAt = s.timestamp
                        runCatching { samples.pruneLevels(s.timestamp - 30L * 24 * 3_600_000L) }
                    }

                    // Live notification: refresh right away when the % or charging state changes,
                    // otherwise at most once a minute — no constant flicker.
                    val live = c.settings.settings.value.liveNotification
                    val title = Notifications.statusTitle(s)
                    val text = Notifications.statusText(s)
                    val stateChanged = s.level != lastNotifLevel || s.isPluggedIn != lastNotifPlugged || live != lastNotifLive
                    val due = s.timestamp - lastNotifAt >= 60_000L
                    if (stateChanged || (live && due && (title != lastTitle || text != lastText))) {
                        lastTitle = title
                        lastText = text
                        lastNotifLevel = s.level
                        lastNotifPlugged = s.isPluggedIn
                        lastNotifLive = live
                        lastNotifAt = s.timestamp
                        Notifications.post(this@MonitorService, Notifications.ID_STATUS, Notifications.status(this@MonitorService, s))
                    }

                    // Home-screen widgets.
                    if (s.level != lastWidgetLevel || s.isPluggedIn != lastWidgetPlugged ||
                        s.timestamp - lastWidgetAt > 5 * 60_000L
                    ) {
                        lastWidgetLevel = s.level
                        lastWidgetPlugged = s.isPluggedIn
                        lastWidgetAt = s.timestamp
                        launch { runCatching { VoltaWidget.refreshAll(this@MonitorService) } }
                    }
                }
                runCatching { c.updater.checkIfDue() }
                val interval = if (s?.isPluggedIn == true) 2_000L else 30_000L
                withTimeoutOrNull(interval) { wake.receive() }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterReceiver(receiver)
        super.onDestroy()
    }

    companion object {
        fun start(context: Context) {
            if (!context.volta.settings.settings.value.monitoring) return
            ContextCompat.startForegroundService(context, Intent(context, MonitorService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MonitorService::class.java))
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            MonitorService.start(context)
        }
    }
}
