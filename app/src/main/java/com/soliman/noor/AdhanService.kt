package com.soliman.noor

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat

/** All three recordings play on the alarm stream even with the app closed or the phone silent. */
class AdhanService : Service() {
    private var player: MediaPlayer? = null
    private var activeFollowUp: Pair<String, String>? = null
    private var activeAction: String? = null
    private var ownsAudio = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = this
        Adhan.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        starts++
        val action = intent?.action.orEmpty()
        if (action == Adhan.ACTION_STOP) {
            finish()
            return START_NOT_STICKY
        }
        val prayer = intent?.getStringExtra(Adhan.EXTRA_PRAYER).orEmpty()
        val day = intent?.getStringExtra(Adhan.EXTRA_DAY).orEmpty()
        val label = Tracker.PRAYERS.firstOrNull { it.first == prayer }?.second
        val follow = action == Adhan.ACTION_FOLLOWUP
        val adhan = action == Adhan.ACTION_ADHAN
        // Do not cut off an actual adhan for a spoken cue if their schedules overlap.
        if (!adhan && activeAction == Adhan.ACTION_ADHAN) return START_NOT_STICKY
        clearPlayback()
        if (label == null || action !in setOf(Adhan.ACTION_ADHAN, Adhan.ACTION_REMINDER, Adhan.ACTION_FOLLOWUP)) {
            finish()
            return START_NOT_STICKY
        }
        val id = when { adhan -> Adhan.NOTIF_ADHAN; follow -> Adhan.NOTIF_FOLLOWUP; else -> Adhan.NOTIF_REMINDER }
        startForeground(id, if (adhan) adhanNotification(label) else Adhan.cueNotification(this, action, label))
        if (follow && (day.isEmpty() || Tracker.get(this, day, prayer) > 0 || !Adhan.followUp(this))) {
            finish()
            return START_NOT_STICKY
        }
        val percent = Adhan.volume(this)
        if (percent == 0) {
            finish()
            Adhan.postCue(this, action, label)
            return START_NOT_STICKY
        }
        activeAction = action
        if (follow) activeFollowUp = day to prayer
        Adhan.stopPreview(this)
        AlarmAudio.begin(this, percent)
        ownsAudio = true
        val voice = if (adhan) Adhan.voices(this).getOrElse(Adhan.voiceFor(this, prayer)) { Adhan.bundled[0] } else null
        val raw = voice?.raw ?: Adhan.clip(prayer, follow) ?: 0
        // If a phone-picked file has moved, use the first bundled adhan at the same gain.
        if (!play(raw, voice?.uri, percent, startId) && !(adhan && voice?.uri != null &&
                play(Adhan.bundled[0].raw, null, percent, startId))) {
            finish()
            Adhan.postCue(this, action, label)
        }
        return START_NOT_STICKY
    }

    private fun play(raw: Int, uri: String?, percent: Int, startId: Int): Boolean {
        val mp = MediaPlayer()
        return try {
            mp.setAudioAttributes(AlarmAudio.attrs())
            mp.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK)
            if (uri != null) {
                mp.setDataSource(applicationContext, Uri.parse(uri))
            } else {
                resources.openRawResourceFd(raw).use { afd ->
                    requireNotNull(afd)
                    mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                }
            }
            mp.setOnCompletionListener { if (player == it) finish(startId) }
            mp.setOnErrorListener { badPlayer, _, _ ->
                if (player == badPlayer) finish(startId)
                true
            }
            mp.prepare()
            mp.setVolume(percent / 100f, percent / 100f)
            mp.start()
            player = mp
            playStarts++
            Log.i("NoorPrayerAudio", "${activeAction?.substringAfterLast('.')} ${if (uri != null) "phone_file" else resources.getResourceEntryName(raw)} gain=$percent")
            true
        } catch (e: Exception) {
            mp.release()
            Log.w("NoorPrayerAudio", "Could not start prayer recording", e)
            false
        }
    }

    private fun clearPlayback() {
        player?.release()
        player = null
        activeFollowUp = null
        activeAction = null
        if (ownsAudio) AlarmAudio.end(this)
        ownsAudio = false
    }

    @Suppress("DEPRECATION")
    private fun finish(startId: Int? = null) {
        clearPlayback()
        stopForeground(true)
        if (startId == null) stopSelf() else stopSelf(startId)
    }

    override fun onDestroy() {
        if (running === this) running = null
        clearPlayback()
        super.onDestroy()
    }

    private fun adhanNotification(label: String): Notification {
        val stop = PendingIntent.getService(
            this, 4500,
            Intent(this, AdhanService::class.java).setAction(Adhan.ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, Adhan.CHANNEL_ADHAN)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("أذان $label")
            .setContentText("الله أكبر · حي على الصلاة")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(Adhan.openApp(this))
            .addAction(0, "إيقاف الأذان", stop)
            .build()
    }

    companion object {
        private var running: AdhanService? = null

        /** Test hooks: how many times the service and the recording were started. */
        @Volatile var starts = 0
        @Volatile var playStarts = 0

        fun isPlaying(): Boolean = running?.activeAction != null

        /** Tracker and the service both run on the main thread of the app process. */
        fun prayerLogged(day: String, prayer: String) {
            val service = running ?: return
            if (service.activeFollowUp == (day to prayer)) service.finish()
        }
    }
}
