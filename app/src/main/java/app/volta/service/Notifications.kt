package app.volta.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.volta.MainActivity
import app.volta.R
import app.volta.data.BatterySnapshot
import app.volta.update.AppUpdate
import app.volta.update.UpdateActionReceiver
import app.volta.util.Format
import app.volta.volta
import java.time.LocalTime

object Notifications {
    const val CHANNEL_STATUS = "volta_status"
    const val CHANNEL_ALERTS = "volta_alerts"
    const val CHANNEL_ALERTS_QUIET = "volta_alerts_quiet"
    private const val ID_ALERT = 100
    const val CHANNEL_UPDATES = "volta_updates_popup"
    private const val OLD_CHANNEL_UPDATES = "volta_updates"
    const val ID_STATUS = 1
    const val ID_UPDATE = 200

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_STATUS, "Live battery status", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Percentage, watts and time to full while Volta monitors your battery."
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS, "Battery alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Charge limit, low battery and high temperature alerts."
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS_QUIET, "Quiet battery alerts", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Slow charge, low battery and fast drain, plus all alerts during quiet hours. No sound or pop-up."
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_UPDATES, "App updates", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Pops up when a new version of Volta is ready."
            }
        )
        // Channel importance can't be raised after creation, so retire the old quiet one.
        nm.deleteNotificationChannel(OLD_CHANNEL_UPDATES)
    }

    fun updateAvailable(context: Context, update: AppUpdate) {
        val download = PendingIntent.getBroadcast(
            context, 1,
            Intent(context, UpdateActionReceiver::class.java).setAction(UpdateActionReceiver.ACTION_DOWNLOAD),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_volta)
            .setContentTitle("Volta ${update.version} is here ⚡")
            .setContentText("Tap to update — it only takes a moment.")
            .setStyle(NotificationCompat.BigTextStyle().bigText(releaseSummary(update)))
            .setContentIntent(download)
            .addAction(0, "Update now", download)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .build()
        post(context, ID_UPDATE, n)
    }

    fun updateReady(context: Context, update: AppUpdate, installIntent: Intent) {
        val install = PendingIntent.getActivity(
            context, 2, installIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_volta)
            .setContentTitle("Volta ${update.version} is ready")
            .setContentText("Tap to install.")
            .setContentIntent(install)
            .addAction(0, "Install", install)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        post(context, ID_UPDATE, n)
    }

    fun statusTitle(s: BatterySnapshot?): String = when {
        s == null -> "Volta is monitoring"
        s.isPluggedIn -> "${s.level}% · ${Format.headline(s)}"
        else -> "${s.level}% · ${Format.headline(s)}"
    }

    fun statusText(s: BatterySnapshot?): String = when {
        s == null -> "Reading battery…"
        s.isPluggedIn -> "⚡ ${Format.watts(s.watts)} W · ${Format.temp(s.temperatureC)}°C · ${s.plug.label}"
        else -> "${Format.temp(s.temperatureC)}°C · ${Format.volts(s.voltageMv)} V"
    }

    fun status(context: Context, s: BatterySnapshot?): Notification {
        val live = context.volta.settings.settings.value.liveNotification
        return NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_stat_volta)
            .setContentTitle(if (live) statusTitle(s) else "Volta is looking after your battery")
            .setContentText(if (live) statusText(s) else "Open Volta for live stats")
            .setContentIntent(openApp(context))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    /** First few lines of the release notes, cleaned of markdown, for the notification. */
    fun releaseSummary(update: AppUpdate): String {
        val lines = update.notes.lines()
            .map { it.trim().removePrefix("*").removePrefix("-").removePrefix("#").trim() }
            .filter { it.isNotEmpty() && !it.startsWith("http") && !it.contains("Full Changelog") && !it.startsWith("What's Changed") }
            .take(3)
        return if (lines.isEmpty()) "Tap to update — it only takes a moment." else lines.joinToString("\n")
    }

    @SuppressLint("MissingPermission")
    fun post(context: Context, id: Int, notification: Notification) {
        if (!canPost(context)) return
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    /** True between 11 PM and 7 AM when quiet hours are on. */
    fun inQuietHours(context: Context): Boolean {
        if (!context.volta.settings.settings.value.quietHours) return false
        val hour = LocalTime.now().hour
        return hour >= 23 || hour < 7
    }

    /** All alarms share one slot, so a new alert replaces the previous one instead of stacking. */
    fun alert(context: Context, title: String, text: String, popUp: Boolean) {
        val loud = popUp && !inQuietHours(context)
        val n = NotificationCompat.Builder(context, if (loud) CHANNEL_ALERTS else CHANNEL_ALERTS_QUIET)
            .setSmallIcon(R.drawable.ic_stat_volta)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .setOnlyAlertOnce(!loud)
            .setSilent(!loud)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(if (loud) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
            .build()
        post(context, ID_ALERT, n)
    }

    private fun canPost(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
