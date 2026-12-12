package com.soliman.noor

import android.content.Context
import org.json.JSONObject

/**
 * Where every ayah sits on the 604 Madinah mushaf page images.
 *
 * The page images are the 1080 x 2160 King Fahd Complex pages. The rectangles come from the
 * ayah polygon layer published for the same KFQC mushaf (quran-ws/quran-svg, CC BY 4.0), mapped
 * onto the real page images by fitting the fifteen line rows of each page, then checked against
 * the printed pages. Coordinates are in page-image pixels, so a tap on the image can be turned
 * into the ayah under the finger.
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

    /** Every ayah on a page, in reading order, as (surah, ayah). */
    fun ayatOn(ctx: Context, page: Int): List<Pair<Int, Int>> =
        (load(ctx)[page] ?: emptyList()).map { it.surah to it.ayah }
}
