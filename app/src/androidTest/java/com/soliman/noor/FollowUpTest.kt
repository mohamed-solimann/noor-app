package com.soliman.noor

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The reminder after an unlogged prayer has to speak once per ten minutes.
 *
 * He reported hearing it twice at the same moment. This drives the real receiver the way the alarm
 * manager does — the same cue delivered twice in a row — and writes down how many times the
 * recording actually started and how many notifications went out, so the claim is read off the
 * device rather than off the source.
 */
@RunWith(AndroidJUnit4::class)
class FollowUpTest {

    @Test
    fun oneCueSpeaksOnce() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val out = StringBuilder()

        // Start from a clean slate: no delivered marks, follow-ups on, and the prayer unlogged.
        val prefs = ctx.getSharedPreferences("noor_adhan", Context.MODE_PRIVATE)
        prefs.edit().also { e ->
            prefs.all.keys.filter { it.startsWith("followup_") }.forEach { e.remove(it) }
        }.commit()
        Adhan.setFollowUp(ctx, true)
        val day = "2099-12-29"
        Tracker.log(ctx, day, "dhuhr", 0)
        AdhanService.playStarts = 0
        AdhanService.starts = 0

        val cue = Adhan.followUpCues("dhuhr", day, System.currentTimeMillis())[0]
        val intent = Intent(ctx, AdhanReceiver::class.java).setAction(Adhan.ACTION_FOLLOWUP)
            .putExtra(Adhan.EXTRA_PRAYER, cue.prayer)
            .putExtra(Adhan.EXTRA_DAY, cue.day)
            .putExtra(Adhan.EXTRA_AT, cue.at)
            .putExtra(Adhan.EXTRA_STEP, cue.step)

        // The phone can deliver the same alarm twice; do exactly that, a moment apart.
        AdhanReceiver().onReceive(ctx, Intent(intent))
        Thread.sleep(1500)
        val afterFirst = AdhanService.playStarts
        AdhanReceiver().onReceive(ctx, Intent(intent))
        Thread.sleep(2500)
        val afterSecond = AdhanService.playStarts

        out.append("cue: ").append(cue.prayer).append(" step ").append(cue.step).append('\n')
        out.append("service starts: ").append(AdhanService.starts).append('\n')
        out.append("recording starts after first delivery: ").append(afterFirst).append('\n')
        out.append("recording starts after the duplicate: ").append(afterSecond).append('\n')
        out.append("claim again on the same cue: ").append(Adhan.claim(ctx, cue, cue.at)).append('\n')
        out.append("notifications: ").append(active(nm).joinToString("; ")).append('\n')

        // A second cue, ten minutes later, must still be allowed through.
        val second = Adhan.followUpCues("dhuhr", day, System.currentTimeMillis())[1]
        out.append("next cue allowed: ").append(Adhan.claim(ctx, second, second.at)).append('\n')

        val file = File(ctx.filesDir, "followup/check.txt")
        file.parentFile?.mkdirs()
        file.writeText(out.toString())

        assertEquals("one delivery must start the recording once", 1, afterFirst)
        assertEquals("a duplicate delivery must not start it again", 1, afterSecond)
        assertEquals("a duplicate delivery must not start the service twice", 1, AdhanService.starts)
        assertTrue("the next ten-minute cue must still fire", Adhan.claim(ctx, second, second.at))
    }

    private fun active(nm: NotificationManager): List<String> =
        nm.activeNotifications.map { n ->
            val title = n.notification.extras.getCharSequence("android.title")?.toString().orEmpty()
            "#${n.id} $title"
        }
}
