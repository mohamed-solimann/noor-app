package com.soliman.noor

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.util.Calendar
import java.util.Locale

data class PrayerLog(val state: Int, val points: Int)

/** Bumped every time a prayer is logged, from inside the app or from the home-screen widget, so
 *  the day list, the points, the streak and the reports all read the new numbers at once. */
object DataSignal {
    var version by mutableIntStateOf(0)
        private set
    fun bump() { version++ }
}

object Tracker {
    val PRAYERS = listOf("fajr" to "الفجر", "dhuhr" to "الظهر", "asr" to "العصر", "maghrib" to "المغرب", "isha" to "العشاء")
    /** "تم الصلاة": prayed, but not recorded as in time. Its own stored code, so old logs keep
     *  their meaning: codes 1..3 are untouched and this one is new. */
    const val PRAYED = 4

    // Stored code to label, in the order the dialog lists them. Codes are never renumbered:
    // 1..3 already sit in his saved logs from earlier versions.
    val STATES = listOf(
        0 to "لم تُسجل",
        PRAYED to "تم الصلاة",
        1 to "في الوقت",
        2 to "جماعة",
        3 to "في المسجد"
    )
    fun pointsFor(state: Int): Int = when (state) { PRAYED -> 5; 1 -> 10; 2 -> 20; 3 -> 27; else -> 0 }

    private fun sp(ctx: Context) = ctx.getSharedPreferences("noor_tracker", Context.MODE_PRIVATE)

    fun key(day: String, prayer: String) = "d_${day}_$prayer"

    fun dayKey(cal: Calendar): String = String.format(
        Locale.US, "%04d-%02d-%02d",
        cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
    )

    fun log(ctx: Context, day: String, prayer: String, state: Int) {
        sp(ctx).edit().putInt(key(day, prayer), state).apply()
        if (state > 0) AdhanService.prayerLogged(day, prayer)
        Adhan.schedule(ctx)
        // One write path for every log, so the screens and the widget both hear about it here.
        DataSignal.bump()
        PrayerWidget.refresh(ctx)
    }

    fun get(ctx: Context, day: String, prayer: String): Int = sp(ctx).getInt(key(day, prayer), 0)

    fun dayPoints(ctx: Context, day: String): Int =
        PRAYERS.sumOf { pointsFor(get(ctx, day, it.first)) }

    /** Prayers logged for the day, whatever the tier, so "تم الصلاة" counts like the others. */
    fun dayDone(ctx: Context, day: String): Int =
        PRAYERS.count { get(ctx, day, it.first) > 0 }

    fun totalPoints(ctx: Context): Int {
        val all = sp(ctx).all
        var sum = 0
        for ((k, v) in all) {
            if (k.startsWith("d_") && v is Int) sum += pointsFor(v)
        }
        return sum
    }

    fun level(total: Int): Int = total / 500 + 1

    fun levelProgress(total: Int): Pair<Int, Int> {
        val lv = level(total)
        val base = (lv - 1) * 500
        return (total - base) to 500
    }

    fun levelName(lv: Int): String = when {
        lv <= 1 -> "البداية"
        lv == 2 -> "مواظب"
        lv == 3 -> "ثابت"
        lv == 4 -> "مجتهد"
        lv == 5 -> "مُحافظ"
        else -> "من أهل الصلاة"
    }

    fun streak(ctx: Context): Int {
        val cal = Calendar.getInstance()
        var count = 0
        for (i in 0 until 400) {
            val day = dayKey(cal)
            if (dayDone(ctx, day) >= 5) count++ else if (i > 0) break
            cal.add(Calendar.DAY_OF_MONTH, -1)
        }
        return count
    }

    fun last7(ctx: Context): List<Pair<String, Int>> {
        val out = ArrayList<Pair<String, Int>>()
        val cal = Calendar.getInstance()
        for (i in 6 downTo 0) {
            val c = cal.clone() as Calendar
            c.add(Calendar.DAY_OF_MONTH, -i)
            out.add(dayKey(c) to dayDone(ctx, dayKey(c)))
        }
        return out
    }

