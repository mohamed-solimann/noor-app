package com.soliman.noor

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.ViewGroup
import android.widget.ImageView
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * The poster he chose, drawn as the launch screen. It fills the window with the image cropped to
 * the phone's shape (never stretched), and hands over to the app once it is up. The app start
 * alone was faster than a blink on the emulator, so the poster gets a short floor to stay
 * readable; it is a ceiling on the wait, not a fixed hold.
 */
class SplashActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val poster = ImageView(this).apply {
            setImageResource(R.drawable.splash_poster)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        setContentView(poster)
        WindowInsetsControllerCompat(window, poster).isAppearanceLightStatusBars = false
        WindowInsetsControllerCompat(window, poster).isAppearanceLightNavigationBars = false
        // Draw the poster first, then hand over: this screen leaves the foreground only once the
        // app itself is on screen, so the poster covers the whole start with no gap.
        val shownAt = SystemClock.uptimeMillis()
        window.decorView.post {
            val remaining = MIN_VISIBLE_MS - (SystemClock.uptimeMillis() - shownAt)
            val handOver = {
                startActivity(Intent(this, MainActivity::class.java))
                overridePendingTransition(0, 0)
            }
            if (remaining > 0) window.decorView.postDelayed(handOver, remaining) else handOver()
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isFinishing) finish()
    }

    private companion object {
        /** Long enough to read the poster, short enough that opening the app still feels instant. */
        const val MIN_VISIBLE_MS = 1200L
    }
}
