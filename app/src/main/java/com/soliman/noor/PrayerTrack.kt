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
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The line under the day's times.
 *
 * It replaces the row of separate dots: one line runs under the six prayers. The stretch of the
 * day that has already gone is drawn solid, the stretch still to come is faded and broken up, and
 * a marker sits at this minute — the sun while the sun is up, the moon after it sets. A small dot
 * stays at each prayer's own place on the line, so the line still says where they sit.
 *
 * The prayer columns are laid out right to left in this app, so the line is drawn that way too:
 * fajr on the right, isha on the left, and the minutes run right to left with them.
 */
@Composable
fun PrayerTrack(
    times: List<Prayer>,
    nowMin: Int,
    modifier: Modifier = Modifier,
    done: Color = Mint,
    left: Color = Color.White.copy(alpha = 0.32f),
    dot: Color = Color.White.copy(alpha = 0.75f),
    mark: Color = Color.White
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier.fillMaxWidth().height(30.dp)) {
        if (times.size < 2) return@Canvas
        val n = times.size
        val firstMin = times.first().minutes()
        val lastMin = times.last().minutes()
        if (lastMin - firstMin <= 0) return@Canvas

        fun columnX(i: Int): Float =
            if (rtl) size.width * (1f - (i + 0.5f) / n) else size.width * ((i + 0.5f) / n)

        val startX = columnX(0)
        val endX = columnX(n - 1)

        // This minute, placed between the two prayers that surround it rather than on a clock
        // scale of its own: the dots sit under their columns, so the marker has to travel between
        // those columns too, or it would stand on a prayer it has not reached yet.
        val here: Float = when {
            nowMin <= firstMin -> startX
            nowMin >= lastMin -> endX
            else -> {
                var x = endX
                for (i in 0 until n - 1) {
                    val a = times[i].minutes()
                    val b = times[i + 1].minutes()
                    if (nowMin in a until b) {
                        val f = if (b > a) (nowMin - a).toFloat() / (b - a) else 0f
                        x = columnX(i) + (columnX(i + 1) - columnX(i)) * f
                        break
                    }
                }
                x
            }
        }

        val y = size.height / 2f
        val line = 2.dp.toPx()

        // What has already passed: one solid stretch from fajr up to this minute.
        drawLine(done, Offset(startX, y), Offset(here, y), strokeWidth = line, cap = StrokeCap.Round)

        // What is still to come: faded and broken up, from this minute to the last prayer.
        // The stretch runs right to left on this card, so it is walked as a fraction of the
        // distance between the marker and the last prayer, never as a left-to-right count.
        val reach = endX - here
        if (abs(reach) > 1f) {
            val dash = 3.dp.toPx() / abs(reach)
            val gap = 3.dp.toPx() / abs(reach)
            var t = 0f
            while (t < 1f) {
                val t2 = minOf(t + dash, 1f)
                drawLine(
                    left,
                    Offset(here + reach * t, y),
                    Offset(here + reach * t2, y),
                    strokeWidth = line,
                    cap = StrokeCap.Round
                )
                t = t2 + gap
            }
        }

        // The prayers' own places on the line.
        for (i in 0 until n) {
            drawCircle(dot, radius = 2.6.dp.toPx(), center = Offset(columnX(i), y))
        }

        // The marker: the sun while the sun is up, the moon after it has set.
        val sunrise = times.getOrNull(1)?.minutes() ?: firstMin
        val sunset = times.getOrNull(4)?.minutes() ?: lastMin
        if (nowMin in sunrise until sunset) {
            drawSun(Offset(here, y), 5.5.dp.toPx(), mark)
        } else {
            drawMoon(Offset(here, y), 6.5.dp.toPx(), mark)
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

/**
 * A crescent: one disc with a second disc of the same size taken out of it, offset to the side.
 * Two discs leave the horns sharp and the body tapering evenly; the whole shape is tilted a
 * little so it reads as a moon at this size rather than as a thick letter C.
 */
private fun DrawScope.drawMoon(c: Offset, r: Float, color: Color) {
    rotate(degrees = -25f, pivot = c) {
        val body = Path().apply { addOval(Rect(c.x - r, c.y - r, c.x + r, c.y + r)) }
        val cut = c.x + r * 0.52f
        val bite = Path().apply { addOval(Rect(cut - r, c.y - r, cut + r, c.y + r)) }
        val crescent = Path().apply { op(body, bite, PathOperation.Difference) }
        drawPath(crescent, color)
    }
}
