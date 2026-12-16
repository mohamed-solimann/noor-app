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
    const val ACTION_ADHAN = "com.soliman.masira.action.ADHAN"
    const val ACTION_REMINDER = "com.soliman.masira.action.REMINDER"
    const val ACTION_FOLLOWUP = "com.soliman.masira.action.FOLLOWUP"
    const val ACTION_ROLLOVER = "com.soliman.masira.action.RESCHEDULE_PRAYERS"
    const val ACTION_STOP = "com.soliman.masira.action.STOP_ADHAN"
    const val EXTRA_PRAYER = "prayer"
    const val EXTRA_DAY = "day"
    internal const val EXTRA_AT = "at"
    internal const val EXTRA_STEP = "step"
    private const val MINUTE = 60_000L
    internal const val MAX_LATENESS = 2 * MINUTE

    const val CHANNEL_ADHAN = "noor_adhan"
    const val CHANNEL_REMINDER_VOICE = "noor_reminder_voice"
    const val CHANNEL_FOLLOWUP = "noor_prayer_followup"

    const val NOTIF_ADHAN = 4101
    const val NOTIF_REMINDER = 4102
    const val NOTIF_FOLLOWUP = 4103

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

    fun volume(ctx: Context): Int = sp(ctx).getInt("volume_percent", 90).coerceIn(0, 100)

    fun setVolume(ctx: Context, value: Int) {
        sp(ctx).edit().putInt("volume_percent", value.coerceIn(0, 100)).apply()
    }

    private val warningClips = mapOf(
        "fajr" to R.raw.warn_fajr, "dhuhr" to R.raw.warn_dhuhr, "asr" to R.raw.warn_asr,
        "maghrib" to R.raw.warn_maghrib, "isha" to R.raw.warn_isha
    )
    private val followUpClips = mapOf(
        "fajr" to R.raw.remind_fajr, "dhuhr" to R.raw.remind_dhuhr, "asr" to R.raw.remind_asr,
        "maghrib" to R.raw.remind_maghrib, "isha" to R.raw.remind_isha
    )

    fun clip(prayer: String, followUp: Boolean): Int? =
        (if (followUp) followUpClips else warningClips)[prayer]

    fun followUp(ctx: Context): Boolean = sp(ctx).getBoolean("follow_up", true)

    fun setFollowUp(ctx: Context, value: Boolean) {
        sp(ctx).edit().putBoolean("follow_up", value).apply()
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
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_FOLLOWUP, "تذكير بالصلاة غير المسجلة", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
            }
        )
    }

    internal data class Cue(
        val action: String, val prayer: String, val day: String, val at: Long, val step: Int = 0
    )

    /** Use the prayer's date (not the delivery date) even if its reminder crosses midnight. */
    internal fun followUpCues(prayer: String, day: String, adhanAt: Long): List<Cue> =
        (1..3).map { step -> Cue(ACTION_FOLLOWUP, prayer, day, adhanAt + step * 10 * MINUTE, step) }

    private fun deliveredKey(cue: Cue) = "followup_${cue.action}_${cue.day}_${cue.prayer}_${cue.step}"

    private fun enabled(ctx: Context, cue: Cue): Boolean = when (cue.action) {
        ACTION_ADHAN -> on(ctx, cue.prayer)
        ACTION_REMINDER -> reminder(ctx)
        ACTION_FOLLOWUP -> followUp(ctx) && Tracker.get(ctx, cue.day, cue.prayer) == 0
        else -> false
    }

    @Synchronized
    internal fun claim(ctx: Context, cue: Cue, now: Long): Boolean {
        if (cue.prayer !in warningClips || cue.day.isEmpty() || !enabled(ctx, cue)) return false
        if (cue.at <= 0 || now < cue.at) return false
        if (cue.action != ACTION_FOLLOWUP) return true
        if (cue.step !in 1..3 || now - cue.at >= MAX_LATENESS) return false
        // A synchronous claim precedes playback so an already-fired reminder does not repeat if
        // the clock rolls back or the phone reboots. No old alerts are replayed in a batch.
        val prefs = sp(ctx)
        val key = deliveredKey(cue)
        return !prefs.contains(key) && prefs.edit().putLong(key, now).commit()
    }

    internal fun cue(intent: Intent): Cue? {
        return Cue(
            intent.action ?: return null,
            intent.getStringExtra(EXTRA_PRAYER) ?: return null,
            intent.getStringExtra(EXTRA_DAY) ?: return null,
            intent.getLongExtra(EXTRA_AT, 0),
            intent.getIntExtra(EXTRA_STEP, 0)
        )
    }

    /** Alarms replace the same fixed slots; only pending dates and future times are installed. */
    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val loc = PrayerConfig.resolve(ctx, deviceLocation(ctx))
        val method = PrayerConfig.method(ctx)
        val now = System.currentTimeMillis()
        val prefs = sp(ctx)
        val stale = prefs.all.filter { (key, value) ->
            key.startsWith("followup_${ACTION_FOLLOWUP}_") && value is Long && value < now - 7 * 24 * 60 * MINUTE
        }
        if (stale.isNotEmpty()) prefs.edit().also { e -> stale.keys.forEach { e.remove(it) } }.apply()
        val nextDay = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, 1) }
        val refresh = PendingIntent.getBroadcast(
            ctx, 300, Intent(ctx, AdhanReceiver::class.java).setAction(ACTION_ROLLOVER),
            PendingIntent.FLAG_IMMUTABLE
        )
        // This bookkeeping wake can be deferred in idle; tomorrow's cues are already booked.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis(nextDay, 2), refresh)
        val actions = listOf(ACTION_ADHAN, ACTION_REMINDER, ACTION_FOLLOWUP)
        for (dayOffset in -1..1) {
            val day = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, dayOffset) }
            val dayKey = Tracker.dayKey(day)
            val times = PrayerCalc.times(day, loc.first, loc.second, method.fajr, method.isha, method.ishaMinutes)
            Tracker.PRAYERS.forEachIndexed { idx, (prayer, label) ->
                val p = times.firstOrNull { it.name == label }
                val at = p?.let { atMillis(day, it.minutes()) } ?: 0L
                for (action in actions) {
                    if (dayOffset == -1 && action != ACTION_FOLLOWUP) continue
                    val cues = when (action) {
                        ACTION_ADHAN -> listOf(Cue(action, prayer, dayKey, at))
                        ACTION_REMINDER -> listOf(Cue(action, prayer, dayKey, at - REMINDER_MINUTES * MINUTE))
                        else -> followUpCues(prayer, dayKey, at)
                    }
                    for (cue in cues) {
                        val request = when (action) {
                            ACTION_ADHAN -> dayOffset * 10 + idx
                            ACTION_REMINDER -> 100 + dayOffset * 10 + idx
                            else -> 200 + (dayOffset + 1) * 30 + idx * 3 + cue.step - 1
                        }
                        if (at > 0 && cue.at > now && enabled(ctx, cue) && !prefs.contains(deliveredKey(cue))) {
                            exact(ctx, am, cue.at, alarmIntent(ctx, request, cue))
                        } else {
                            alarmIntent(ctx, request, cue, create = false)?.let { am.cancel(it) }
                        }
                    }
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

    private fun exact(ctx: Context, am: AlarmManager, at: Long, pi: PendingIntent?) {
        if (pi == null) return
        try {
            if (canScheduleExact(ctx)) {
                // User-facing, audible clock alerts. AlarmClock wakes out of idle without the
                // per-app idle quota that can delay closely spaced setExactAndAllowWhileIdle calls.
                am.setAlarmClock(AlarmManager.AlarmClockInfo(at, openApp(ctx)), pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun alarmIntent(ctx: Context, request: Int, cue: Cue, create: Boolean = true): PendingIntent? {
        val i = Intent(ctx, AdhanReceiver::class.java).setAction(cue.action)
        if (create) i.putExtra(EXTRA_PRAYER, cue.prayer).putExtra(EXTRA_DAY, cue.day)
            .putExtra(EXTRA_AT, cue.at).putExtra(EXTRA_STEP, cue.step)
        return PendingIntent.getBroadcast(
            ctx, request, i,
            (if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE) or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun cueNotification(ctx: Context, action: String, label: String): Notification {
        val follow = action == ACTION_FOLLOWUP
        val adhan = action == ACTION_ADHAN
        val channel = when {
            follow -> CHANNEL_FOLLOWUP
            adhan -> CHANNEL_ADHAN
            else -> CHANNEL_REMINDER_VOICE
        }
        return NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(when { follow -> "صلاة $label"; adhan -> "أذان $label"; else -> "اقتربت صلاة $label" })
            .setContentText(when {
                follow -> "لو صلّيت، سجّل الصلاة عشان التذكير يقف."
                adhan -> "حان وقت الصلاة"
                else -> "فاضل ${arabicNum(REMINDER_MINUTES)} دقايق على أذان $label"
            })
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .build()
    }

    fun postCue(ctx: Context, action: String, label: String) {
        ensureChannels(ctx)
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val id = when (action) {
            ACTION_FOLLOWUP -> NOTIF_FOLLOWUP
            ACTION_ADHAN -> NOTIF_ADHAN
            else -> NOTIF_REMINDER
        }
        nm.notify(id, cueNotification(ctx, action, label))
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
        stopPreview(ctx)
        val v = voices(ctx).getOrElse(index) { bundled[0] }
        val player = try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AlarmAudio.attrs()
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
        if (AdhanService.isPlaying()) { player.release(); return }
        preview = player
        val percent = volume(ctx)
        AlarmAudio.begin(ctx, percent)
        player.setVolume(percent / 100f, percent / 100f)
        player.setOnCompletionListener { stopPreview(ctx) }
        try { player.start() } catch (_: Exception) { stopPreview(ctx) }
    }

    fun stopPreview(ctx: Context) {
        if (preview == null) return
        try {
            preview?.stop()
            preview?.release()
        } catch (e: Exception) {
            // Already stopped: nothing to do.
        }
        preview = null
        AlarmAudio.end(ctx)
    }
}

/**
 * Everything that makes the adhan and the warning actually heard: the alarm stream at an audible
 * level, audio focus, and Do Not Disturb stepped around when he has allowed it.
 *
 * The adhan plays on the alarm stream, which the media volume does not touch and the silent and
 * vibrate modes do not silence. Non-muted Noor audio uses the stream as a temporary reference
 * so per-player gain is independent of the phone’s volume slider. The prior level is restored.
 */
object AlarmAudio {
    private var savedVolume = -1
    private var temporaryVolume = -1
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

    fun begin(ctx: Context, percent: Int) {
        if (percent == 0) return
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (am != null) {
            try {
                val cur = am.getStreamVolume(AudioManager.STREAM_ALARM)
                val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                // Alarm volume is a temporary reference; per-player gain provides the saved level.
                if (max > cur) {
                    am.setStreamVolume(AudioManager.STREAM_ALARM, max, 0)
                    savedVolume = cur
                    temporaryVolume = max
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
                    if (am.getStreamVolume(AudioManager.STREAM_ALARM) == temporaryVolume) {
                        am.setStreamVolume(AudioManager.STREAM_ALARM, savedVolume, 0)
                    }
                } catch (e: Exception) {
                    // Left as it is.
                }
                savedVolume = -1
                temporaryVolume = -1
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
