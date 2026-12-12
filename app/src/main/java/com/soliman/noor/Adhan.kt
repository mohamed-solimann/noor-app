package com.soliman.noor

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

/**
 * A muezzin he can pick: a recording bundled with the app, or a sound he added from his own phone.
 * Bundled voices carry the licence they came with; a sound from the phone is his own file, read
 * through the permission Android keeps for us after he picks it.
 */
data class Muezzin(
    val name: String,
    val credit: String,
    val raw: Int = 0,
    val uri: String? = null
) {
    val fromPhone: Boolean get() = uri != null
}

/**
 * The adhan at each prayer time, and the ten-minute warning before it.
 *
 * The six bundled recordings are his own files, sent to us on 12 December 2026; their sizes and
 * hashes are written down in ADHAN-LICENSES.md in the repo, which is also where a third-party
 * recording would have to show its licence before it could go in. A sound he adds from his phone is
 * his own file too and never leaves the phone.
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

    /** The six recordings that come with the app, his own files. Order is part of the saved choice. */
    val bundled = listOf(
        Muezzin("أذان ١ · كامل", "تسجيله الخاص", R.raw.adhan_1),
        Muezzin("أذان ٢ · كامل", "تسجيله الخاص", R.raw.adhan_2),
        Muezzin("أذان ٣ · كامل", "تسجيله الخاص", R.raw.adhan_3),
        Muezzin("أذان ٤ · كامل", "تسجيله الخاص", R.raw.adhan_4),
        Muezzin("أذان ٥ · كامل", "تسجيله الخاص", R.raw.adhan_5),
        Muezzin("أذان ٦ · كامل", "تسجيله الخاص", R.raw.adhan_6)
    )

    private fun sp(ctx: Context) = ctx.getSharedPreferences("noor_adhan", Context.MODE_PRIVATE)

    fun on(ctx: Context, prayer: String): Boolean = sp(ctx).getBoolean("on_$prayer", true)

    fun setOn(ctx: Context, prayer: String, v: Boolean) {
        sp(ctx).edit().putBoolean("on_$prayer", v).apply()
        schedule(ctx)
    }

    // ---- the sounds he can pick, bundled first and then the ones he added ----

    fun custom(ctx: Context): List<Muezzin> {
        val stored = sp(ctx).getString("custom_voices", null) ?: return emptyList()
        return try {
            val arr = JSONArray(stored)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val u = o.optString("uri")
                if (u.isEmpty()) return@mapNotNull null
                Muezzin(o.optString("name").ifEmpty { "صوت من الموبايل" }, "من الموبايل", 0, u)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Everything the picker shows: the bundled recordings, then the sounds from his phone. */
    fun voices(ctx: Context): List<Muezzin> = bundled + custom(ctx)

    fun addCustom(ctx: Context, uri: Uri, name: String): Int {
        val list = custom(ctx).toMutableList()
        list.add(Muezzin(name, "من الموبايل", 0, uri.toString()))
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("uri", it.uri).put("name", it.name)) }
        sp(ctx).edit().putString("custom_voices", arr.toString()).apply()
        return bundled.size + list.size - 1
    }

    fun removeCustom(ctx: Context, index: Int) {
        val list = custom(ctx).toMutableList()
        val at = index - bundled.size
        if (at !in list.indices) return
        val gone = list.removeAt(at)
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("uri", it.uri).put("name", it.name)) }
        sp(ctx).edit().putString("custom_voices", arr.toString()).apply()
        try {
            ctx.contentResolver.releasePersistableUriPermission(
                Uri.parse(gone.uri), Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (e: Exception) {
            // Nothing to release; the entry is gone either way.
        }
        shiftAfterRemove(ctx, index)
    }

    /** Keeps the chosen voices pointing at the same recordings after one is deleted. */
    private fun shiftAfterRemove(ctx: Context, removed: Int) {
        val n = voices(ctx).size
        val e = sp(ctx).edit()
        var v = sp(ctx).getInt("voice", 0)
        if (v > removed) v -= 1
        e.putInt("voice", v.coerceIn(0, n - 1))
        if (sp(ctx).contains("fajr_voice")) {
            var f = sp(ctx).getInt("fajr_voice", 0)
            if (f > removed) f -= 1
            e.putInt("fajr_voice", f.coerceIn(0, n - 1))
        }
        e.apply()
    }

    fun voice(ctx: Context): Int = sp(ctx).getInt("voice", 0).coerceIn(0, voices(ctx).size - 1)

    fun setVoice(ctx: Context, i: Int) {
        sp(ctx).edit().putInt("voice", i.coerceIn(0, voices(ctx).size - 1)).apply()
    }

    /** Fajr can have its own muezzin; until he picks one it follows the general choice. */
    fun fajrVoice(ctx: Context): Int =
        sp(ctx).getInt("fajr_voice", voice(ctx)).coerceIn(0, voices(ctx).size - 1)

    fun setFajrVoice(ctx: Context, i: Int) {
        sp(ctx).edit().putInt("fajr_voice", i.coerceIn(0, voices(ctx).size - 1)).apply()
    }

    fun voiceFor(ctx: Context, prayer: String): Int = if (prayer == "fajr") fajrVoice(ctx) else voice(ctx)

    fun reminder(ctx: Context): Boolean = sp(ctx).getBoolean("reminder", true)

    fun setReminder(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean("reminder", v).apply()
        schedule(ctx)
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

    /** The warning's notification: the words he asked for, on the screen. */
    fun reminderNotification(ctx: Context, label: String, spoken: Boolean): Notification {
        ensureChannels(ctx)
        val channel = if (spoken) CHANNEL_REMINDER_VOICE else CHANNEL_REMINDER_PLAIN
        return NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(reminderText(label))
            .setContentText("فاضل ${arabicNum(REMINDER_MINUTES)} دقايق على أذان $label")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .build()
    }

    /** The warning when the sound service cannot start: the words still go out, with a sound. */
    fun postReminder(ctx: Context, label: String, spoken: Boolean) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIF_REMINDER, reminderNotification(ctx, label, spoken))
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
        val v = voices(ctx).getOrElse(index) { bundled[0] }
        val player = try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            if (v.uri != null) {
                mp.setDataSource(ctx, Uri.parse(v.uri))
            } else {
                val afd = ctx.resources.openRawResourceFd(v.raw) ?: return
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
            }
            mp.prepare()
            mp
        } catch (e: Exception) {
            null
        } ?: return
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

