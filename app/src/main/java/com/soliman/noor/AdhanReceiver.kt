package com.soliman.noor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * The alarms: a prayer coming in, the ten-minute warning before it, and the system events that move
 * the times (a reboot, the clock or the timezone changing, the app being updated).
 *
 * The adhan itself is played by [AdhanService]; the warning is a notification plus the same words
 * spoken in formal Arabic. If the phone has no Arabic voice the notification still goes out, with
 * the phone's own sound, so a missing voice never turns into a silent reminder.
 */
class AdhanReceiver : BroadcastReceiver() {

    override fun onReceive(ctx: Context, intent: Intent) {
        val app = ctx.applicationContext
        when (intent.action) {
            Adhan.ACTION_ADHAN -> {
                val prayer = intent.getStringExtra(Adhan.EXTRA_PRAYER).orEmpty()
                val svc = Intent(app, AdhanService::class.java)
                    .setAction(Adhan.ACTION_ADHAN)
                    .putExtra(Adhan.EXTRA_PRAYER, prayer)
                try {
                    if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(svc) else app.startService(svc)
                } catch (e: Exception) {
                    // If the system refuses the start, he still gets the notification.
                    val label = Tracker.PRAYERS.firstOrNull { it.first == prayer }?.second ?: "الصلاة"
                    Adhan.postReminder(app, label, false)
                }
                Adhan.schedule(app)
            }
            Adhan.ACTION_REMINDER -> {
                val prayer = intent.getStringExtra(Adhan.EXTRA_PRAYER).orEmpty()
                remind(app, prayer, goAsync())
                Adhan.schedule(app)
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> Adhan.schedule(app)
        }
    }

    private fun remind(ctx: Context, prayer: String, pending: BroadcastReceiver.PendingResult) {
        val label = Tracker.PRAYERS.firstOrNull { it.first == prayer }?.second ?: "الصلاة"
        val words = Adhan.reminderText(label)
        var settled = false
        var engine: TextToSpeech? = null

        fun settle(spoken: Boolean) {
            if (settled) return
            settled = true
            Adhan.postReminder(ctx, label, spoken)
            pending.finish()
        }

        engine = TextToSpeech(ctx) { status ->
            if (settled) return@TextToSpeech
            if (status != TextToSpeech.SUCCESS) {
                settle(false)
                return@TextToSpeech
            }
            val lang = try {
                engine?.setLanguage(Locale("ar")) ?: TextToSpeech.LANG_NOT_SUPPORTED
            } catch (e: Exception) {
                TextToSpeech.LANG_NOT_SUPPORTED
            }
            if (lang == TextToSpeech.LANG_MISSING_DATA || lang == TextToSpeech.LANG_NOT_SUPPORTED) {
                settle(false)
                return@TextToSpeech
            }
            try {
                engine?.speak(words, TextToSpeech.QUEUE_FLUSH, null, "noor_reminder")
            } catch (e: Exception) {
                settle(false)
                return@TextToSpeech
            }
            settle(true)
            // Let the sentence finish before letting the engine go.
            Handler(Looper.getMainLooper()).postDelayed({ engine?.shutdown() }, 20_000)
        }
        // A voice that never comes up must not mean silence: after a few seconds the notification
        // goes out with the phone's own sound instead.
        Handler(Looper.getMainLooper()).postDelayed({ settle(false) }, 4_000)
    }
}
