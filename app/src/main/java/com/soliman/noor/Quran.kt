package com.soliman.noor

import android.content.Context
import android.media.MediaPlayer
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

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

    /** First page of a surah, computed from cumulative ayah counts. */
    fun pageOfSurah(ctx: Context, surah: Int): Int {
        val surahs = all(ctx)
        val pages = pages(ctx)
        var idx = 1
        for (i in 0 until surah - 1) idx += surahs[i].ayahs.size
        var acc = 1
        for (pg in pages) {
            val start = acc
            val end = acc + pg.count - 1
            if (idx in start..end) return pg.number
            acc = end + 1
        }
        return 1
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

    private fun todayKey(): String {
        val c = java.util.Calendar.getInstance()
        return String.format(java.util.Locale.US, "%04d-%02d-%02d",
            c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH))
    }

    fun addPageRead(ctx: Context, page: Int) {
        val key = "wird_" + todayKey()
        val cur = sp(ctx).getStringSet(key, emptySet())?.toMutableSet() ?: mutableSetOf()
        cur.add(page.toString())
        sp(ctx).edit().putStringSet(key, cur).apply()
    }

    fun todayPages(ctx: Context): Int = sp(ctx).getStringSet("wird_" + todayKey(), emptySet())?.size ?: 0

    /**
     * One-time cleanup for builds up to 1.5: those counted a page the moment it was shown, so a
     * fresh open of a surah already looked like a finished wird. Drop today's counter once.
     */
    fun migrateWird(ctx: Context) {
        if (sp(ctx).getInt("wird_ver", 0) < 2) {
            sp(ctx).edit().remove("wird_" + todayKey()).putInt("wird_ver", 2).apply()
        }
    }
}

/** A place he marked in the mushaf: the page he was on, and when he marked it. */
data class Bookmark(val page: Int, val addedAt: Long)

object Bookmarks {
    private const val P = "noor_bookmarks"

    private fun sp(ctx: Context) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE)

    /** Newest first. */
    fun all(ctx: Context): List<Bookmark> =
        (sp(ctx).getStringSet("list", emptySet()) ?: emptySet()).mapNotNull { raw ->
            val page = raw.split('|').firstOrNull()?.toIntOrNull() ?: return@mapNotNull null
            Bookmark(page, raw.split('|').getOrNull(1)?.toLongOrNull() ?: 0L)
        }.sortedByDescending { it.addedAt }

    fun has(ctx: Context, page: Int): Boolean = all(ctx).any { it.page == page }

    /** One bookmark per page: marking a page again just moves it to the top. */
    fun add(ctx: Context, page: Int) {
        val cur = (sp(ctx).getStringSet("list", emptySet()) ?: emptySet()).toMutableSet()
        cur.removeAll { it.split('|').firstOrNull()?.toIntOrNull() == page }
        cur.add("$page|${System.currentTimeMillis()}")
        sp(ctx).edit().putStringSet("list", cur).apply()
    }

    fun remove(ctx: Context, page: Int) {
        val cur = (sp(ctx).getStringSet("list", emptySet()) ?: emptySet()).toMutableSet()
        cur.removeAll { it.split('|').firstOrNull()?.toIntOrNull() == page }
        sp(ctx).edit().putStringSet("list", cur).apply()
    }
}

data class Reciter(val id: Int, val label: String, val base: String)

