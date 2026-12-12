package com.soliman.noor

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Plays the adhan when a prayer comes in, and speaks the ten-minute warning before it, with the app
 * closed and the phone locked.
 *
 * It runs as a foreground service so Android keeps the process alive for the length of the
 * recording, and it plays on the alarm stream, which is the stream an adhan belongs on: the media
 * volume does not touch it, and silent or vibrate does not silence it. [AlarmAudio] raises the
 * alarm stream if it is turned down to nothing, takes audio focus, and steps around Do Not Disturb
 * when he has allowed that, then puts everything back the way it was.
 *
 * The warning speaks "اقتربت صلاة الظهر" through the phone's Arabic voice on the same alarm stream.
 * If the phone has no Arabic voice, it plays the phone's own alarm sound instead, so a missing
 * voice never turns into a silent warning; the words are on the notification either way.
 */
class AdhanService : Service() {

    private var player: MediaPlayer? = null
    private var tone: ToneGenerator? = null
    private var ringtone: Ringtone? = null
    private var tts: TextToSpeech? = null
    private val spoke = AtomicBoolean(false)
    private val handler = Handler(Looper.getMainLooper())
    private var stopping = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Adhan.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == Adhan.ACTION_STOP) {
            finish()
            return START_NOT_STICKY
        }
        val prayer = intent?.getStringExtra(Adhan.EXTRA_PRAYER).orEmpty().ifEmpty { "dhuhr" }
        val label = Tracker.PRAYERS.firstOrNull { it.first == prayer }?.second ?: "الصلاة"

        // Both sounds go out on the alarm stream, with the stream raised if it is at nothing.
        AlarmAudio.begin(this)

        if (action == Adhan.ACTION_REMINDER) {
            startForeground(Adhan.NOTIF_REMINDER, Adhan.reminderNotification(this, label, true))
            speak(label)
        } else {
            startForeground(Adhan.NOTIF_ADHAN, adhanNotification(label))
            if (!play(Adhan.voiceFor(this, prayer))) {
                // The chosen file could not be read: the phone's own alarm sound stands in.
                fallbackSound()
            }
        }
        return START_NOT_STICKY
    }

    // ---- the adhan itself ----

    private fun play(index: Int): Boolean {
        val voice = Adhan.voices(this).getOrElse(index) { Adhan.bundled[0] }
        return try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(AlarmAudio.attrs())
            if (voice.uri != null) {
                mp.setDataSource(applicationContext, Uri.parse(voice.uri))
            } else {
                val afd = resources.openRawResourceFd(voice.raw) ?: return false
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
            }
            mp.setOnCompletionListener { finish() }
            mp.setOnErrorListener { _, _, _ ->
                fallbackSound()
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

    // ---- the ten-minute warning, spoken ----

    private fun speak(label: String) {
        val words = Adhan.reminderText(label)
        tts = TextToSpeech(applicationContext) { status ->
            if (!stopping) {
                if (status != TextToSpeech.SUCCESS) {
                    fallbackSound()
                } else {
                    val engine = tts
                    if (engine == null) {
                        fallbackSound()
                    } else {
                        speakWith(engine, words)
                    }
                }
            }
        }
        // A voice that never comes up must not mean silence.
        handler.postDelayed({
            if (!spoke.get() && !stopping) fallbackSound()
        }, 5_000)
    }

    private fun speakWith(engine: TextToSpeech, words: String) {
        val lang = try {
            engine.setAudioAttributes(AlarmAudio.attrs())
            engine.setLanguage(Locale("ar"))
        } catch (e: Exception) {
            TextToSpeech.LANG_NOT_SUPPORTED
        }
        if (lang == TextToSpeech.LANG_MISSING_DATA || lang == TextToSpeech.LANG_NOT_SUPPORTED) {
            // No Arabic voice installed: a sound still has to come out.
            fallbackSound()
            return
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                spoke.set(true)
            }

            override fun onDone(utteranceId: String?) {
                handler.postDelayed({ finish() }, 800)
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                fallbackSound()
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                fallbackSound()
            }
        })
        if (engine.speak(words, TextToSpeech.QUEUE_FLUSH, null, "noor_reminder") != TextToSpeech.SUCCESS) {
            fallbackSound()
        }
    }

    /** The phone's own alarm sound, or a tone if even that is missing. */
    private fun fallbackSound() {
        if (stopping) return
        val played = try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            val r = RingtoneManager.getRingtone(applicationContext, uri)
            if (r == null) {
                false
            } else {
                r.audioAttributes = AlarmAudio.attrs()
                r.play()
                ringtone = r
                true
            }
        } catch (e: Exception) {
            false
        }
        if (!played) {
            try {
                val t = ToneGenerator(AudioManager.STREAM_ALARM, 100)
                t.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 4_000)
                tone = t
            } catch (e: Exception) {
                // Nothing left to play; the notification is still on the screen.
            }
        }
        handler.postDelayed({ finish() }, 8_000)
    }

    private fun finish() {
        if (stopping) return
        stopping = true
        try {
            player?.stop()
            player?.release()
        } catch (e: Exception) {
            // Already stopped.
        }
        player = null
        try {
            ringtone?.stop()
        } catch (e: Exception) {
            // Already stopped.
        }
        ringtone = null
        try {
            tone?.release()
        } catch (e: Exception) {
            // Already released.
        }
        tone = null
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            // Already shut down.
        }
        tts = null
        AlarmAudio.end(this)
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
        AlarmAudio.end(this)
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
}
