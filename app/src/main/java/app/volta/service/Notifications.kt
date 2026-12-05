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

object Notifications {
    const val CHANNEL_STATUS = "volta_status"
    const val CHANNEL_ALERTS = "volta_alerts"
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

    fun status(context: Context, s: BatterySnapshot?): Notification =
        NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_stat_volta)
            .setContentTitle(statusTitle(s))
            .setContentText(statusText(s))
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

    fun alert(context: Context, id: Int, title: String, text: String) {
        val n = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_volta)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        post(context, id, n)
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
