package com.soliman.noor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

/** Alarm delivery and rebuilding schedules after a reboot or clock change. */
class AdhanReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val app = ctx.applicationContext
        when (intent.action) {
            Adhan.ACTION_ADHAN, Adhan.ACTION_REMINDER, Adhan.ACTION_FOLLOWUP -> {
                val cue = Adhan.cue(intent) ?: return
                if (!Adhan.claim(app, cue, System.currentTimeMillis())) return
                val svc = Intent(intent).setClass(app, AdhanService::class.java)
                try {
                    if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(svc) else app.startService(svc)
                } catch (_: Exception) {
                    val label = Tracker.PRAYERS.first { it.first == cue.prayer }.second
                    Adhan.postCue(app, cue.action, label)
                }
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
            Adhan.ACTION_ROLLOVER -> Adhan.schedule(app)
        }
    }
}
