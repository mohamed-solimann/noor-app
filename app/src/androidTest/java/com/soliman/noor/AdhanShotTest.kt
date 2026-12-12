package com.soliman.noor

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.File

/**
 * Starts the two sounds the way the alarms do, on a real device, and writes down what happened:
 * whether the notification went out with the words he asked for, and whether the alarm stream was
 * raised for the adhan and put back afterwards.
 *
 * CI pulls files/adhan/check.txt next to the screenshots, so the claim "it sounds even when the
 * alarm stream is at zero" is read off a device instead of off the source.
 */
@RunWith(AndroidJUnit4::class)
class AdhanShotTest {

    @Test
    fun soundsAndPutsTheVolumeBack() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val out = StringBuilder()

        out.append("voices: ").append(Adhan.voices(ctx).joinToString { it.name }).append('\n')
        out.append("dnd allowed: ").append(AlarmAudio.dndAllowed(ctx)).append('\n')
        out.append("exact alarms: ").append(Adhan.canScheduleExact(ctx)).append('\n')
        out.append("alarm max: ").append(am.getStreamMaxVolume(AudioManager.STREAM_ALARM)).append('\n')

        val gain = 35
        Adhan.setVolume(ctx, gain)
        assertEquals(gain, Adhan.volume(ctx))
        Adhan.setFollowUp(ctx, true)
        val testDay = "2099-12-29"
        val due = System.currentTimeMillis()
        for ((prayer, _) in Tracker.PRAYERS) {
            val cues = Adhan.followUpCues(prayer, testDay, due)
            assertEquals(listOf(600000L, 1200000L, 1800000L), cues.map { it.at - due })
            for ((follow, prefix) in listOf(false to "warn", true to "remind")) {
                val raw = requireNotNull(Adhan.clip(prayer, follow))
                assertEquals("${prefix}_$prayer", ctx.resources.getResourceEntryName(raw))
                val player = requireNotNull(MediaPlayer.create(ctx, raw))
                try { assertTrue(player.duration in 1000..8000) } finally { player.release() }
            }
            out.append("$prayer: two correct clips decoded, +10/+20/+30 planned\n")
        }
        val cues = Adhan.followUpCues("dhuhr", testDay, due)
        assertFalse(Adhan.claim(ctx, cues[0], cues[0].at - 1))
        assertFalse(Adhan.claim(ctx, cues[0], cues[0].at + 600_000))
        assertTrue(Adhan.claim(ctx, cues[0], cues[0].at))
        assertFalse(Adhan.claim(ctx, cues[0], cues[0].at))
        Tracker.log(ctx, testDay, "dhuhr", Tracker.PRAYED)
        assertFalse(Adhan.claim(ctx, cues[1], cues[1].at))
        assertFalse(Adhan.claim(ctx, cues[2], cues[2].at))
        Tracker.log(ctx, testDay, "dhuhr", 0)
        out.append("early, stale, duplicate and logged reminders skipped\n")

        // ---- every bundled recording has to decode and play out of the APK ----
        Adhan.bundled.forEachIndexed { i, v ->
            val line = try {
                val mp = MediaPlayer()
                mp.setAudioAttributes(AlarmAudio.attrs())
                val afd = ctx.resources.openRawResourceFd(v.raw)
                if (afd == null) {
                    "no raw fd (compressed?)"
                } else {
                    mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    afd.close()
                    mp.prepare()
                    val dur = mp.duration
                    mp.start()
                    Thread.sleep(400)
                    val pos = mp.currentPosition
                    mp.stop()
                    mp.release()
                    "duration=${dur}ms, playing at ${pos}ms"
                }
            } catch (e: Exception) {
                "failed: ${e.message}"
            }
            out.append("voice ${i + 1} ${v.name}: $line").append('\n')
        }

        // ---- the ten-minute warning ----
        start(ctx, Adhan.ACTION_REMINDER, "dhuhr")
        val warning = waitFor(nm, "اقتربت", 10_000)
        assertTrue(warning.contains("الظهر"))
        out.append("reminder notification: ").append(warning).append('\n')
        waitUntilGone(nm, "اقتربت", 20_000)

        // ---- the adhan, with the alarm stream at zero ----
        am.setStreamVolume(AudioManager.STREAM_ALARM, 0, 0)
        val baseline = am.getStreamVolume(AudioManager.STREAM_ALARM)
        out.append("alarm baseline: ").append(baseline).append('\n')
        start(ctx, Adhan.ACTION_ADHAN, "maghrib")
        Thread.sleep(2_500)
        out.append("adhan notification: ").append(active(nm).joinToString("; ")).append('\n')
        assertEquals(am.getStreamMaxVolume(AudioManager.STREAM_ALARM), am.getStreamVolume(AudioManager.STREAM_ALARM))
        out.append("alarm during the adhan: ").append(am.getStreamVolume(AudioManager.STREAM_ALARM)).append('\n')
        ctx.startService(Intent(ctx, AdhanService::class.java).setAction(Adhan.ACTION_STOP))
        Thread.sleep(2_000)
        assertEquals(baseline, am.getStreamVolume(AudioManager.STREAM_ALARM))
        out.append("alarm after the adhan: ").append(am.getStreamVolume(AudioManager.STREAM_ALARM)).append('\n')
        out.append("notifications after stop: ").append(active(nm).joinToString("; ")).append('\n')

        val file = File(ctx.filesDir, "adhan/check.txt")
        file.parentFile?.mkdirs()
        file.writeText(out.toString())
        InstrumentationRegistry.getInstrumentation().sendStatus(0, android.os.Bundle().apply {
            putString("adhan", out.toString())
        })
    }

    private fun start(ctx: Context, action: String, prayer: String) {
        val i = Intent(ctx, AdhanService::class.java).setAction(action).putExtra(Adhan.EXTRA_PRAYER, prayer)
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
    }

    private fun active(nm: NotificationManager): List<String> =
        if (Build.VERSION.SDK_INT >= 23) {
            nm.activeNotifications.map { n ->
                val title = n.notification.extras.getCharSequence("android.title")?.toString().orEmpty()
                "#${n.id} $title"
            }
        } else {
            emptyList()
        }

    private fun waitFor(nm: NotificationManager, title: String, ms: Long): String {
        val until = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < until) {
            val hit = active(nm).firstOrNull { it.contains(title) }
            if (hit != null) return hit
            Thread.sleep(250)
        }
        return "not seen in ${ms}ms"
    }

    private fun waitUntilGone(nm: NotificationManager, title: String, ms: Long) {
        val until = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < until) {
            if (active(nm).none { it.contains(title) }) return
            Thread.sleep(250)
        }
    }
}
