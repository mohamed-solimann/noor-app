package com.soliman.noor

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.PowerManager
import android.util.Log
import java.util.Calendar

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
    const val ACTION_FIRE = "com.soliman.masira.salat.FIRE"
    const val CHANNEL = "salat_reminder"
    const val EXTRA_FROM_ALARM = "from_alarm"

    private const val REQUEST = 71
    private const val PREFS = "noor_settings"

    /** What he hears and reads. Written with the shadda, the way it is said. */
    const val WORDS = "صلِّ على محمد"

    private fun sp(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun enabled(ctx: Context): Boolean = sp(ctx).getBoolean("salat_on", false)
    fun interval(ctx: Context): Int = sp(ctx).getInt("salat_interval", 30).let { if (it in setOf(15, 30, 60)) it else 30 }
    /** How loud the words are, on its own scale: the adhan's volume does not touch it and this
     *  does not touch the adhan. 0 keeps the reminder silent and leaves the notification. */
    fun volume(ctx: Context): Int {
        val prefs = sp(ctx)
        // Until he moves the slider the reminder keeps following the adhan's level, exactly as it
        // did before this setting existed, so nobody's reminder changes loudness on its own.
        if (!prefs.contains("salat_volume")) return Adhan.volume(ctx).let { if (it <= 0) 100 else it }
        return prefs.getInt("salat_volume", 90).coerceIn(0, 100)
    }

    /** Reading the Quran keeps the reminder quiet. The stamp is what stops a killed app from
     *  leaving it muted for good: a mark older than a reading session is treated as gone. */
    fun setQuiet(ctx: Context, value: Boolean) {
        val edit = sp(ctx).edit()
        if (value) edit.putLong("salat_quiet", System.currentTimeMillis()).apply()
        else edit.remove("salat_quiet").apply()
    }

    fun isQuiet(ctx: Context): Boolean {
        val at = sp(ctx).getLong("salat_quiet", 0L)
        if (at <= 0L) return false
        if (System.currentTimeMillis() - at > 6L * 60L * 60L * 1000L) {
            sp(ctx).edit().remove("salat_quiet").apply()
            return false
        }
        return true
    }

    fun setVolume(ctx: Context, value: Int) {
        sp(ctx).edit().putInt("salat_volume", value.coerceIn(0, 100)).apply()
    }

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
        // While he is reading the Quran nothing sounds and nothing is posted, so nothing pulls him
        // out of the page. The next one is still armed, so the reminder is back to normal the
        // moment he leaves the mushaf.
        if (insideWindow(ctx, now) && !isQuiet(ctx)) {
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

    /** The reminder's one notification id, also read by the device test that checks its timeout. */
    const val NOTIF_ID = 4107
    private const val NOTIF = NOTIF_ID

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
            // It clears itself from the shade twenty seconds after it appears, so a reminder that
            // has already been heard does not sit there until he swipes it away.
            .setTimeoutAfter(20_000L)
            .setContentIntent(openApp(ctx))
            .build()
        try {
            nm.notify(NOTIF, n)
        } catch (e: SecurityException) {
            // Notifications are switched off for the app: the words still play.
        }
    }

    /** The words, played through the adhan's own audio path. See [SalatAudio] for why that matters:
     *  a phone on silent, or with the media volume at zero, still says them. */
    private fun speak(ctx: Context) {
        SalatAudio.start(ctx, SalatAudio.gain(ctx))
    }
}

/**
 * The «صلِّ على محمد» clip, played the way the adhan is played: the alarm stream, the alarm stream's
 * own level, audio focus taken with the alarm attributes, Do Not Disturb stepped around when he has
 * allowed it, and a partial wake lock for the two seconds the clip lasts.
 *
 * The bug this replaces: `MediaPlayer.create()` prepares the player with the default media
 * attributes, and setting the attributes afterwards does not re-route a player that has already
 * been prepared. The words therefore came out on the media stream, so they followed the media
 * volume and went quiet with the phone on silent. Setting the attributes before the data source,
 * as the adhan service does, is what puts them on the alarm stream.
 */
object SalatAudio {
    private var player: MediaPlayer? = null

    /** The gain the reminder speaks at: its own level, set in its own card, so turning the adhan
     *  down or up never changes how loud the words are. */
    fun gain(ctx: Context): Int = SalatReminder.volume(ctx)

    fun attrs(): AudioAttributes = AlarmAudio.attrs()

    private var lastUsage = 0

    fun isPlaying(): Boolean {
        val p = player ?: return false
        return p.isPlaying
    }

    /** What the last player was routed through: AudioAttributes.USAGE_ALARM when it is right. */
    fun usage(): Int = lastUsage

    fun stop(ctx: Context) {
        val p = player ?: return
        player = null
        try {
            if (p.isPlaying) p.stop()
        } catch (e: Exception) {
            // Already finished.
        }
        try {
            p.release()
        } catch (e: Exception) {
            // Already released.
        }
        AlarmAudio.end(ctx.applicationContext)
    }

    fun start(ctx: Context, percent: Int): MediaPlayer? {
        val app = ctx.applicationContext
        stop(app)
        val gain = percent.coerceIn(0, 100)
        AlarmAudio.begin(app, gain)
        val mp = MediaPlayer()
        return try {
            mp.setAudioAttributes(attrs())
            lastUsage = attrs().usage
            mp.setWakeMode(app, PowerManager.PARTIAL_WAKE_LOCK)
            val afd = app.resources.openRawResourceFd(R.raw.salat_mohamed)
            try {
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            } finally {
                afd.close()
            }
            mp.setOnCompletionListener { p ->
                if (player === p) player = null
                try {
                    p.release()
                } catch (e: Exception) {
                    // Already gone.
                }
                AlarmAudio.end(app)
            }
            mp.setOnErrorListener { p, _, _ ->
                if (player === p) player = null
                try {
                    p.release()
                } catch (e: Exception) {
                    // Already gone.
                }
                AlarmAudio.end(app)
                true
            }
            mp.prepare()
            mp.setVolume(gain / 100f, gain / 100f)
            mp.start()
            player = mp
            Log.i("NoorPrayerAudio", "salat usage=alarm gain=$gain")
            mp
        } catch (e: Exception) {
            try {
                mp.release()
            } catch (ignored: Exception) {
                // Nothing to release.
            }
            AlarmAudio.end(app)
            Log.w("NoorPrayerAudio", "Could not play the salat clip", e)
            null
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
