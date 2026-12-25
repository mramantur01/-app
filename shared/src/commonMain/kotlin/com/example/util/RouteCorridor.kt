package com.example.util

import com.example.data.model.GeoPoint

/** How far a point is from a drawn route ("по пути"). */
object RouteCorridor {
    /** A passenger this close to the road home counts as on the way. */
    const val HOME_KM = 1.5

    fun distanceKm(p: GeoPoint, line: List<GeoPoint>): Double {
        if (line.isEmpty()) return Double.MAX_VALUE
        // Flat approximation around the point: exact enough at city and district distances.
        val kx = 111.32 * kotlin.math.cos((p.lat * kotlin.math.PI / 180.0))
        val ky = 110.57
        fun x(g: GeoPoint) = (g.lng - p.lng) * kx
        fun y(g: GeoPoint) = (g.lat - p.lat) * ky
        if (line.size == 1) return kotlin.math.hypot(x(line[0]), y(line[0]))
        return line.zipWithNext().minOf { (a, b) ->
            val ax = x(a); val ay = y(a)
            val dx = x(b) - ax; val dy = y(b) - ay
            val len = dx * dx + dy * dy
            val t = if (len == 0.0) 0.0 else (-(ax * dx + ay * dy) / len).coerceIn(0.0, 1.0)
            kotlin.math.hypot(ax + t * dx, ay + t * dy)
        }
    }
}
