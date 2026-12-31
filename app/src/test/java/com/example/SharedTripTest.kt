package com.example

import com.example.data.firebase.RideStatus
import com.example.data.firebase.SharedRide
import com.example.data.model.SharedTrip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharedTripTest {
    private val hour = 60 * 60_000L

    private fun ride(id: String, status: String = RideStatus.BOOKED, at: Long = 100 * hour, seats: Int = 1, dropLat: Double = 42.65, city: String = "Бишкек") = SharedRide(
        id = id, passengerId = "p$id", passengerName = id, status = status, driverId = "d", driverName = null, driverCar = null,
        driverPlate = null, driverPayPhone = null, serviceType = "INTERCITY", city = city, pickupAddress = "a", dropoffAddress = "b",
        pickupLat = 42.87, pickupLng = 74.6, dropoffLat = dropLat, dropoffLng = 77.08, priceSom = 750, comment = null,
        driverLat = null, driverLng = null, scheduledAtMillis = at, seats = seats
    )

    @Test
    fun oneRunIsSameDirectionWithinAnHour() {
        val anchor = ride("1", seats = 2)
        val mine = listOf(anchor, ride("2", at = 101 * hour), ride("late", at = 103 * hour), ride("other", dropLat = 41.0),
            ride("gone", status = RideStatus.CANCELLED), ride("city", city = "Ош"))
        val members = SharedTrip.members(mine, anchor)
        assertEquals(listOf("1", "2"), members.map { it.id })
        assertEquals(4, SharedTrip.freeSeats(members))
        assertEquals(1, SharedTrip.freeSeats(members, bookedInApp = 3))
    }

    @Test
    fun runIsNamedByItsTowns() {
        assertEquals("Бишкек → Чолпон-Ата", SharedTrip.title(ride("1").copy(dropoffAddress = "Чолпон-Ата, улица Советская, 5")))
        assertEquals("Бишкек → b", SharedTrip.title(ride("1")))
    }

    @Test
    fun onlyOrdersThatFitAreOffered() {
        val anchor = ride("1", seats = 5)
        val open = listOf(ride("small", status = RideStatus.SEARCHING, seats = 2), ride("big", status = RideStatus.SEARCHING, seats = 3))
        assertEquals(listOf("small"), SharedTrip.suggestions(open, anchor, SharedTrip.freeSeats(listOf(anchor))).map { it.id })
    }

    @Test
    fun aRunIsOnTheWayOnlyWithSeveralPassengers() {
        assertNull(SharedTrip.running(listOf(ride("1", status = RideStatus.ASSIGNED))))
        assertEquals("1", SharedTrip.running(listOf(ride("1", status = RideStatus.ASSIGNED), ride("2")))?.id)
        assertNull(SharedTrip.running(listOf(ride("1", status = RideStatus.COMPLETED), ride("2"))))
    }
}

class BookedGroupTest {
    private val hour = 60 * 60_000L
    private fun ride(id: String, at: Long) = SharedRide(
        id = id, passengerId = "p$id", passengerName = id, status = RideStatus.BOOKED, driverId = "d", driverName = null, driverCar = null,
        driverPlate = null, driverPayPhone = null, serviceType = "INTERCITY", city = "Бишкек", pickupAddress = "a", dropoffAddress = "b",
        pickupLat = 42.87, pickupLng = 74.6, dropoffLat = 40.5, dropoffLng = 72.8, priceSom = 750, comment = null,
        driverLat = null, driverLng = null, scheduledAtMillis = at, seats = 1
    )

    @Test
    fun passengersOfOneTripShareACard() {
        val groups = com.example.ui.screens.groupBooked(listOf(ride("1", 100 * hour), ride("2", 100 * hour + 20 * 60_000L), ride("3", 110 * hour)))
        assertEquals(listOf(listOf("1", "2"), listOf("3")), groups.map { g -> g.map { it.id } })
    }
}
