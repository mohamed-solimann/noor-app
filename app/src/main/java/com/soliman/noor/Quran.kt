package com.soliman.noor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.util.LruCache
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

data class Surah(val number: Int, val name: String, val english: String, val type: String, val ayahs: List<String>)
data class Page(val number: Int, val surah: Int, val ayah: Int, val count: Int)

/** Pages in the Madinah mushaf, so progress can be stated out of the whole book. */
const val TOTAL_PAGES = 604

/** Search keys only. Never modify the displayed Surah titles or any Qur'an text. */
internal object SurahSearch {
    private val marks = Regex("[\\p{M}\\p{Cf}ـ]")
    private val whitespace = Regex("[\\p{Z}\\s]+")
    private val prefix = Regex("^سوره(?:\\s+|$)")

    private fun normalize(value: String): String {
        val decomposed = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFKD)
        val plain = marks.replace(decomposed, "")
        return whitespace.replace(buildString {
            for (c in plain) append(when (c) {
                'ٱ' -> 'ا'
                'ة' -> 'ه'
                'ى' -> 'ي'
                in '٠'..'٩' -> '0' + (c - '٠')
                in '۰'..'۹' -> '0' + (c - '۰')
                else -> c
            })
        }.trim(), " ")
    }

    fun filter(surahs: List<Surah>, query: String): List<Surah> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return surahs
        val name = prefix.replace(normalize(trimmed), "")
        if (name.isEmpty()) return surahs
        val matches = surahs.mapNotNull { s ->
            val title = prefix.replace(normalize(s.name), "")
            val rank = when {
                s.number.toString() == name || s.english.equals(trimmed, true) -> 0
                title == name || title.removePrefix("ال").replace(" ", "") == name.removePrefix("ال").replace(" ", "") -> 0
                title.contains(name) || s.english.contains(trimmed, ignoreCase = true) -> 1
                else -> return@mapNotNull null
            }
            rank to s
        }
        return matches.sortedBy { it.first }.map { it.second }
    }
}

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

    /** Page that holds a given ayah. */
    fun pageOfAyah(ctx: Context, surah: Int, ayah: Int): Int {
        val surahs = all(ctx)
        val pages = pages(ctx)
        var idx = 1
        for (i in 0 until (surah - 1).coerceAtLeast(0)) idx += surahs.getOrNull(i)?.ayahs?.size ?: 0
        idx += (ayah - 1).coerceAtLeast(0)
        var acc = 1
        for (pg in pages) {
            val start = acc
            val end = acc + pg.count - 1
            if (idx in start..end) return pg.number
            acc = end + 1
        }
        return 1
    }

    fun ayahText(ctx: Context, surah: Int, ayah: Int): String {
        val s = all(ctx).getOrNull(surah - 1) ?: return ""
        return s.ayahs.getOrNull(ayah - 1) ?: ""
    }

    /** The ayah after (surah, ayah) in mushaf order, or null at the end of the Qur'an. */
    fun nextAyah(ctx: Context, surah: Int, ayah: Int): Pair<Int, Int>? {
        val surahs = all(ctx)
        val s = surahs.getOrNull(surah - 1) ?: return null
        if (ayah < s.ayahs.size) return surah to ayah + 1
        if (surah < surahs.size) return surah + 1 to 1
        return null
    }

    /** The ayah before (surah, ayah) in mushaf order, or null at the start of the Qur'an. */
    fun prevAyah(ctx: Context, surah: Int, ayah: Int): Pair<Int, Int>? {
        val surahs = all(ctx)
        if (surahs.getOrNull(surah - 1) == null) return null
        if (ayah > 1) return surah to ayah - 1
        if (surah > 1) {
            val before = surahs.getOrNull(surah - 2) ?: return null
            return surah - 1 to before.ayahs.size.coerceAtLeast(1)
        }
        return null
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
        markRead(ctx, page)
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

    /** Reset only the selected counters, not bookmarks, reading position, goal or past daily logs. */
    fun resetReadCounts(ctx: Context, mushaf: Boolean, today: Boolean) {
        val prefs = sp(ctx)
        val editor = prefs.edit()
        if (mushaf) editor.remove("read_pages").putBoolean("read_seeded", true)
        if (today) {
            val day = todayKey()
            editor.remove("wird_$day").putInt("wird_ver", 2)
            for (flag in listOf("wird_done_day", "wird_asked_day")) {
                if (prefs.getString(flag, null) == day) editor.remove(flag)
            }
        }
        editor.apply()
    }

    // ---- the daily wird is his to close ----
    // Reaching the target only raises the question; the day counts as done when he says so,
    // and saying "not yet" leaves it open so the counter keeps going.

    fun wirdConfirmed(ctx: Context): Boolean = sp(ctx).getString("wird_done_day", null) == todayKey()

    fun confirmWird(ctx: Context) {
        sp(ctx).edit().putString("wird_done_day", todayKey()).putString("wird_asked_day", todayKey()).apply()
    }

    /** True once he has been asked today and answered "not yet", so he is not asked again today. */
    fun wirdAsked(ctx: Context): Boolean = sp(ctx).getString("wird_asked_day", null) == todayKey()

    fun markWirdAsked(ctx: Context) {
        sp(ctx).edit().putString("wird_asked_day", todayKey()).apply()
    }

    // ---- how much of the whole mushaf he has read ----
    // Every page that stayed on screen long enough to count is remembered for good in a set, so
    // a page he comes back to is never counted twice and the total only grows.

    fun markRead(ctx: Context, page: Int): Boolean {
        val cur = sp(ctx).getStringSet("read_pages", emptySet())?.toMutableSet() ?: mutableSetOf()
        if (!cur.add(page.toString())) return false
        sp(ctx).edit().putStringSet("read_pages", cur).apply()
        return true
    }

    fun pagesRead(ctx: Context): Int =
        (sp(ctx).getStringSet("read_pages", emptySet())?.size ?: 0).coerceIn(0, TOTAL_PAGES)

    /**
     * Before 2.1 the pages he had read were only kept per day, one set per date. Fold every one of
     * those days into the all-time set once, so the new progress view starts from what he has
     * actually read instead of from zero.
     */
    fun migrateReadPages(ctx: Context) {
        val prefs = sp(ctx)
        if (prefs.getBoolean("read_seeded", false)) return
        val read = (prefs.getStringSet("read_pages", emptySet()) ?: emptySet()).toMutableSet()
        for ((k, v) in prefs.all) {
            if (k.startsWith("wird_") && v is Set<*>) {
                for (item in v) if (item is String) read.add(item)
            }
        }
        prefs.edit().putStringSet("read_pages", read).putBoolean("read_seeded", true).apply()
    }
}

