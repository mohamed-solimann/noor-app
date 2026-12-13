package com.soliman.noor

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import java.util.Calendar
import java.util.Locale

/**
 * «صلِّ على محمد»: a short reminder the app says on its own, every quarter, half or whole hour,
 * inside a window he sets (ten in the morning to ten at night, for instance).
 *
 * The scheduling rules are the ones the prayer reminders already follow, because the same things go
 * wrong with a repeating sound: one exact alarm at a time, re-armed after each one, so a phone that
 * was off for hours comes back to a single reminder rather than a pile of them; the window is
 * checked at the moment of firing and again when the next one is worked out, so nothing sounds
 * before the window opens or after it closes; and a reboot, a clock change or a timezone change
 * re-arms from now instead of replaying what was missed.
 */
object SalatReminder {
    const val ACTION_FIRE = "com.soliman.noor.salat.FIRE"
    const val CHANNEL = "salat_reminder"
    const val EXTRA_FROM_ALARM = "from_alarm"

    private const val REQUEST = 71
    private const val PREFS = "noor_settings"

    /** What he hears and reads. Written with the shadda, the way it is said. */
    const val WORDS = "صلِّ على محمد"

    private fun sp(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun enabled(ctx: Context): Boolean = sp(ctx).getBoolean("salat_on", false)
    fun interval(ctx: Context): Int = sp(ctx).getInt("salat_interval", 30).let { if (it in setOf(15, 30, 60)) it else 30 }
    fun startMinute(ctx: Context): Int = sp(ctx).getInt("salat_start", 10 * 60).coerceIn(0, 24 * 60 - 1)
    fun endMinute(ctx: Context): Int = sp(ctx).getInt("salat_end", 22 * 60).coerceIn(0, 24 * 60 - 1)

    fun setEnabled(ctx: Context, value: Boolean) {
        sp(ctx).edit().putBoolean("salat_on", value).apply()
        if (value) schedule(ctx) else stop(ctx)
    }

    fun setInterval(ctx: Context, minutes: Int) {
        sp(ctx).edit().putInt("salat_interval", minutes).apply()
        if (enabled(ctx)) schedule(ctx)
    }

    fun setWindow(ctx: Context, start: Int, end: Int) {
        sp(ctx).edit().putInt("salat_start", start).putInt("salat_end", end).apply()
        if (enabled(ctx)) schedule(ctx)
    }

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        // The words themselves are spoken, so the notification stays quiet: one sound, not two.
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "الصلاة على النبي", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
            }
        )
    }

    private fun atMinute(day: Calendar, minute: Int): Calendar = (day.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, minute / 60)
        set(Calendar.MINUTE, minute % 60)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    /** True while the clock is inside his window. A window that ends before it starts runs overnight. */
    fun insideWindow(ctx: Context, now: Calendar): Boolean {
        val minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val start = startMinute(ctx)
        val end = endMinute(ctx)
        return if (start <= end) minute in start until end else minute >= start || minute < end
    }

    /** The next moment a reminder is due, always inside the window and always strictly after now.
     *  The window is taken one day at a time and the first one still open wins, which is what makes
     *  a window that runs past midnight read as a window that runs past midnight. */
    fun nextAt(ctx: Context, now: Calendar): Calendar {
        val step = interval(ctx)
        val start = startMinute(ctx)
        val end = endMinute(ctx)
        val todayStart = atMinute(now, start)
        val anchors = listOf(-1, 0, 1, 2).map { offset ->
            (todayStart.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, offset) }
        }
        for (anchor in anchors) {
            val close = atMinute(anchor, end)
            if (end <= start) close.add(Calendar.DAY_OF_MONTH, 1)
            if (now.timeInMillis < anchor.timeInMillis) return anchor
            if (now.timeInMillis >= close.timeInMillis) continue
            val elapsed = (now.timeInMillis - anchor.timeInMillis) / 60_000L
            val slot = (elapsed / step + 1) * step
            val candidate = (anchor.clone() as Calendar).apply { add(Calendar.MINUTE, slot.toInt()) }
            if (candidate.timeInMillis < close.timeInMillis) return candidate
        }
        return atMinute((todayStart.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }, start)
    }

    private fun fireIntent(ctx: Context, create: Boolean = true): PendingIntent? = PendingIntent.getBroadcast(
        ctx, REQUEST,
        Intent(ctx, SalatReceiver::class.java).setAction(ACTION_FIRE).putExtra(EXTRA_FROM_ALARM, true),
        (if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE) or PendingIntent.FLAG_IMMUTABLE
    )

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = fireIntent(ctx) ?: return
        am.cancel(pi)
        if (!enabled(ctx)) return
        val at = nextAt(ctx, Calendar.getInstance()).timeInMillis
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
        sp(ctx).edit().putLong("salat_next", at).apply()
    }

    fun stop(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        fireIntent(ctx, create = false)?.let { am.cancel(it) }
        sp(ctx).edit().remove("salat_next").apply()
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(NOTIF)
    }

    /** One reminder, then the next one is armed. Called from the alarm, never in a loop. */
    fun fire(ctx: Context) {
        if (!enabled(ctx)) return
        val now = Calendar.getInstance()
        if (insideWindow(ctx, now)) {
            ensureChannel(ctx)
            post(ctx)
            speak(ctx)
        }
        schedule(ctx)
    }

    fun nextFireAt(ctx: Context): Long = sp(ctx).getLong("salat_next", 0L)

    /** 600 reads as ١٠:٠٠ ص, the same way every other time in the app reads. */
    fun clockText(minute: Int): String {
        val h24 = (minute / 60) % 24
        val h = if (h24 % 12 == 0) 12 else h24 % 12
        val m = minute % 60
        val mm = if (m < 10) "٠" + arabicNum(m) else arabicNum(m)
        return arabicNum(h) + ":" + mm + " " + if (h24 < 12) "ص" else "م"
    }

    /** The hour chips in the picker: ١٢ ص for midnight, ١ م for one in the afternoon. */
    fun hourText(hour24: Int): String {
        val h = if (hour24 % 12 == 0) 12 else hour24 % 12
        return arabicNum(h) + " " + if (hour24 < 12) "ص" else "م"
    }

    fun minuteOfDay(at: Long): Int {
        val c = Calendar.getInstance().apply { timeInMillis = at }
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
    }

    private const val NOTIF = 4107

    private fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 4108,
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun post(ctx: Context) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val n: Notification = androidx.core.app.NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(WORDS)
            .setContentText("تذكير من مسيرة")
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
            .setCategory(androidx.core.app.NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .build()
        try {
            nm.notify(NOTIF, n)
        } catch (e: SecurityException) {
            // Notifications are switched off for the app: the words still play.
        }
    }

    private var speaker: TextToSpeech? = null

    /** The words on the alarm stream, so a phone on silent still says them. */
    private fun speak(ctx: Context) {
        val app = ctx.applicationContext
        val ready = speaker
        if (ready != null) {
            val stream = Bundle().apply {
                putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_ALARM)
            }
            ready.speak(WORDS, TextToSpeech.QUEUE_FLUSH, stream, "salat")
            return
        }
        speaker = TextToSpeech(app) { status ->
            val tts = speaker ?: return@TextToSpeech
            if (status != TextToSpeech.SUCCESS) {
                speaker = null
                return@TextToSpeech
            }
            val arabic = tts.setLanguage(Locale("ar"))
            if (arabic == TextToSpeech.LANG_MISSING_DATA || arabic == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.shutdown()
                speaker = null
                return@TextToSpeech
            }
            tts.setSpeechRate(0.92f)
            val stream = Bundle().apply {
                putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_ALARM)
            }
            tts.speak(WORDS, TextToSpeech.QUEUE_FLUSH, stream, "salat")
        }
    }
}

/** The alarm's own receiver, plus the events that can move the next reminder. */
class SalatReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            SalatReminder.ACTION_FIRE -> SalatReminder.fire(ctx)
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> SalatReminder.schedule(ctx)
        }
    }
}
