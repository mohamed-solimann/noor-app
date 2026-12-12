package com.soliman.noor

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar

/**
 * Draws the home-screen widget layout to PNGs, in the day and the night palette, so its look and
 * its right-to-left order can be checked on a device without a launcher. Test source set only: it
 * ships in nothing.
 */
@RunWith(AndroidJUnit4::class)
class WidgetShotTest {

    @Test
    fun drawWidget() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        // One logged prayer, so the lit chip and the caption are both visible.
        Tracker.log(ctx, Tracker.dayKey(Calendar.getInstance()), "dhuhr", 2)

        val out = File(ctx.filesDir, "widget").apply { mkdirs() }
        for (night in listOf(false, true)) {
            val cfg = Configuration(ctx.resources.configuration)
            cfg.uiMode = (cfg.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                (if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
            val themed = ctx.createConfigurationContext(cfg)

            val parent = FrameLayout(themed)
            val view = PrayerWidget.views(ctx).apply(themed, parent)
            val dm = themed.resources.displayMetrics
            val w = (260 * dm.density).toInt()
            val h = (120 * dm.density).toInt()
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)

            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val name = if (night) "widget_night.png" else "widget_day.png"
            FileOutputStream(File(out, name)).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