object Reciters {
    val all = listOf(
        Reciter(7, "مشاري راشد العفاسي", "https://verses.quran.com/Alafasy/mp3/"),
        Reciter(1, "عبد الباسط عبد الصمد (مجوّد)", "https://verses.quran.com/AbdulBaset/Mujawwad/mp3/"),
        Reciter(2, "عبد الباسط عبد الصمد (مرتّل)", "https://verses.quran.com/AbdulBaset/Murattal/mp3/"),
        Reciter(8, "محمد صديق المنشاوي (مجوّد)", "https://verses.quran.com/Minshawi/Mujawwad/mp3/"),
        Reciter(9, "محمد صديق المنشاوي (مرتّل)", "https://verses.quran.com/Minshawi/Murattal/mp3/"),
        Reciter(3, "عبد الرحمن السديس", "https://verses.quran.com/Sudais/mp3/"),
        Reciter(10, "سعود الشريم", "https://verses.quran.com/Shuraym/mp3/"),
        Reciter(4, "أبو بكر الشاطري", "https://verses.quran.com/Shatri/mp3/"),
        Reciter(5, "هاني الرفاعي", "https://verses.quran.com/Rifai/mp3/"),
        Reciter(6, "محمود خليل الحصري", "https://mirrors.quranicaudio.com/everyayah/Husary_64kbps/"),
        Reciter(12, "محمود خليل الحصري (المعلّم)", "https://mirrors.quranicaudio.com/everyayah/Husary_Muallim_128kbps/"),
        Reciter(11, "محمد الطبلاوي", "https://mirrors.quranicaudio.com/everyayah/Mohammad_al_Tablaway_128kbps/")
    )
    fun byId(id: Int): Reciter = all.firstOrNull { it.id == id } ?: all[0]
}

class AyahPlayer(private val ctx: Context) {
    var reciter: Reciter = Reciters.all[0]
    private var mp: MediaPlayer? = null
    var current: Pair<Int, Int>? = null
        private set
    var playing: Boolean = false
        private set
    var onAdvance: ((Int, Int) -> Unit)? = null

    private fun url(surah: Int, ayah: Int): String {
        val s = surah.toString().padStart(3, '0')
        val a = ayah.toString().padStart(3, '0')
        return reciter.base + "$s$a.mp3"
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

/**
 * Page images of the Madinah mushaf (King Fahd Complex layout, 604 pages, 15 lines),
 * from the public mushaf-madani-cdn repository: 1080x2160 PNG, one sheet per page,
 * page numbers matching assets/pages.json exactly (page 293 starts Al-Kahf, 604 ends An-Nas).
 * Pages are downloaded once and kept in the app's files dir, so reading works offline after
 * the first look at a page.
 */
object MushafPages {
    private const val BASE = "https://raw.githubusercontent.com/SakinaDevGroup/mushaf-madani-cdn/main"
    private const val MIRROR = "https://cdn.jsdelivr.net/gh/SakinaDevGroup/mushaf-madani-cdn@main"

    fun urls(page: Int, dark: Boolean): List<String> {
        val theme = if (dark) "dark" else "light"
        return listOf("$BASE/$theme/p$page.png", "$MIRROR/$theme/p$page.png")
    }

    private fun dir(ctx: Context): File {
        val d = File(ctx.filesDir, "mushaf")
        if (!d.exists()) d.mkdirs()
        return d
    }

    fun cached(ctx: Context, page: Int, dark: Boolean): File? {
        val f = File(dir(ctx), if (dark) "d$page.png" else "l$page.png")
        return if (f.length() > 0L) f else null
    }

    /** Local file of a page, downloading it first when it is not on disk yet. Null when offline. */
    @Synchronized
    fun ensure(ctx: Context, page: Int, dark: Boolean): File? {
        cached(ctx, page, dark)?.let { return it }
        val out = File(dir(ctx), if (dark) "d$page.png" else "l$page.png")
        val tmp = File(dir(ctx), out.name + ".part")
        for (u in urls(page, dark)) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(u).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 30000
                    instanceFollowRedirects = true
                }
                if (conn.responseCode != HttpURLConnection.HTTP_OK) continue
                conn.inputStream.use { input -> tmp.outputStream().use { output -> input.copyTo(output) } }
                if (tmp.length() > 4096L) {
                    if (out.exists()) out.delete()
                    if (tmp.renameTo(out)) return out
                }
                tmp.delete()
            } catch (_: Exception) {
                // try the mirror next
            } finally {
                try { conn?.disconnect() } catch (_: Exception) {}
            }
        }
        return null
    }
}
