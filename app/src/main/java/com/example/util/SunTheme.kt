package com.example.util

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/** Day and night by the real sun at the person's place (Bishkek or anywhere in Kyrgyzstan). */
object SunTheme {
    /** True when the sun is below the horizon at [lat], [lng] at [nowMillis]. */
    fun isNight(lat: Double, lng: Double, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val jd = nowMillis / 86_400_000.0 + 2440587.5
        val n = floor(jd - 2451545.0 + 0.0008)
        val jStar = n - lng / 360.0
        val m = Math.toRadians((357.5291 + 0.98560028 * jStar) % 360.0)
        val c = 1.9148 * sin(m) + 0.02 * sin(2 * m) + 0.0003 * sin(3 * m)
        val lambda = Math.toRadians((Math.toDegrees(m) + c + 180.0 + 102.9372) % 360.0)
        val decl = asin(sin(lambda) * sin(Math.toRadians(23.44)))
        // Hour angle of the sun at the horizon (-0.833 degrees: refraction and the disc).
        val latR = Math.toRadians(lat)
        val cosH = (sin(Math.toRadians(-0.833)) - sin(latR) * sin(decl)) / (cos(latR) * cos(decl))
        if (cosH > 1) return true
        if (cosH < -1) return false
        val h0 = acos(cosH)
        // Current hour angle of the sun.
        val solarNoonJd = 2451545.0 + jStar + 0.0053 * sin(m) - 0.0069 * sin(2 * lambda)
        var diff = (jd - solarNoonJd) * 2 * PI
        diff = ((diff + PI) % (2 * PI) + 2 * PI) % (2 * PI) - PI
        return kotlin.math.abs(diff) > h0
    }
}
