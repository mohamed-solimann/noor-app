package com.soliman.noor

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * One unlogged prayer has to be told once every ten minutes, not twice at the same moment.
 *
 * He reported hearing the ten-minute reminder twice in a row. This drives the real receiver and the
 * real service the way the alarm manager does, then hands the service the same cue a second time,
 * and writes down how many times the recording started and how many notifications went up. The
 * next ten-minute cue is driven too, so the fix cannot pass by swallowing the reminder entirely.
 */
@RunWith(AndroidJUnit4::class)
class FollowUpTest {

    @Test
    fun oneCueIsToldOnce() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val out = StringBuilder()

        // A clean slate: no delivered marks, the spoken reminder on and audible, the prayer unlogged.
        val prefs = ctx.getSharedPreferences("noor_adhan", Context.MODE_PRIVATE)
        prefs.edit().also { e ->
            prefs.all.keys.filter { it.startsWith("followup_") }.forEach { e.remove(it) }
        }.commit()
        Adhan.setFollowUp(ctx, true)
        Adhan.setVolume(ctx, 35)
        val day = "2099-12-29"
        Tracker.log(ctx, day, "dhuhr", 0)
        out.append("alarm gain: ").append(Adhan.volume(ctx))
            .append(", alarm stream: ").append(am.getStreamVolume(AudioManager.STREAM_ALARM)).append('\n')
        AdhanService.starts = 0
        AdhanService.playStarts = 0
        AdhanService.posts = 0

        val now = System.currentTimeMillis()
        // Due now, so the claim accepts it: this is the cue the phone would be delivering at +10.
        val cue = Adhan.Cue(Adhan.ACTION_FOLLOWUP, "dhuhr", day, now, 1)
        val intent = Intent(ctx, AdhanReceiver::class.java).setAction(Adhan.ACTION_FOLLOWUP)
            .putExtra(Adhan.EXTRA_PRAYER, cue.prayer)
            .putExtra(Adhan.EXTRA_DAY, cue.day)
            .putExtra(Adhan.EXTRA_AT, cue.at)
            .putExtra(Adhan.EXTRA_STEP, cue.step)

        // ---- one delivery of the cue, the way the alarm manager does it ----
        AdhanReceiver().onReceive(ctx, Intent(intent))
        Thread.sleep(1500)
        val startsAfterOne = AdhanService.playStarts
        val postsAfterOne = AdhanService.posts
        out.append("one delivery: recording starts=").append(startsAfterOne)
            .append(" notifications put up=").append(postsAfterOne).append('\n')
        out.append("tray: ").append(active(nm).joinToString("; ")).append('\n')
        out.append("claim the same cue again: ").append(Adhan.claim(ctx, cue, now)).append('\n')

        // ---- the same cue a second time, straight to the service ----
        val svc = Intent(intent).setClass(ctx, AdhanService::class.java)
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(svc) else ctx.startService(svc)
        Thread.sleep(1500)
        out.append("after a repeat of the same cue: recording starts=").append(AdhanService.playStarts)
            .append(" notifications put up=").append(AdhanService.posts)
            .append(" service starts=").append(AdhanService.starts).append('\n')
        out.append("tray: ").append(active(nm).joinToString("; ")).append('\n')

        // ---- the next ten-minute cue must still be told ----
        val next = Adhan.Cue(Adhan.ACTION_FOLLOWUP, "dhuhr", day, now, 2)
        val nextIntent = Intent(intent).putExtra(Adhan.EXTRA_STEP, next.step)
        AdhanReceiver().onReceive(ctx, nextIntent)
        Thread.sleep(1500)
        out.append("next cue: recording starts=").append(AdhanService.playStarts)
            .append(" notifications put up=").append(AdhanService.posts)
            .append(" service starts=").append(AdhanService.starts).append('\n')

        val file = File(ctx.filesDir, "followup/check.txt")
        file.parentFile?.mkdirs()
        file.writeText(out.toString())

        assertEquals("one delivery must start the recording once", 1, startsAfterOne)
        assertEquals("one cue must put up exactly one notification", 1, postsAfterOne)
        assertEquals("a repeat of the same cue must not speak again", 1, AdhanService.playStarts - 1)
        assertEquals("a repeat of the same cue must not put up a second notification", 1, AdhanService.posts - 1)
        assertEquals("a repeat of the same cue must not start the service again", 2, AdhanService.starts)
        assertEquals("the next ten-minute cue must still be told", 2, AdhanService.playStarts)
        assertEquals("the next ten-minute cue gets its own notification", 2, AdhanService.posts)
    }

    private fun active(nm: NotificationManager): List<String> =
        nm.activeNotifications.map { n ->
            val title = n.notification.extras.getCharSequence("android.title")?.toString().orEmpty()
            "#${n.id} $title"
        }
}
