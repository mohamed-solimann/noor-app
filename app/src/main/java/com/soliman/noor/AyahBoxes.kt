package com.soliman.noor

import android.content.Context
import org.json.JSONObject

/**
 * Where every ayah sits on the 604 Madinah mushaf page images.
 *
 * The page images are the 1080 x 2160 sheets rendered by the KFGQPC V4 layout engine, so the
 * rectangles were measured from that same engine instead of being fitted afterwards: every page
 * was laid out at the image size, each printed word's box was read off the page, the words were
 * matched in order to the ayah they belong to (the quran.com page word list; 601 of 604 pages
 * carry exactly the same number of words, and on the three that differ by one word the extra
 * word stays with the ayah before it), and the words of one ayah on one line were merged into a
 * single rectangle. Coordinates are page-image pixels, so a tap on the image can be turned into
 * the ayah under the finger at any zoom level.
 */
object AyahBoxes {
    /** One ayah on one page: it can cover several lines, so it carries a list of rectangles. */
    data class Box(val surah: Int, val ayah: Int, val rects: List<FloatArray>)

    private var cache: HashMap<Int, List<Box>>? = null
    private val lock = Any()

    private fun load(ctx: Context): HashMap<Int, List<Box>> {
        cache?.let { return it }
        synchronized(lock) {
            cache?.let { return it }
            val map = HashMap<Int, List<Box>>(700)
            try {
                val text = ctx.assets.open("ayah_boxes.json").bufferedReader().use { it.readText() }
                val pages = JSONObject(text).getJSONArray("pages")
                for (i in 0 until pages.length()) {
                    val po = pages.getJSONObject(i)
                    val number = po.getInt("p")
                    val ayat = po.getJSONArray("a")
                    val list = ArrayList<Box>(ayat.length())
                    for (j in 0 until ayat.length()) {
                        val a = ayat.getJSONArray(j)
                        val rects = a.getJSONArray(2)
                        val rs = ArrayList<FloatArray>(rects.length())
                        for (k in 0 until rects.length()) {
                            val r = rects.getJSONArray(k)
                            rs.add(
                                floatArrayOf(
                                    r.getDouble(0).toFloat(), r.getDouble(1).toFloat(),
                                    r.getDouble(2).toFloat(), r.getDouble(3).toFloat()
                                )
                            )
                        }
                        list.add(Box(a.getInt(0), a.getInt(1), rs))
                    }
                    map[number] = list
                }
            } catch (_: Exception) {
            }
            cache = map
            return map
        }
    }

    /** Reads the file up front, off the main thread, so the first tap is instant. */
    fun prepare(ctx: Context) { load(ctx) }

    /** The ayah under a point of the page image, in image pixels. */
    fun at(ctx: Context, page: Int, x: Float, y: Float): Pair<Int, Int>? {
        val list = load(ctx)[page] ?: return null
        for (b in list) {
            for (r in b.rects) {
                if (x >= r[0] && x <= r[2] && y >= r[1] && y <= r[3]) return b.surah to b.ayah
            }
        }
        return null
    }

    /** The ayah nearest to a point of the page image, so a tap that lands between two lines or
     *  in the margin still picks the ayah he meant instead of doing nothing. */
    fun nearest(ctx: Context, page: Int, x: Float, y: Float): Pair<Int, Int>? {
        val list = load(ctx)[page] ?: return null
        var best: Pair<Int, Int>? = null
        var bestD = Float.MAX_VALUE
        for (b in list) {
            for (r in b.rects) {
                val dx = when {
                    x < r[0] -> r[0] - x
                    x > r[2] -> x - r[2]
                    else -> 0f
                }
                val dy = when {
                    y < r[1] -> r[1] - y
                    y > r[3] -> y - r[3]
                    else -> 0f
                }
                val d = dx * dx + dy * dy
                if (d < bestD) {
                    bestD = d
                    best = b.surah to b.ayah
                }
            }
        }
        return best
    }

    /** Where one ayah sits on one page, in page-image pixels. Empty when it is not on that page. */
    fun rectsOf(ctx: Context, page: Int, surah: Int, ayah: Int): List<FloatArray> {
        val list = load(ctx)[page] ?: return emptyList()
        for (b in list) if (b.surah == surah && b.ayah == ayah) return b.rects
        return emptyList()
    }

    /** Every ayah on a page, in reading order, as (surah, ayah). */
    fun ayatOn(ctx: Context, page: Int): List<Pair<Int, Int>> =
        (load(ctx)[page] ?: emptyList()).map { it.surah to it.ayah }
}
