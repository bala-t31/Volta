package app.volta.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import app.volta.data.PlugType
import app.volta.volta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Writes charge sessions and level history to a CSV and returns a share sheet intent. */
object Export {
    suspend fun historyCsv(context: Context): Intent = withContext(Dispatchers.IO) {
        val db = context.volta.database
        val sessions = db.sessions().all()
        val levels = db.samples().allLevels()
        val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault())
        fun t(ms: Long) = fmt.format(Instant.ofEpochMilli(ms))

        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "volta-history.csv")
        file.bufferedWriter().use { w ->
            w.appendLine("# Charge sessions")
            w.appendLine("start,end,charger,start_level,end_level,gained_percent,charged_mah,avg_watts,peak_watts,max_temp_c,screen_on_before_min")
            sessions.forEach { s ->
                val name = (s.chargerName ?: PlugType.fromName(s.plugType).label).replace(",", " ")
                w.appendLine(
                    listOf(
                        t(s.startTime), s.endTime?.let { t(it) } ?: "charging", name,
                        s.startLevel, s.endLevel, s.gainedPercent,
                        String.format(Locale.US, "%.0f", s.chargedMah),
                        String.format(Locale.US, "%.2f", s.avgWatts),
                        String.format(Locale.US, "%.2f", s.peakWatts),
                        String.format(Locale.US, "%.1f", s.maxTempC),
                        s.screenOnBeforeMs / 60_000,
                    ).joinToString(",")
                )
            }
            w.appendLine()
            w.appendLine("# Battery level history")
            w.appendLine("time,level,charging,temp_c")
            levels.forEach { l ->
                w.appendLine("${t(l.time)},${l.level},${l.charging},${String.format(Locale.US, "%.1f", l.tempC)}")
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/csv")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "Volta battery history")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        Intent.createChooser(send, "Export battery history")
    }
}
