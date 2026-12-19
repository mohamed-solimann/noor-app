package com.soliman.noor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The line under the day's times.
 *
 * It replaces the row of separate dots: one line runs under the six prayers, the part of the day
 * that has gone is a dimmed dashed stretch, the stretch still to come is solid, and a marker sits
 * at this minute — the sun while the sun is up, the moon after it sets. A small dot stays at each
 * prayer's own place on the line, so the line still says where they sit.
 *
 * The prayer columns are laid out right to left in this app, so the line is drawn that way too:
 * fajr on the right, isha on the left, and the minutes run right to left with them.
 */
@Composable
fun PrayerTrack(
    times: List<Prayer>,
    nowMin: Int,
    modifier: Modifier = Modifier,
    passed: Color = Color.White.copy(alpha = 0.30f),
    coming: Color = Color(0xFF9FD9B6),
    dot: Color = Color.White.copy(alpha = 0.75f)
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier.fillMaxWidth().height(30.dp)) {
        if (times.size < 2) return@Canvas
        val n = times.size
        val firstMin = times.first().minutes().toFloat()
        val lastMin = times.last().minutes().toFloat()
        val span = lastMin - firstMin
        if (span <= 0f) return@Canvas
        val gone = ((nowMin - firstMin) / span).coerceIn(0f, 1f)

        fun columnX(i: Int): Float =
            if (rtl) size.width * (1f - (i + 0.5f) / n) else size.width * ((i + 0.5f) / n)

        val startX = columnX(0)
        val endX = columnX(n - 1)
        fun xAt(f: Float) = startX + (endX - startX) * f

        val y = size.height / 2f
        val line = 2.dp.toPx()
        val here = xAt(gone)

        // What has already passed: dimmed and broken up, so it reads as behind him.
        val dash = 3.dp.toPx()
        val gap = 3.dp.toPx()
        val from = minOf(startX, here)
        val to = maxOf(startX, here)
        var x = from
        while (x < to) {
            val next = minOf(x + dash, to)
            drawLine(passed, Offset(x, y), Offset(next, y), strokeWidth = line, cap = StrokeCap.Round)
            x = next + gap
        }

        // What is still to come, solid, from this minute to the last prayer.
        drawLine(coming, Offset(here, y), Offset(endX, y), strokeWidth = line, cap = StrokeCap.Round)

        // The prayers' own places on the line.
        for (i in 0 until n) {
            drawCircle(dot, radius = 2.6.dp.toPx(), center = Offset(columnX(i), y))
        }

        // The marker: the sun while the sun is up, the moon after it has set.
        val sunrise = times.getOrNull(1)?.minutes() ?: firstMin.toInt()
        val sunset = times.getOrNull(4)?.minutes() ?: lastMin.toInt()
        if (nowMin in sunrise until sunset) {
            drawSun(Offset(here, y), 5.5.dp.toPx(), coming)
        } else {
            drawMoon(Offset(here, y), 6.dp.toPx(), coming)
        }
    }
}

/** A disc with eight short rays: the sun. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSun(c: Offset, r: Float, color: Color) {
    drawCircle(color, radius = r * 0.58f, center = c)
    for (k in 0 until 8) {
        val a = (PI / 4.0 * k).toFloat()
        val from = r * 1.02f
        val to = r * 1.5f
        drawLine(
            color,
            Offset(c.x + cos(a) * from, c.y + sin(a) * from),
            Offset(c.x + cos(a) * to, c.y + sin(a) * to),
            strokeWidth = r * 0.26f,
            cap = StrokeCap.Round
        )
    }
}

/** A crescent: the disc with a bite taken out of its upper right. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMoon(c: Offset, r: Float, color: Color) {
    val outer = Rect(c.x - r, c.y - r, c.x + r, c.y + r)
    val bite = Rect(c.x - r * 0.45f, c.y - r * 1.30f, c.x + r * 1.45f, c.y + r * 0.60f)
    val path = Path().apply {
        arcTo(outer, 70f, 280f, true)
        arcTo(bite, 350f, -280f, false)
        close()
    }
    drawPath(path, color)
}
