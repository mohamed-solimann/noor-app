package com.soliman.noor

import android.content.Context
import android.media.MediaPlayer
import org.json.JSONObject

data class Surah(val number: Int, val name: String, val english: String, val type: String, val ayahs: List<String>)
data class Page(val number: Int, val surah: Int, val ayah: Int, val count: Int)

object QuranRepo {
    private var loaded: List<Surah>? = null
    private var pages: List<Page>? = null

    fun all(ctx: Context): List<Surah> {
        loaded?.let { return it }
        val text = ctx.assets.open("quran.json").bufferedReader().use { it.readText() }
        val arr = JSONObject(text).getJSONArray("surahs")
        val list = ArrayList<Surah>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val a = o.getJSONArray("ayahs")
            val ayahs = ArrayList<String>(a.length())
            for (j in 0 until a.length()) ayahs.add(a.getString(j))
            list.add(Surah(o.getInt("n"), o.getString("name"), o.getString("en"), o.getString("type"), ayahs))
        }
        loaded = list
        return list
    }

    fun pages(ctx: Context): List<Page> {
        pages?.let { return it }
        val text = ctx.assets.open("pages.json").bufferedReader().use { it.readText() }
        val arr = JSONObject(text).getJSONArray("pages")
        val list = ArrayList<Page>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(Page(o.getInt("p"), o.getInt("s"), o.getInt("a"), o.getInt("n")))
        }
        pages = list
        return list
    }

    /** Ayahs of a page as (surahNumber, ayahIndexZeroBased, text). */
    fun pageAyahs(ctx: Context, page: Page): List<Triple<Int, Int, String>> {
        val surahs = all(ctx)
        val out = ArrayList<Triple<Int, Int, String>>(page.count)
        var s = page.surah
        var a = page.ayah - 1
        var left = page.count
        while (left > 0 && s <= surahs.size) {
            val surah = surahs[s - 1]
            if (a >= surah.ayahs.size) { s++; a = 0; continue }
            out.add(Triple(s, a, surah.ayahs[a]))
            a++; left--
        }
        return out
    }
}

object Progress {
    private const val P = "noor_progress"
    private fun sp(ctx: Context) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE)

    fun lastPage(ctx: Context): Int = sp(ctx).getInt("page", 1)
    fun savePage(ctx: Context, page: Int) {
        sp(ctx).edit().putInt("page", page).putLong("ts", System.currentTimeMillis()).apply()
    }
    fun hasStarted(ctx: Context): Boolean = sp(ctx).getLong("ts", 0L) > 0L
}

class AyahPlayer(private val ctx: Context) {
    private var mp: MediaPlayer? = null
    var current: Pair<Int, Int>? = null
        private set
    var playing: Boolean = false
        private set
    var onAdvance: ((Int, Int) -> Unit)? = null

    private fun url(surah: Int, ayah: Int): String {
        val s = surah.toString().padStart(3, '0')
        val a = ayah.toString().padStart(3, '0')
        return "https://everyayah.com/data/Alafasy_128kbps/$s$a.mp3"
    }

    fun play(surah: Int, ayah: Int) {
        stop()
        current = surah to ayah
        playing = true
        try {
            mp = MediaPlayer().apply {
                setDataSource(url(surah, ayah))
                setOnPreparedListener { start() }
                setOnCompletionListener {
                    val c = current ?: return@setOnCompletionListener
                    onAdvance?.invoke(c.first, c.second)
                }
                setOnErrorListener { _, _, _ -> playing = false; true }
                prepareAsync()
            }
        } catch (e: Exception) { playing = false }
    }

    fun stop() {
        try { mp?.release() } catch (_: Exception) {}
        mp = null
        playing = false
    }
}
