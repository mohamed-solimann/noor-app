package com.soliman.noor

import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.ImageView
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * The poster he chose, drawn as the launch screen. It fills the window with the image cropped to
 * the phone's shape (never stretched), and hands over to the app as soon as the process is up:
 * no timer, no artificial wait.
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
        // The poster stays up for exactly as long as the app takes to start: this screen leaves
        // the foreground only once the app itself is on screen, so there is no gap and no timer.
        startActivity(Intent(this, MainActivity::class.java))
        overridePendingTransition(0, 0)
    }

    override fun onStop() {
        super.onStop()
        if (!isFinishing) finish()
    }
}
