package com.soliman.noor

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Asks the launcher to pin the small card, which is the one way an app can put a widget on the home
 * screen without a drag. The launcher draws its own confirmation over the home screen; the host
 * script taps it while this waits, and then photographs the widget and its countdown.
 * Test source set only: it ships in nothing.
 */
@RunWith(AndroidJUnit4::class)
class PinWidgetTest {

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun pinNextWidget() {
        assertTrue("pinning needs Android 8 or later", Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
        val mgr = AppWidgetManager.getInstance(ctx)
        assertTrue("this launcher cannot pin widgets", mgr.isRequestPinAppWidgetSupported)
        val provider = ComponentName(ctx, NextPrayerWidgetProvider::class.java)
        mgr.requestPinAppWidget(provider, null, null)
        // Give the host time to see the dialog, tap Add, and let the launcher bind the widget.
        Thread.sleep(25_000)
    }
}
