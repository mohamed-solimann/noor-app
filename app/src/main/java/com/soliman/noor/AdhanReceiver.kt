package com.soliman.noor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * The alarms: a prayer coming in, the ten-minute warning before it, and the system events that move
 * the times (a reboot, the clock or the timezone changing, the app being updated).
 *
 * Both sounds are played by [AdhanService] as a foreground service, so they come out with the app
 * closed and the phone locked. If the system refuses to start the service, the warning still goes
 * out as a notification rather than nothing at all.
 */
class AdhanReceiver : BroadcastReceiver() {

    override fun onReceive(ctx: Context, intent: Intent) {
        val app = ctx.applicationContext
        when (intent.action) {
            Adhan.ACTION_ADHAN, Adhan.ACTION_REMINDER -> {
                val action = intent.action.orEmpty()
                val prayer = intent.getStringExtra(Adhan.EXTRA_PRAYER).orEmpty()
                val svc = Intent(app, AdhanService::class.java)
                    .setAction(action)
                    .putExtra(Adhan.EXTRA_PRAYER, prayer)
                try {
                    if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(svc) else app.startService(svc)
                } catch (e: Exception) {
                    // If the system refuses the start, he still gets the words on the screen.
                    val label = Tracker.PRAYERS.firstOrNull { it.first == prayer }?.second ?: "الصلاة"
                    Adhan.postReminder(app, label, false)
                }
                Adhan.schedule(app)
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> Adhan.schedule(app)
        }
    }
}
