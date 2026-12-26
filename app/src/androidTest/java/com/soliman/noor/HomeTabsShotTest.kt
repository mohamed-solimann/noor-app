package com.soliman.noor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/**
 * Draws the home screen in both of its halves — «الفرائض» as it is today and «العبادة» as it waits
 * for its content — in the light theme and the dark one, so the pill and the shorter green card can
 * be looked at instead of imagined. The second half is reached by tapping the segment, so the
 * picture proves the switch works and is not a second rendering of the same state.
 * Test source set only: it ships in nothing.
 */
@RunWith(AndroidJUnit4::class)
class HomeTabsShotTest {

    @get:Rule
    val rule = createComposeRule()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun dir() = File(ctx.filesDir, "hometabs").apply { mkdirs() }

    private fun shot(name: String, dark: Boolean, worship: Boolean) {
        rule.setContent {
            NoorTheme(darkTheme = dark) {
                // The screen itself paints the page behind the cards in the app; the test window
                // does not, so without this the light shots would sit on a black page.
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    HomeScreen(coords = 30.0444 to 31.2357, onOpenMushaf = {})
                }
            }
        }
        rule.waitForIdle()
        if (worship) {
            rule.onNodeWithText("العبادة").performClick()
            rule.waitForIdle()
        }
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        FileOutputStream(File(dir(), "$name.png")).use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    /** The screen as he knows it, with the new pill sitting under the green card. */
    @Test
    fun lightFard() = shot("light_fard", dark = false, worship = false)

    /** The other half, after tapping it: the finished-looking empty state. */
    @Test
    fun lightIbada() = shot("light_ibada", dark = false, worship = true)

    @Test
    fun darkFard() = shot("dark_fard", dark = true, worship = false)

    @Test
    fun darkIbada() = shot("dark_ibada", dark = true, worship = true)
}
