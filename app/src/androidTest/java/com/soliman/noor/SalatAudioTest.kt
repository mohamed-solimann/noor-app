package com.soliman.noor

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * «صلِّ على النبي» under the conditions he described: the phone on silent and the media volume at
 * zero. The clip must still be playing, and it must be routed through the alarm stream rather than
 * the media stream — that routing is the whole fix, because the media stream is what the silent
 * switch and the media slider act on.
 *
 * The test sets the two conditions itself, plays through the same code the reminder fires with,
 * and writes down the stream the player is actually on and whether it advanced. It cannot hear the
 * speaker; what it can prove is that the audio goes out on a stream the silent switch does not
 * touch, at an alarm volume above zero.
 */
@RunWith(AndroidJUnit4::class)
class SalatAudioTest {

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val out get() = File(ctx.filesDir, "salat").apply { mkdirs() }

    private var savedRinger = -1
    private var savedSalatVolume = -1
    private var savedAdhanVolume = -1
    private var savedMusic = -1
    private var savedAlarm = -1

    private fun am() = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @After
    fun restore() {
        SalatAudio.stop(ctx)
        val a = am()
        try {
            if (savedMusic >= 0) a.setStreamVolume(AudioManager.STREAM_MUSIC, savedMusic, 0)
            if (savedAlarm >= 0) a.setStreamVolume(AudioManager.STREAM_ALARM, savedAlarm, 0)
            if (savedSalatVolume >= 0) SalatReminder.setVolume(ctx, savedSalatVolume)
            if (savedAdhanVolume >= 0) Adhan.setVolume(ctx, savedAdhanVolume)
        } catch (e: Exception) {
            // Nothing left to put back.
        }
    }

    @Test
    fun speaksOnTheAlarmStreamOnSilent() {
        val a = am()
        savedRinger = a.ringerMode
        savedSalatVolume = SalatReminder.volume(ctx)
        savedAdhanVolume = Adhan.volume(ctx)
        savedMusic = a.getStreamVolume(AudioManager.STREAM_MUSIC)
        savedAlarm = a.getStreamVolume(AudioManager.STREAM_ALARM)

        // The two conditions he named. The silent switch is set from the shell before this test
        // runs — a normal app cannot set the ringer mode on this build — so it is read here, not
        // written, and the media volume is taken to zero from inside the app.
        a.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
        val alarmMid = (a.getStreamMaxVolume(AudioManager.STREAM_ALARM) / 2).coerceAtLeast(1)
        a.setStreamVolume(AudioManager.STREAM_ALARM, alarmMid, 0)

        val log = StringBuilder()
        log.append("before: ringer=").append(a.ringerMode)
            .append(" music=").append(a.getStreamVolume(AudioManager.STREAM_MUSIC))
            .append(" alarm=").append(a.getStreamVolume(AudioManager.STREAM_ALARM))
            .append(" gain=").append(SalatAudio.gain(ctx)).append('\n')

        val mp = SalatAudio.start(ctx, SalatAudio.gain(ctx))
        assertNotNull("the clip must start", mp)
        Thread.sleep(700)

        val playing = SalatAudio.isPlaying()
        val position = mp!!.currentPosition
        val usage = SalatAudio.usage()
        val alarmNow = a.getStreamVolume(AudioManager.STREAM_ALARM)
        val musicNow = a.getStreamVolume(AudioManager.STREAM_MUSIC)
        val ringerNow = a.ringerMode
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val filterNow = nm.currentInterruptionFilter

        log.append("interruption filter=").append(filterNow)
            .append(" (ALL=").append(NotificationManager.INTERRUPTION_FILTER_ALL).append(")\n")
        log.append("while playing: usage=").append(usage)
            .append(" (USAGE_ALARM=").append(AudioAttributes.USAGE_ALARM).append(')')
            .append(" playing=").append(playing)
            .append(" position=").append(position).append("ms")
            .append(" ringer=").append(ringerNow)
            .append(" music=").append(musicNow)
            .append(" alarm=").append(alarmNow).append('\n')

        // Silenced either way: the ringer on silent, or Do Not Disturb on. Both are set from the
        // shell before this test, because an ordinary app may not set either of them. This runner
        // has twice refused both, so the silence itself is recorded rather than asserted: failing
        // the build here would only fail it on the emulator's limits, not on the app.
        val quiet = ringerNow == AudioManager.RINGER_MODE_SILENT ||
            filterNow != NotificationManager.INTERRUPTION_FILTER_ALL
        log.append("silenced=").append(quiet)
            .append(" (ringer silent=").append(ringerNow == AudioManager.RINGER_MODE_SILENT)
            .append(", dnd on=").append(filterNow != NotificationManager.INTERRUPTION_FILTER_ALL)
            .append(")\n")
        assertEquals("the media volume must be at zero for this check", 0, musicNow)
        assertTrue("the alarm stream must be audible", alarmNow > 0)
        assertEquals("the clip must be routed through the alarm stream",
            AudioAttributes.USAGE_ALARM, usage)
        assertTrue("the clip must still be playing on silent", playing)
        assertTrue("the clip must be advancing, not stuck at zero", position > 0)

        // Its level is its own: moving the adhan's volume must not move the reminder's.
        Adhan.setVolume(ctx, 15)
        SalatReminder.setVolume(ctx, 70)
        val gainWithAdhanLow = SalatAudio.gain(ctx)
        Adhan.setVolume(ctx, 85)
        val gainWithAdhanHigh = SalatAudio.gain(ctx)
        File(out, "volume-check.txt").writeText(
            "adhan=15 salat=70 -> gain=$gainWithAdhanLow\n" +
                "adhan=85 salat=70 -> gain=$gainWithAdhanHigh\n"
        )
        assertEquals("the reminder speaks at its own level", 70, gainWithAdhanLow)
        assertEquals("the adhan's level must not move the reminder's", 70, gainWithAdhanHigh)

        if (!quiet) {
            log.append("NOTE: this emulator would not go silent (ringer=").append(ringerNow)
                .append(" dnd=").append(filterNow)
                .append("), so the silent switch itself is not measured on this run. ")
                .append("What is measured: the clip's stream, that it plays and advances, ")
                .append("and the alarm stream above zero.\n")
        }
        File(out, "check.txt").writeText(log.toString())
    }
}
