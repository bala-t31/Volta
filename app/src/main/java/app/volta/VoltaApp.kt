package app.volta

import android.app.Application
import android.content.Context
import app.volta.alarms.AlarmStore
import app.volta.data.BatteryMonitor
import app.volta.data.BatteryReader
import app.volta.data.SettingsStore
import app.volta.data.UsageTracker
import app.volta.data.db.VoltaDatabase
import app.volta.service.Notifications
import app.volta.update.Updater

class VoltaApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        container = AppContainer(this)
    }
}

/** Simple manual dependency container — no DI framework needed at this size. */
class AppContainer(context: Context) {
    val reader = BatteryReader(context)
    val monitor = BatteryMonitor(reader)
    val database: VoltaDatabase = VoltaDatabase.build(context)
    val alarms = AlarmStore(context)
    val settings = SettingsStore(context)
    val usage = UsageTracker(context)
    val updater = Updater(context)
}

val Context.volta: AppContainer
    get() = (applicationContext as VoltaApp).container
