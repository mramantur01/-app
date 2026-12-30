package com.example

import com.example.data.model.GeoPoint
import com.example.ui.components.MapStand
import com.example.ui.components.standFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

/** The trip on the map: every point in view, with room for its mark, on any size of map and for any length of way. */
class MapFitTest {
    private fun GeoPoint.on(map: MapStand, w: Float, h: Float): Pair<Double, Double> {
        fun x(p: GeoPoint) = (p.lng + 180) / 360
        fun y(p: GeoPoint) = 0.5 - ln(tan(PI / 4 + p.lat * PI / 360)) / (2 * PI)
        val world = 256 * 2.0.pow(map.zoom)
        return (w / 2 + (x(this) - x(map.center)) * world) to (h / 2 + (y(this) - y(map.center)) * world)
    }

    private val osh = GeoPoint(40.5139, 72.8161)
    private val bishkek = GeoPoint(42.8746, 74.5698)

    @Test
    fun everyPointIsBetweenTheMargins() {
        val ways = listOf(
            listOf(bishkek, GeoPoint(42.8766, 74.5718)), listOf(bishkek, GeoPoint(42.8746, 74.6900)),
            listOf(bishkek, GeoPoint(43.0600, 74.4770)), listOf(bishkek, osh), listOf(bishkek, bishkek)
        )
        for (way in ways) for (w in listOf(320f, 360f, 411f, 800f)) for (h in listOf(250f, 374f, 700f)) {
            val map = standFor(way, w, h, side = 96f, top = 84f, bottom = 56f)!!
            for (p in way) {
                val (x, y) = p.on(map, w, h)
                assertTrue("$w x $h: $x", x in 95.0..(w - 95.0))
                assertTrue("$w x $h: $y", y in 83.0..(h - 55.0))
            }
            assertTrue(map.zoom <= 17.0)
        }
    }

    @Test
    fun onALowMapThePointsAreStillSeen() {
        for (h in listOf(1f, 30f, 90f, 130f)) {
            val map = standFor(listOf(bishkek, osh), 360f, h, side = 96f, top = 84f, bottom = 56f)!!
            assertTrue(map.zoom.isFinite() && map.center.lat.isFinite())
            // One dp of map shows nothing at all: there it is enough that the numbers are sound.
            if (h >= 30f) for (p in listOf(bishkek, osh)) assertTrue("$h", p.on(map, 360f, h).second in -0.01..(h + 0.01))
        }
    }

    @Test
    fun onePlaceIsNotTooClose() {
        val map = standFor(listOf(bishkek), 400f, 400f, side = 50f, top = 50f, bottom = 50f)!!
        assertEquals(17.0, map.zoom, 0.0)
        assertEquals(bishkek.lat, map.center.lat, 1e-6)
        assertNull(standFor(emptyList(), 400f, 400f, 1f, 1f, 1f))
        assertNull(standFor(listOf(bishkek), 0f, 400f, 1f, 1f, 1f))
    }
}
