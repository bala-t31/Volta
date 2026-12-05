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
import app.volta.volta
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Keeps Volta measuring in the background: logs charge sessions, fires alarms and
 * keeps the live status notification up to date. Polls every 2 s while plugged in
 * and every 30 s on battery, and wakes instantly on plug/unplug.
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

    override fun onCreate() {
        super.onCreate()
        val container = volta

        ServiceCompat.startForeground(
            this,
            Notifications.ID_STATUS,
            Notifications.status(this, container.monitor.refresh()),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else 0,
        )

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        val tracker = SessionTracker(container.database.sessions())
        val alarms = AlarmEngine(this, container.alarms)

        lifecycleScope.launch {
            tracker.restore()
            while (isActive) {
                val s = container.monitor.refresh()
                if (s != null) {
                    tracker.onSnapshot(s)
                    alarms.check(s)
                    val title = Notifications.statusTitle(s)
                    val text = Notifications.statusText(s)
                    if (title != lastTitle || text != lastText) {
                        lastTitle = title
                        lastText = text
                        Notifications.post(this@MonitorService, Notifications.ID_STATUS, Notifications.status(this@MonitorService, s))
                    }
                }
                runCatching { container.updater.checkIfDue() }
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
            ContextCompat.startForegroundService(context, Intent(context, MonitorService::class.java))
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
