package com.soliman.noor

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

object Qibla {
    const val KAABA_LAT = 21.4225
    const val KAABA_LON = 39.8262

    fun bearing(lat: Double, lon: Double): Double {
        val dLon = Math.toRadians(KAABA_LON - lon)
        val lat1 = Math.toRadians(lat)
        val lat2 = Math.toRadians(KAABA_LAT)
        val y = sin(dLon)
        val x = cos(lat1) * tan(lat2) - sin(lat1) * cos(dLon)
        var b = Math.toDegrees(atan2(y, x))
        if (b < 0) b += 360.0
        return b
    }
}
