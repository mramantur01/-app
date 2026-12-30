package com.example.ui.components

import com.example.data.model.GeoPoint
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh

/** Where a map stands and how close (the zoom of Google and OpenStreetMap: the whole world is 256 dp wide at 0). */
data class MapStand(val center: GeoPoint, val zoom: Double)

/**
 * The map of [width] x [height] dp stands so that all [points] are between the margins. A mark rises above its point,
 * so the upper margin is the largest one. On a low map the margins give way: the points are always seen.
 */
fun standFor(
    points: List<GeoPoint>, width: Float, height: Float,
    side: Float, top: Float, bottom: Float, closest: Double = 17.0
): MapStand? {
    if (points.isEmpty() || width <= 0f || height <= 0f) return null
    val xs = points.map { (it.lng + 180) / 360 }
    val ys = points.map { p -> sin(p.lat * PI / 180).let { 0.5 - ln((1 + it) / (1 - it)) / (4 * PI) } }
    val sides = minOf(side, width / 3)
    val less = minOf(1f, height * 0.7f / (top + bottom).coerceAtLeast(1f))
    val above = top * less
    val below = bottom * less
    fun zoomOf(room: Float, span: Double) = if (span <= 0.0) closest else log2(room / (256 * span))
    val zoom = minOf(closest, zoomOf(width - 2 * sides, xs.max() - xs.min()), zoomOf(height - above - below, ys.max() - ys.min())).coerceAtLeast(2.0)
    // The middle of the points comes into the middle of the free room, which is not the middle of the map.
    val x = (xs.max() + xs.min()) / 2
    val y = (ys.max() + ys.min()) / 2 + (below - above) / 2 / (256 * 2.0.pow(zoom))
    return MapStand(GeoPoint(atan(sinh(PI * (1 - 2 * y))) * 180 / PI, x * 360 - 180), zoom)
}
