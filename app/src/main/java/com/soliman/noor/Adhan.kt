package com.soliman.noor

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import java.util.Calendar
import java.util.Locale

/** A muezzin he can pick: a recording bundled with the app, and the licence it came with. */
data class Muezzin(val name: String, val raw: Int, val credit: String)

/**
 * The adhan at each prayer time, and the ten-minute warning before it.
 *
 * Every recording here is free to bundle: each one is on Wikimedia Commons, published by its
 * uploader under the licence named next to it, and the sources and licences are written down in
 * ADHAN-LICENSES.md in the repo. Nothing here is a recording we cannot show a licence for.
 *
 * The times are booked as exact alarms for today and tomorrow and re-booked on every fire, on a
 * reboot, when the clock or the timezone changes, and whenever a setting moves, so the adhan keeps
 * coming without the app ever being open.
 */
object Adhan {
    const val ACTION_ADHAN = "com.soliman.noor.action.ADHAN"
    const val ACTION_REMINDER = "com.soliman.noor.action.REMINDER"
    const val ACTION_STOP = "com.soliman.noor.action.STOP_ADHAN"
    const val EXTRA_PRAYER = "prayer"

    const val CHANNEL_ADHAN = "noor_adhan"
    const val CHANNEL_REMINDER_VOICE = "noor_reminder_voice"
    const val CHANNEL_REMINDER_PLAIN = "noor_reminder_plain"

    const val NOTIF_ADHAN = 4101
    const val NOTIF_REMINDER = 4102

    /** Ten minutes before the adhan, as he asked. */
    const val REMINDER_MINUTES = 10

    val muezzins = listOf(
        Muezzin("أذان ١ · كامل", R.raw.adhan_aaqib, "CC0 · Wikimedia Commons"),
        Muezzin("أذان ٢ · كامل", R.raw.adhan_azan, "CC BY-SA 4.0 · Wikimedia Commons"),
        Muezzin("أذان ٣ · كامل", R.raw.adhan_beautiful, "CC0 · Wikimedia Commons"),
        Muezzin("أذان قصير", R.raw.adhan_short, "CC0 · Wikimedia Commons")
    )

    private fun sp(ctx: Context) = ctx.getSharedPreferences("noor_adhan", Context.MODE_PRIVATE)

    fun on(ctx: Context, prayer: String): Boolean = sp(ctx).getBoolean("on_$prayer", true)

    fun setOn(ctx: Context, prayer: String, v: Boolean) {
        sp(ctx).edit().putBoolean("on_$prayer", v).apply()
        schedule(ctx)
    }

    fun voice(ctx: Context): Int = sp(ctx).getInt("voice", 0).coerceIn(0, muezzins.size - 1)

    fun setVoice(ctx: Context, i: Int) { sp(ctx).edit().putInt("voice", i).apply() }

    /** Fajr can have its own muezzin; until he picks one it follows the general choice. */
    fun fajrVoice(ctx: Context): Int =
        sp(ctx).getInt("fajr_voice", voice(ctx)).coerceIn(0, muezzins.size - 1)

    fun setFajrVoice(ctx: Context, i: Int) { sp(ctx).edit().putInt("fajr_voice", i).apply() }

    fun voiceFor(ctx: Context, prayer: String): Int = if (prayer == "fajr") fajrVoice(ctx) else voice(ctx)

    fun reminder(ctx: Context): Boolean = sp(ctx).getBoolean("reminder", true)

    fun setReminder(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean("reminder", v).apply()
        schedule(ctx)
    }

    /** Off by default: a phone on silent or vibrate stays quiet unless he asks otherwise. */
    fun loudInSilent(ctx: Context): Boolean = sp(ctx).getBoolean("loud_silent", false)

    fun setLoudInSilent(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean("loud_silent", v).apply() }

    /** True while the phone is on silent or vibrate. */
    fun silentNow(ctx: Context): Boolean {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return am.ringerMode != AudioManager.RINGER_MODE_NORMAL
    }

    fun canScheduleExact(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return am.canScheduleExactAlarms()
    }