/** A place he marked in the mushaf: a page, or one ayah on a page, and when he marked it. */
data class Bookmark(val page: Int, val addedAt: Long, val surah: Int = 0, val ayah: Int = 0) {
    val isAyah: Boolean get() = surah > 0 && ayah > 0
}

object Bookmarks {
    private const val P = "noor_bookmarks"

    private fun sp(ctx: Context) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE)

    /** Newest first. Reads both the old "page|time" entries and the newer "page|time|surah|ayah". */
    fun all(ctx: Context): List<Bookmark> =
        (sp(ctx).getStringSet("list", emptySet()) ?: emptySet()).mapNotNull { raw ->
            val parts = raw.split('|')
            val page = parts.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
            Bookmark(
                page,
                parts.getOrNull(1)?.toLongOrNull() ?: 0L,
                parts.getOrNull(2)?.toIntOrNull() ?: 0,
                parts.getOrNull(3)?.toIntOrNull() ?: 0
            )
        }.sortedByDescending { it.addedAt }

    private fun store(ctx: Context, list: Collection<Bookmark>) {
        sp(ctx).edit().putStringSet(
            "list", list.map { "${it.page}|${it.addedAt}|${it.surah}|${it.ayah}" }.toSet()
        ).apply()
    }

    /** One bookmark per page: marking a page again just moves it to the top. */
    fun add(ctx: Context, page: Int) {
        store(ctx, all(ctx).filterNot { it.page == page && !it.isAyah } + Bookmark(page, System.currentTimeMillis()))
    }

    /** One bookmark per ayah: marking the same ayah again just moves it to the top. */
    fun addAyah(ctx: Context, page: Int, surah: Int, ayah: Int) {
        store(
            ctx,
            all(ctx).filterNot { it.page == page && it.surah == surah && it.ayah == ayah } +
                Bookmark(page, System.currentTimeMillis(), surah, ayah)
        )
    }

    fun remove(ctx: Context, b: Bookmark) {
        store(ctx, all(ctx).filterNot { it.page == b.page && it.surah == b.surah && it.ayah == b.ayah })
    }

    fun removePage(ctx: Context, page: Int) {
        store(ctx, all(ctx).filterNot { it.page == page && !it.isAyah })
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

/**
 * One ayah at a time, on its own file, so the screen can follow the reciter.
 * The panel in the mushaf drives it: play and pause, repeat the same ayah, step an ayah
 * either way, and its own volume, which is separate from the phone's media volume.
 */
class AyahPlayer(private val ctx: Context) {
    var reciter: Reciter = Reciters.all[0]
    private var mp: MediaPlayer? = null
    var current: Pair<Int, Int>? = null
        private set
    var playing: Boolean = false
        private set
    var onAdvance: ((Int, Int) -> Unit)? = null

    /** Repeat the same ayah instead of moving on, for when he is memorising it. */
    var repeat: Boolean = false

    /** 0..1 of this player's own volume; the phone's media volume is a separate thing. */
    var volume: Float = 1f
        set(value) {
            field = value.coerceIn(0f, 1f)
            applyVolume()
        }

    private fun applyVolume() {
        val v = volume
        try { mp?.setVolume(v, v) } catch (_: Exception) {}
    }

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
                setOnPreparedListener {
                    applyVolume()
                    start()
                    playing = true
                }
                setOnCompletionListener {
                    val c = current ?: return@setOnCompletionListener
                    if (repeat) play(c.first, c.second) else onAdvance?.invoke(c.first, c.second)
                }
                setOnErrorListener { _, _, _ -> playing = false; true }
                prepareAsync()
            }
        } catch (e: Exception) { playing = false }
    }

    fun pause() {
        try { mp?.pause() } catch (_: Exception) {}
        playing = false
    }

    fun resume() {
        try { mp?.start() } catch (_: Exception) {}
        playing = true
    }

    /** How far into the ayah, and how long it is (0 until the file is ready). */
    fun positionMs(): Int = try { mp?.currentPosition ?: 0 } catch (_: Exception) { 0 }
    fun durationMs(): Int = try { mp?.duration ?: 0 } catch (_: Exception) { 0 }.coerceAtLeast(0)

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

    /** The CDN first: the same file, served from an edge instead of GitHub's raw host, which is
     *  slow to reach from here. Raw stays as the fallback so a blocked CDN still reads. */
    fun urls(page: Int, dark: Boolean): List<String> {
        val theme = if (dark) "dark" else "light"
        return listOf("$MIRROR/$theme/p$page.png", "$BASE/$theme/p$page.png")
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

    // One lock per page, not one for the whole object: a neighbour being fetched must never hold
    // up the page he is looking at, which is what made the spinner sit there for seconds.
    private val pageLocks = ConcurrentHashMap<String, Any>()
    private fun lockFor(name: String): Any = pageLocks.getOrPut(name) { Any() }

    // Pages already decoded stay in memory for a moment, so turning back and forth is instant.
    private val decoded = object : LruCache<String, Bitmap>(20 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    /** The page ready to draw: decoded from memory, then from disk, downloading only if needed. */
    fun bitmap(ctx: Context, page: Int, dark: Boolean): Bitmap? {
        val key = (if (dark) "d" else "l") + page
        decoded.get(key)?.let { return it }
        val file = ensure(ctx, page, dark) ?: return null
        val image = BitmapFactory.decodeFile(file.absolutePath) ?: return null
        decoded.put(key, image)
        return image
    }

    /** Local file of a page, downloading it first when it is not on disk yet. Null when offline. */
    fun ensure(ctx: Context, page: Int, dark: Boolean): File? {
        cached(ctx, page, dark)?.let { return it }
        val name = if (dark) "d$page.png" else "l$page.png"
        val out = File(dir(ctx), name)
        synchronized(lockFor(name)) {
            // Another request for this same page may have finished while we waited for the lock.
            cached(ctx, page, dark)?.let { return it }
            val tmp = File.createTempFile("p$page-", ".part", dir(ctx))
            try {
                for (u in urls(page, dark)) {
                    var conn: HttpURLConnection? = null
                    try {
                        conn = (URL(u).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 8000
                            readTimeout = 20000
                        }
                        if (conn.responseCode != HttpURLConnection.HTTP_OK) continue
                        conn.inputStream.use { input -> tmp.outputStream().use { output -> input.copyTo(output) } }
                        if (tmp.length() > 4096L) {
                            if (out.exists()) out.delete()
                            if (tmp.renameTo(out)) return out
                        }
                    } catch (_: Exception) {
                        // try the next host
                    } finally {
                        try { conn?.disconnect() } catch (_: Exception) {}
                    }
                }
            } finally {
                tmp.delete()
            }
        }
        return null
    }
}
