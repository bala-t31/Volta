package app.volta.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.volta.MainActivity
import app.volta.R
import app.volta.util.Format
import app.volta.volta

/** Quick Settings tile: "57%" with watts or time left underneath. Tap to open Volta. */
class BatteryTileService : TileService() {

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 2_000)
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        handler.post(ticker)
    }

    override fun onStopListening() {
        handler.removeCallbacks(ticker)
        super.onStopListening()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val s = volta.monitor.refresh()
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_volta)
        if (s == null) {
            tile.label = "Volta"
            tile.state = Tile.STATE_INACTIVE
        } else {
            tile.label = "${s.level}%"
            tile.state = if (s.isPluggedIn) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = if (s.isPluggedIn) "${Format.watts(s.watts)} W · ${Format.headline(s)}" else Format.headline(s)
            }
        }
        tile.updateTile()
    }
}
