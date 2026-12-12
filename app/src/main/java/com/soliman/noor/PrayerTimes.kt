package com.soliman.noor

import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

data class Prayer(val name: String, val hour: Double) {
    /** 3:45 م, never 15:45: the whole app is on a 12-hour clock. The numerals themselves are left
     *  exactly as they were, so this changes the clock and nothing else. */
    fun text(): String {
        val mins = minutes()
        val h24 = (mins / 60) % 24
        val suffix = if (h24 < 12) "ص" else "م"
        val h = if (h24 % 12 == 0) 12 else h24 % 12
        return String.format(Locale.US, "%d:%02d %s", h, mins % 60, suffix)
    }
    fun minutes(): Int {
        var h = hour
        if (h < 0) h += 24.0
        if (h >= 24) h -= 24.0
        return (h * 60).toInt()
    }
}

object PrayerCalc {
    private fun dsin(d: Double) = sin(Math.toRadians(d))
    private fun dcos(d: Double) = cos(Math.toRadians(d))
    private fun dtan(d: Double) = tan(Math.toRadians(d))
    private fun darcsin(x: Double) = Math.toDegrees(asin(x))
    private fun darccos(x: Double) = Math.toDegrees(acos(x))
    private fun darctan2(y: Double, x: Double) = Math.toDegrees(atan2(y, x))
    private fun fix(a: Double, b: Double): Double { var r = a - b * Math.floor(a / b); if (r < 0) r += b; return r }
    private fun fixAngle(a: Double) = fix(a, 360.0)
    private fun fixHour(a: Double) = fix(a, 24.0)

    private fun julian(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) { y -= 1; m += 12 }
        val a = Math.floor(y / 100.0)
        val b = 2 - a + Math.floor(a / 4)
        return Math.floor(365.25 * (y + 4716)) + Math.floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private fun sunPosition(jd: Double): Triple<Double, Double, Double> {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * dsin(g) + 0.020 * dsin(2 * g))
        val e = 23.439 - 0.00000036 * d
        val ra = fixHour(darctan2(dcos(e) * dsin(l), dcos(l)) / 15.0)
        val decl = darcsin(dsin(e) * dsin(l))
        val eqt = q / 15.0 - ra
        return Triple(decl, eqt, l)
    }

    private fun timeForAngle(angle: Double, lat: Double, decl: Double): Double {
        val c = (-dsin(angle) - dsin(decl) * dsin(lat)) / (dcos(decl) * dcos(lat))
        if (c > 1.0 || c < -1.0) return Double.NaN
        return darccos(c) / 15.0
    }

    fun times(cal: Calendar, lat: Double, lng: Double, fajrAngle: Double = 19.5, ishaAngle: Double = 17.5, ishaMinutes: Int = 0): List<Prayer> {
        val jd = julian(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)) - lng / (15.0 * 24.0)
        val sp = sunPosition(jd)
        val decl = sp.first
        val eqt = sp.second
        val tz = cal.get(Calendar.ZONE_OFFSET) / 3600000.0 + cal.get(Calendar.DST_OFFSET) / 3600000.0
        val dhuhr = fixHour(12.0 + tz - lng / 15.0 - eqt)
        val fajr = dhuhr - timeForAngle(fajrAngle, lat, decl)
        val sunrise = dhuhr - timeForAngle(0.833, lat, decl)
        val maghrib = dhuhr + timeForAngle(0.833, lat, decl)
        val isha = if (ishaMinutes > 0) maghrib + ishaMinutes / 60.0 else dhuhr + timeForAngle(ishaAngle, lat, decl)
        val asrAngle = -Math.toDegrees(atan(1.0 / (1.0 + dtan(abs(lat - decl)))))
        val asr = dhuhr + timeForAngle(asrAngle, lat, decl)
        return listOf(
            Prayer("الفجر", fajr),
            Prayer("الشروق", sunrise),
            Prayer("الظهر", dhuhr),
            Prayer("العصر", asr),
            Prayer("المغرب", maghrib),
            Prayer("العشاء", isha)
        )
    }

    fun next(times: List<Prayer>, nowMinutes: Int): Pair<Prayer, Int> {
        for (p in times) {
            if (p.name == "الشروق") continue
            if (p.minutes() > nowMinutes) return p to (p.minutes() - nowMinutes)
        }
        val fajr = times.first()
        return fajr to (24 * 60 - nowMinutes + fajr.minutes())
    }
}
