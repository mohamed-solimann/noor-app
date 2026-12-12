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
 * Draws the home-screen widget layout to PNGs, in the day and the night palette and at the three
 * sizes it is offered at, so its look, its right-to-left order and the room each size leaves can be
 * checked on a device without a launcher. Test source set only: it ships in nothing.
 */
@RunWith(AndroidJUnit4::class)
class WidgetShotTest {

    private data class Shot(val tag: String, val w: Int, val h: Int, val size: PrayerWidget.Size)

    @Test
    fun drawWidget() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        // One prayer logged, so a ticked card, the lit segment and the footer total are all visible.
        Tracker.log(ctx, Tracker.dayKey(Calendar.getInstance()), "dhuhr", 2)

        val out = File(ctx.filesDir, "widget").apply { mkdirs() }
        // 4x4, 4x3 and 4x2 as a launcher on a normal phone gives them.
        val shots = listOf(
            Shot("", 300, 300, PrayerWidget.Size.FULL),
            Shot("_medium", 300, 215, PrayerWidget.Size.MEDIUM),
            Shot("_compact", 300, 145, PrayerWidget.Size.COMPACT)
        )
        for (shot in shots) {
            for (night in listOf(false, true)) {
                val cfg = Configuration(ctx.resources.configuration)
                cfg.uiMode = (cfg.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    (if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
                val themed = ctx.createConfigurationContext(cfg)

                val parent = FrameLayout(themed)
                val view = PrayerWidget.views(ctx, shot.size).apply(themed, parent)
                val dm = themed.resources.displayMetrics
                val w = (shot.w * dm.density).toInt()
                val h = (shot.h * dm.density).toInt()
                view.measure(
                    View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
                )
                view.layout(0, 0, w, h)

                val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                view.draw(Canvas(bitmap))
                val name = "widget" + shot.tag + if (night) "_night.png" else "_day.png"
                FileOutputStream(File(out, name)).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }
}
