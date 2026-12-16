package com.soliman.noor

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

/** The name he chose, where the system and the launcher read it, and nowhere left carrying the old one. */
@RunWith(AndroidJUnit4::class)
class AppIdentityTest {
    @Test fun theAppAndItsWidgetAreCalledMasira() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val pm = ctx.packageManager
        val info = pm.getApplicationInfo(ctx.packageName, 0)
        assertEquals("مسيرة", pm.getApplicationLabel(info).toString())
        assertEquals("com.soliman.masira", ctx.packageName)
        val widget = AppWidgetManager.getInstance(ctx)
            .installedProviders
            .first { it.provider.packageName == ctx.packageName }
        assertEquals("مسيرة", widget.loadLabel(pm).toString())
        assertEquals("مسيرة", ctx.getString(R.string.app_name))
        assertFalse(ctx.getString(R.string.widget_description).contains("نور"))
        for (id in intArrayOf(R.string.app_name, R.string.widget_description)) {
            assertFalse(ctx.getString(id).replace("المنورة", "").contains("نور"))
        }
        println("Identity: label=${pm.getApplicationLabel(info)} widget=${widget.loadLabel(pm)} package=${ctx.packageName}")
    }
}