    /** Android 12 and up wants him to allow exact alarms himself; this opens that screen. */
    fun requestExact(ctx: Context) {
        if (Build.VERSION.SDK_INT < 31) return
        try {
            ctx.startActivity(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                    .setData(Uri.parse("package:" + ctx.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            // Nothing to open on this build; the alarms still come, a minute or two late.
        }
    }

    fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        // The adhan itself is played by the service, so its notification stays quiet: no double sound.
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ADHAN, "الأذان", NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
                setShowBadge(false)
                enableVibration(false)
            }
        )
        // The spoken warning: the sound comes from the voice, so the channel is silent.
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDER_VOICE, "تنبيه قبل الأذان", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
            }
        )
        // When there is no Arabic voice on the phone, the notification carries the default sound
        // instead, so a missing voice never means a silent reminder.
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDER_PLAIN, "تنبيه قبل الأذان (بصوت)", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    /** Books the adhan and the ten-minute warning for today and tomorrow, and clears the old ones. */
    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        for (i in 0 until 20) {
            am.cancel(alarmIntent(ctx, i, true, ""))
            am.cancel(alarmIntent(ctx, i, false, ""))
        }
        val loc = PrayerConfig.resolve(ctx, deviceLocation(ctx))
        val method = PrayerConfig.method(ctx)
        val now = System.currentTimeMillis()
        for (dayOffset in 0..1) {
            val day = Calendar.getInstance()
            day.add(Calendar.DAY_OF_MONTH, dayOffset)
            val times = PrayerCalc.times(day, loc.first, loc.second, method.fajr, method.isha, method.ishaMinutes)
            Tracker.PRAYERS.forEachIndexed { idx, entry ->
                val key = entry.first
                val label = entry.second
                val p = times.firstOrNull { it.name == label } ?: return@forEachIndexed
                val at = atMillis(day, p.minutes())
                val slot = dayOffset * 10 + idx
                if (on(ctx, key) && at > now) {
                    exact(ctx, am, at, alarmIntent(ctx, slot, true, key))
                }
                val warn = at - REMINDER_MINUTES * 60_000L
                if (reminder(ctx) && warn > now) {
                    exact(ctx, am, warn, alarmIntent(ctx, slot, false, key))
                }
            }
        }
    }

    private fun atMillis(day: Calendar, minutes: Int): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = day.timeInMillis
        c.set(Calendar.HOUR_OF_DAY, (minutes / 60) % 24)
        c.set(Calendar.MINUTE, minutes % 60)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    private fun exact(ctx: Context, am: AlarmManager, at: Long, pi: PendingIntent) {
        try {
            if (canScheduleExact(ctx)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun alarmIntent(ctx: Context, slot: Int, adhan: Boolean, prayer: String): PendingIntent {
        val action = if (adhan) ACTION_ADHAN else ACTION_REMINDER
        val request = if (adhan) slot else 100 + slot
        val i = Intent(ctx, AdhanReceiver::class.java).setAction(action)
        if (prayer.isNotEmpty()) i.putExtra(EXTRA_PRAYER, prayer)
        return PendingIntent.getBroadcast(
            ctx, request, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** The ten-minute warning: the words in the notification, and the same words spoken. */
    fun postReminder(ctx: Context, label: String, spoken: Boolean) {
        ensureChannels(ctx)
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = if (spoken) CHANNEL_REMINDER_VOICE else CHANNEL_REMINDER_PLAIN
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("اقتربت صلاة $label")
            .setContentText("فاضل ${arabicNum(REMINDER_MINUTES)} دقايق على أذان $label")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .build()
        nm.notify(NOTIF_REMINDER, n)
    }

    fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 4400,
        Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    // ---- the preview in the settings list ----

    private var preview: MediaPlayer? = null

    fun playPreview(ctx: Context, index: Int) {
        stopPreview()
        val res = muezzins.getOrElse(index) { muezzins[0] }.raw
        val player = MediaPlayer.create(ctx, res) ?: return
        preview = player
        player.setOnCompletionListener { stopPreview() }
        player.start()
    }

    fun stopPreview() {
        try {
            preview?.stop()
            preview?.release()
        } catch (e: Exception) {
            // Already stopped: nothing to do.
        }
        preview = null
    }

    /** The words the reminder says, kept in one place so the notification and the voice agree. */
    fun reminderText(label: String): String = String.format(Locale.US, "اقتربت صلاة %s", label)
}
