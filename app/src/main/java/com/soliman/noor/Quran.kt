package com.soliman.noor

import android.content.Context
import android.media.MediaPlayer
import org.json.JSONObject

data class Surah(val number: Int, val name: String, val english: String, val type: String, val ayahs: List<String>)

object QuranRepo {
    private var loaded: List<Surah>? = null

    fun all(ctx: Context): List<Surah> {
        loaded?.let { return it }
        val text = ctx.assets.open("quran.json").bufferedReader().use { it.readText() }
        val root = JSONObject(text)
        val arr = root.getJSONArray("surahs")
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
}

object Progress {
    private const val P = "noor_progress"
    private fun sp(ctx: Context) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE)

    fun last(ctx: Context): Triple<Int, Int, Long> {
        val s = sp(ctx)
        return Triple(s.getInt("surah", 1), s.getInt("ayah", 0), s.getLong("ts", 0L))
    }

    fun save(ctx: Context, surah: Int, ayah: Int) {
        sp(ctx).edit().putInt("surah", surah).putInt("ayah", ayah)
            .putLong("ts", System.currentTimeMillis()).apply()
    }

    fun perSurah(ctx: Context, surah: Int): Int = sp(ctx).getInt("s_$surah", 0)

    fun savePerSurah(ctx: Context, surah: Int, ayah: Int) {
        sp(ctx).edit().putInt("s_$surah", ayah).apply()
    }

    fun isRead(ctx: Context, surah: Int, ayah: Int): Boolean = ayah <= perSurah(ctx, surah)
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
        } catch (e: Exception) {
            playing = false
        }
    }

    fun stop() {
        try { mp?.release() } catch (_: Exception) {}
        mp = null
        playing = false
    }
}
