package app.volta.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.volta.MainActivity
import app.volta.data.BatterySnapshot
import app.volta.ui.theme.AccentOptions
import app.volta.util.Format
import app.volta.volta

/**
 * iOS-style home-screen widget: rounded, translucent, big numbers, accent ring.
 * Small (2×2): ring + percentage. Medium (4×2): ring, percentage, status and stats.
 * Follows the system light/dark mode and the accent chosen in Volta's settings.
 */
class VoltaWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val c = context.volta
        val s = c.monitor.refresh() ?: c.monitor.snapshot.value
        val accentOption = AccentOptions.getOrElse(c.settings.settings.value.accent) { AccentOptions[0] }
        val ring = ringBitmap(s?.level ?: 0, accentOption.dark.toArgb())
        provideContent {
            WidgetBody(s, accentOption.dark, accentOption.light, ring)
        }
    }

    companion object {
        private val SMALL = DpSize(110.dp, 110.dp)
        private val MEDIUM = DpSize(250.dp, 110.dp)

        suspend fun refreshAll(context: Context) {
            VoltaWidget().updateAll(context)
        }

        private fun ringBitmap(level: Int, accent: Int): Bitmap {
            val size = 240
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val stroke = 26f
            val rect = RectF(stroke / 2, stroke / 2, size - stroke / 2, size - stroke / 2)
            val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = stroke; color = 0x33888888
            }
            val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND; color = accent
            }
            canvas.drawArc(rect, 0f, 360f, false, track)
            canvas.drawArc(rect, -90f, 360f * level.coerceIn(0, 100) / 100f, false, arc)
            return bmp
        }
    }
}

class VoltaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = VoltaWidget()
}

private val Primary = ColorProvider(day = Color(0xFF0B0B0F), night = Color(0xFFF5F5F7))
private val Secondary = ColorProvider(day = Color(0xFF6E6E73), night = Color(0xFF98989F))
private val Surface = ColorProvider(day = Color(0xEBFFFFFF), night = Color(0xE01C1C1E))

@Composable
private fun WidgetBody(s: BatterySnapshot?, accentDark: Color, accentLight: Color, ring: Bitmap) {
    val accent = ColorProvider(day = accentLight, night = accentDark)
    val wide = LocalSize.current.width >= 250.dp
    val level = s?.level ?: 0
    val headline = s?.let { Format.headline(it) } ?: "Open Volta"

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .cornerRadius(26.dp)
            .background(Surface)
            .clickable(actionStartActivity<MainActivity>())
            .padding(14.dp),
    ) {
        if (!wide) {
            Column(modifier = GlanceModifier.fillMaxSize()) {
                Box(contentAlignment = Alignment.Center) {
                    Image(ImageProvider(ring), contentDescription = null, modifier = GlanceModifier.size(44.dp))
                    Text("⚡", style = TextStyle(color = accent, fontSize = 15.sp))
                }
                Spacer(GlanceModifier.defaultWeight())
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("$level", style = TextStyle(color = Primary, fontSize = 40.sp, fontWeight = FontWeight.Bold))
                    Text("%", style = TextStyle(color = Secondary, fontSize = 16.sp, fontWeight = FontWeight.Medium))
                }
                Text(headline, style = TextStyle(color = if (s?.isPluggedIn == true) accent else Secondary, fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1)
            }
        } else {
            Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Box(contentAlignment = Alignment.Center) {
                    Image(ImageProvider(ring), contentDescription = null, modifier = GlanceModifier.size(88.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("$level", style = TextStyle(color = Primary, fontSize = 26.sp, fontWeight = FontWeight.Bold))
                        Text("%", style = TextStyle(color = Secondary, fontSize = 11.sp))
                    }
                }
                Spacer(GlanceModifier.width(16.dp))
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text("VOLTA", style = TextStyle(color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold))
                    Spacer(GlanceModifier.height(2.dp))
                    Text(headline, style = TextStyle(color = Primary, fontSize = 17.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    Spacer(GlanceModifier.height(8.dp))
                    Row {
                        Stat("Power", s?.let { "${Format.watts(it.watts)} W" } ?: "—")
                        Spacer(GlanceModifier.width(14.dp))
                        Stat("Temp", s?.let { "${Format.temp(it.temperatureC)}°" } ?: "—")
                        Spacer(GlanceModifier.width(14.dp))
                        Stat("Health", s?.estimatedHealthPercent?.let { "$it%" } ?: "—")
                    }
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(label, style = TextStyle(color = Secondary, fontSize = 10.sp, fontWeight = FontWeight.Medium))
        Text(value, style = TextStyle(color = Primary, fontSize = 13.sp, fontWeight = FontWeight.Bold))
    }
}
