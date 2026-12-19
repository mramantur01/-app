package com.example

import com.example.data.firebase.IntercityTrip
import com.example.data.firebase.canStart
import com.example.data.firebase.isLate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TripStartTest {
    private val now = 1_000_000_000_000L
    private val hour = 60 * 60_000L
    private fun trip(at: Long, left: Int, status: String = IntercityTrip.OPEN) = IntercityTrip(
        id = "t", driverId = "d", driverName = "D", driverCar = "c", driverPlate = "p", fromCity = "Бишкек", toCity = "Ош",
        departureMillis = at, seatsTotal = 4, seatsLeft = left, pricePerSeat = 500, comment = "", status = status, bookedIds = emptyList()
    )

    @Test fun setOffNearTheTimeOrWhenFull() {
        assertFalse(trip(now + 5 * hour, 2).canStart(now))
        assertTrue(trip(now + 5 * hour, 0).canStart(now))
        assertTrue(trip(now + hour / 2, 4).canStart(now))
        assertFalse(trip(now, 0, IntercityTrip.STARTED).canStart(now))
    }

    @Test fun aStartedTripIsNotAskedToMoveItsTime() {
        assertTrue(trip(now - hour, 2).isLate(now))
        assertFalse(trip(now - hour, 2, IntercityTrip.STARTED).isLate(now))
        assertFalse(trip(now - hour, 0).isLate(now))
    }
}
