package com.soliman.noor

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/**
 * Plays the adhan when a prayer comes in, with the app closed and the phone locked.
 *
 * It runs as a foreground service so Android keeps the process alive for the length of the
 * recording, and it plays on the alarm stream, which is the stream an adhan belongs on: loud enough
 * to hear from the next room and unaffected by the media volume he left down. On silent or vibrate
 * it stays quiet and leaves a notification instead, unless he has asked the adhan to sound anyway.
 */
class AdhanService : Service() {

    private var player: MediaPlayer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Adhan.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == Adhan.ACTION_STOP) {
            finish()
            return START_NOT_STICKY
        }
        val prayer = intent?.getStringExtra(Adhan.EXTRA_PRAYER).orEmpty().ifEmpty { "dhuhr" }
        val label = Tracker.PRAYERS.firstOrNull { it.first == prayer }?.second ?: "الصلاة"
        val quiet = !Adhan.loudInSilent(this) && Adhan.silentNow(this)

        startForeground(Adhan.NOTIF_ADHAN, notification(label, quiet))
        if (quiet || !play(Adhan.voiceFor(this, prayer))) {
            // Nothing to play: the notification alone is the adhan, and the service can go.
            stopForeground(false)
            NotificationManagerCompat.from(this).notify(Adhan.NOTIF_ADHAN, notification(label, true))
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun play(index: Int): Boolean {
        val res = Adhan.muezzins.getOrElse(index) { Adhan.muezzins[0] }.raw
        return try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            val afd = resources.openRawResourceFd(res) ?: return false
            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            mp.setOnCompletionListener { finish() }
            mp.setOnErrorListener { _, _, _ ->
                finish()
                true
            }
            mp.prepare()
            mp.start()
            player = mp
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun finish() {
        try {
            player?.stop()
            player?.release()
        } catch (e: Exception) {
            // Already stopped.
        }
        player = null
        stopForeground(true)
        stopSelf()
    }

    override fun onDestroy() {
        try {
            player?.release()
        } catch (e: Exception) {
            // Already released.
        }
        player = null
        super.onDestroy()
    }

    private fun notification(label: String, quiet: Boolean): Notification {
        val stop = android.app.PendingIntent.getService(
            this, 4500,
            Intent(this, AdhanService::class.java).setAction(Adhan.ACTION_STOP),
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, Adhan.CHANNEL_ADHAN)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("أذان $label")
            .setContentText(if (quiet) "الصوت على الصامت · $label" else "الله أكبر · حي على الصلاة")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(!quiet)
            .setContentIntent(Adhan.openApp(this))
            .addAction(0, "إيقاف الأذان", stop)
            .build()
    }
}