/**
 * Everything that makes the adhan and the warning actually heard: the alarm stream at an audible
 * level, audio focus, and Do Not Disturb stepped around when he has allowed it.
 *
 * The adhan plays on the alarm stream, which the media volume does not touch and the silent and
 * vibrate modes do not silence. If the alarm stream itself is turned down to nothing it is raised
 * for the length of the adhan and put back exactly where it was afterwards.
 */
object AlarmAudio {
    private var savedVolume = -1
    private var savedFilter = -1
    private var focusRequest: AudioFocusRequest? = null
    private var focusLegacy = false

    fun attrs(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    /** True when he has let the app step around Do Not Disturb. */
    fun dndAllowed(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < 23) return false
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        return nm.isNotificationPolicyAccessGranted
    }

    fun requestDnd(ctx: Context) {
        if (Build.VERSION.SDK_INT < 23) return
        try {
            ctx.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            // No such screen on this build; the adhan still plays on the alarm stream.
        }
    }

    @Suppress("DEPRECATION")
    private fun legacyFocus(am: AudioManager) {
        am.requestAudioFocus(
            AudioManager.OnAudioFocusChangeListener { },
            AudioManager.STREAM_ALARM,
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
        )
    }

    @Suppress("DEPRECATION")
    private fun legacyAbandon(am: AudioManager) {
        am.abandonAudioFocus(AudioManager.OnAudioFocusChangeListener { })
    }

    fun begin(ctx: Context) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (am != null) {
            try {
                val cur = am.getStreamVolume(AudioManager.STREAM_ALARM)
                val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                val want = maxOf(cur, Math.round(max * 0.9f).coerceAtLeast(1))
                if (want > cur) {
                    savedVolume = cur
                    am.setStreamVolume(AudioManager.STREAM_ALARM, want, 0)
                }
            } catch (e: Exception) {
                // A build that refuses the change: the adhan still plays at the level it is on.
            }
            try {
                if (Build.VERSION.SDK_INT >= 26) {
                    val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                        .setAudioAttributes(attrs())
                        .setWillPauseWhenDucked(false)
                        .setOnAudioFocusChangeListener { }
                        .build()
                    am.requestAudioFocus(req)
                    focusRequest = req
                } else {
                    legacyFocus(am)
                    focusLegacy = true
                }
            } catch (e: Exception) {
                // No focus: the alarm stream is normally granted it anyway.
            }
        }
        stepAroundDnd(ctx)
    }

    /** On total silence or priority only, alarms are let through for the length of the adhan. */
    private fun stepAroundDnd(ctx: Context) {
        if (Build.VERSION.SDK_INT < 23) return
        if (!dndAllowed(ctx)) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        try {
            val f = nm.currentInterruptionFilter
            if (f == NotificationManager.INTERRUPTION_FILTER_NONE ||
                f == NotificationManager.INTERRUPTION_FILTER_PRIORITY
            ) {
                savedFilter = f
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
            }
        } catch (e: Exception) {
            // Not allowed after all; nothing to put back.
        }
    }

    fun end(ctx: Context) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (am != null) {
            if (savedVolume >= 0) {
                try {
                    am.setStreamVolume(AudioManager.STREAM_ALARM, savedVolume, 0)
                } catch (e: Exception) {
                    // Left as it is.
                }
                savedVolume = -1
            }
            try {
                if (Build.VERSION.SDK_INT >= 26) {
                    focusRequest?.let { am.abandonAudioFocusRequest(it) }
                } else if (focusLegacy) {
                    legacyAbandon(am)
                }
            } catch (e: Exception) {
                // Nothing held.
            }
            focusRequest = null
            focusLegacy = false
        }
        if (savedFilter >= 0) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            try {
                nm?.setInterruptionFilter(savedFilter)
            } catch (e: Exception) {
                // Left as it is.
            }
            savedFilter = -1
        }
    }
}
