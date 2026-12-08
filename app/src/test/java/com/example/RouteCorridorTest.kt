package com.example

import com.example.data.model.GeoPoint
import com.example.util.RouteCorridor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteCorridorTest {
    private val road = listOf(GeoPoint(42.89, 74.85), GeoPoint(42.89, 74.95))

    @Test
    fun pointBesideTheRoadIsMeasuredToTheRoad() {
        assertEquals(1.1, RouteCorridor.distanceKm(GeoPoint(42.90, 74.90), road), 0.05)
    }

    @Test
    fun pointBehindTheStartIsMeasuredToTheStart() {
        assertTrue(RouteCorridor.distanceKm(GeoPoint(42.89, 74.80), road) > 3.5)
    }
}