    fun weekCount(ctx: Context): Int {
        var n = 0
        val cal = Calendar.getInstance()
        for (i in 0 until 7) {
            val c = cal.clone() as Calendar
            c.add(Calendar.DAY_OF_MONTH, -i)
            n += dayDone(ctx, dayKey(c))
        }
        return n
    }

    fun monthPoints(ctx: Context): Int {
        val cal = Calendar.getInstance()
        var sum = 0
        for (i in 0 until 30) {
            val c = cal.clone() as Calendar
            c.add(Calendar.DAY_OF_MONTH, -i)
            sum += dayPoints(ctx, dayKey(c))
        }
        return sum
    }

    /** The stored key for a day number since 1970-01-01, so the report can walk any week. */
    fun dayKey(epoch: Long): String {
        val (y, m, d) = HijriCal.civil(epoch)
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }

    private fun parseDay(day: String): Long? {
        val parts = day.split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        return HijriCal.epoch(y, m, d)
    }

    /** Every day where all five prayers were logged, oldest first. */
    private fun completeDays(ctx: Context): List<Long> {
        val counts = HashMap<String, Int>()
        for ((k, v) in sp(ctx).all) {
            if (!k.startsWith("d_") || k.length < 12 || v !is Int || v == 0) continue
            val day = k.substring(2, 12)
            counts[day] = (counts[day] ?: 0) + 1
        }
        return counts.entries
            .filter { it.value >= 5 }
            .mapNotNull { parseDay(it.key) }
            .sorted()
    }

    /** The longest run of days where all five prayers were logged. */
    fun bestStreak(ctx: Context): Int {
        var best = 0
        var run = 0
        var prev = Long.MIN_VALUE
        for (e in completeDays(ctx)) {
            run = if (prev != Long.MIN_VALUE && e == prev + 1) run + 1 else 1
            if (run > best) best = run
            prev = e
        }
        return best
    }
}

/** The Hijri date as the app shows it everywhere, read from the Umm al-Qura calendar in [HijriCal]. */
object Hijri {
    fun today(): String = HijriCal.text(HijriCal.today())

    fun fromGregorian(year: Int, month: Int, day: Int): String =
        HijriCal.text(HijriCal.fromEpoch(HijriCal.epoch(year, month, day)))
}

object ArabicDate {
    private val days = listOf("الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")
    /** The short form he chose for the strip, in his own spelling: سبت، أحد، ثنين، ثلاث، أربع، خميس، جمعة. */
    private val short = listOf("أحد", "ثنين", "ثلاث", "أربع", "خميس", "جمعة", "سبت")
    private val months = listOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )
    fun today(): String {
        val c = Calendar.getInstance()
        val d = days[c.get(Calendar.DAY_OF_WEEK) - 1]
        val m = months[c.get(Calendar.MONTH)]
        return "$d، ${c.get(Calendar.DAY_OF_MONTH)} $m"
    }
    fun shortDay(offsetFromToday: Int): String {
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_MONTH, offsetFromToday)
        return short[c.get(Calendar.DAY_OF_WEEK) - 1]
    }
    /** A stored day key read back the way he says it: «الأربعاء ١٦ ديسمبر». */
    fun full(dayKey: String): String {
        val parts = dayKey.split("-")
        if (parts.size != 3) return dayKey
        val c = Calendar.getInstance().apply {
            set(parts[0].toIntOrNull() ?: return dayKey, (parts[1].toIntOrNull() ?: return dayKey) - 1, parts[2].toIntOrNull() ?: return dayKey)
        }
        val d = days[c.get(Calendar.DAY_OF_WEEK) - 1]
        return "$d ${c.get(Calendar.DAY_OF_MONTH)} ${months[c.get(Calendar.MONTH)]}"
    }

    fun dayNumber(offsetFromToday: Int): Int {
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_MONTH, offsetFromToday)
        return c.get(Calendar.DAY_OF_MONTH)
    }
}
