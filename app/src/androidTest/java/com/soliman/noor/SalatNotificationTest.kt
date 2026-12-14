package com.soliman.noor

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * He asked that the reminder's notification clear itself from the shade after about twenty
 * seconds instead of waiting to be swiped away. The app asks the platform for a timed
 * notification, so what is checked here is that the posted notification really carries that
 * timeout: it is the platform that takes it down, not a timer of ours that dies with the process.
 */
@RunWith(AndroidJUnit4::class)
class SalatNotificationTest {

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val out get() = File(ctx.filesDir, "salat").apply { mkdirs() }

    private var wasEnabled = false
    private var wasStart = 0
    private var wasEnd = 0

    private fun nm() = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @After
    fun restore() {
        SalatAudio.stop(ctx)
        nm().cancel(SalatReminder.NOTIF_ID)
        SalatReminder.setWindow(ctx, wasStart, wasEnd)
        SalatReminder.setEnabled(ctx, wasEnabled)
    }

    @Test
    fun theReminderClearsItselfFromTheShade() {
        wasEnabled = SalatReminder.enabled(ctx)
        wasStart = SalatReminder.startMinute(ctx)
        wasEnd = SalatReminder.endMinute(ctx)

        // A window that holds right now, so fire() posts the reminder instead of only re-arming.
        SalatReminder.setWindow(ctx, 0, 24 * 60 - 1)
        SalatReminder.setEnabled(ctx, true)
        nm().cancel(SalatReminder.NOTIF_ID)

        SalatReminder.fire(ctx)

        var posted: Notification? = null
        for (i in 0 until 40) {
            posted = nm().activeNotifications?.firstOrNull { it.id == SalatReminder.NOTIF_ID }?.notification
            if (posted != null) break
            Thread.sleep(100)
        }

        val autoCancel = posted != null && (posted.flags and Notification.FLAG_AUTO_CANCEL) != 0
        File(out, "notification-check.txt").writeText(
            if (posted == null) "notification not posted\n"
            else "id=${SalatReminder.NOTIF_ID} timeoutAfter=${posted.timeoutAfter}ms autoCancel=$autoCancel\n"
        )
        assertTrue("the reminder must post its notification", posted != null)
        assertEquals(
            "the notification must clear itself twenty seconds after it appears",
            20_000L,
            posted!!.timeoutAfter
        )
    }
}
