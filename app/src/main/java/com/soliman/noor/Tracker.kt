package com.soliman.noor

import android.content.Context
import java.util.Calendar
import java.util.Locale

data class PrayerLog(val state: Int, val points: Int)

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
}

object Hijri {
    private val months = listOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة"
    )

    fun today(): String {
        val c = Calendar.getInstance()
        return fromGregorian(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    fun fromGregorian(year: Int, month: Int, day: Int): String {
        var y = year
        var m = month
        if (m < 3) { y -= 1; m += 12 }
        val a = y / 100
        val b = 2 - a + a / 4
        var jd = (365.25 * (y + 4716)).toInt() + (30.6001 * (m + 1)).toInt() + day + b - 1524
        jd += 13
        var l = jd - 1948440 + 10632
        val n = (l - 1) / 10631
        l = l - 10631 * n + 354
        val j = ((10985 - l) / 5316) * ((50 * l) / 17719) + (l / 5670) * ((43 * l) / 15238)
        l = l - ((30 - j) / 15) * ((17719 * j) / 50) - (j / 16) * ((15238 * j) / 43) + 29
        val hm = (24 * l) / 709
        val hd = l - (709 * hm) / 24
        val hy = 30 * n + j - 30
        val monthName = months.getOrElse((hm - 1).coerceIn(0, 11)) { "" }
        return "$hd $monthName $hy هـ"
    }
}

object ArabicDate {
    private val days = listOf("الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")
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
        return days[c.get(Calendar.DAY_OF_WEEK) - 1].take(3)
    }
    fun dayNumber(offsetFromToday: Int): Int {
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_MONTH, offsetFromToday)
        return c.get(Calendar.DAY_OF_MONTH)
    }
}
