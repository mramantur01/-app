package com.example

import com.example.data.firebase.QueueSpots
import com.example.data.model.GeoPoint
import com.example.data.model.KgGeoCatalog
import com.example.data.model.KgSettlements
import com.example.util.AutoTripStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** "How far" must be real metres: the price estimate never goes under 800 m, and nothing near ever happened with it. */
class RealDistanceTest {
    private val pickup = GeoPoint(42.8746, 74.5698)
    private fun metresNorth(m: Int) = GeoPoint(pickup.lat + m / 111_195.0, pickup.lng)

    @Test fun theCarArrivesAndLeavesByItself() {
        fun km(m: Int) = KgGeoCatalog.straightKm(metresNorth(m), pickup)
        val auto = AutoTripStatus()
        assertEquals(AutoTripStatus.Step.NONE, auto.onFix(km(300), waiting = false, autoArrive = true, autoStart = true))
        assertEquals(AutoTripStatus.Step.ARRIVE, auto.onFix(km(50), waiting = false, autoArrive = true, autoStart = true))
        auto.onFix(km(50), waiting = true, autoArrive = true, autoStart = true)
        auto.onFix(km(300), waiting = true, autoArrive = true, autoStart = true)
        assertEquals(AutoTripStatus.Step.START, auto.onFix(km(400), waiting = true, autoArrive = true, autoStart = true))
    }

    @Test fun theStationHasItsLine() {
        assertEquals("bishkek2", QueueSpots.at(GeoPoint(42.8650, 74.6060))?.id)
        assertEquals(null, QueueSpots.at(pickup))
    }

    @Test fun theNearestTownIsTheNearest() {
        KgSettlements.all.forEach { assertEquals(0.0, KgGeoCatalog.straightKm(KgSettlements.nearest(it.point)!!.point, it.point), 0.001) }
    }

    /** The ride used to show 60% all the way. */
    @Test fun theShareOfTheWayIsWhereTheCarIs() {
        val end = metresNorth(4000)
        fun share(car: GeoPoint?) = KgGeoCatalog.shareOfWay(car, pickup, end)
        assertEquals(0f, share(null), 0f)
        assertEquals(0f, share(pickup), 0.01f)
        assertEquals(0.25f, share(metresNorth(1000)), 0.01f)
        assertEquals(0.99f, share(end), 0f)
        assertEquals(0f, KgGeoCatalog.shareOfWay(pickup, pickup, pickup), 0f)
    }

    @Test fun thePriceKeepsItsShortestRide() {
        assertEquals(0.8, KgGeoCatalog.haversineKm(metresNorth(50), pickup), 0.0)
        assertTrue(KgGeoCatalog.straightKm(metresNorth(50), pickup) < 0.06)
    }
}
