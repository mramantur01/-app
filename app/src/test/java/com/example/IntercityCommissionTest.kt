package com.example

import com.example.data.firebase.IntercityTrip
import com.example.data.model.DriverBalance
import org.junit.Assert.assertEquals
import org.junit.Test

class IntercityCommissionTest {
    private val now = 1_000_000_000_000L

    private fun trip(departure: Long, booked: Int, price: Int, status: String = IntercityTrip.OPEN) = IntercityTrip(
        id = "t", driverId = "d", driverName = "", driverCar = "", driverPlate = "", fromCity = "Кант", toCity = "Бишкек",
        departureMillis = departure, seatsTotal = 4, seatsLeft = 4 - booked, pricePerSeat = price, comment = "",
        status = status, bookedIds = emptyList()
    )

    @Test
    fun chargedOnlyAfterDeparture() {
        // 2 seats × 500 = 1000, 10% = 100; a trip that has not left yet is free.
        val trips = listOf(trip(now - 1, 2, 500), trip(now + 60_000, 4, 500))
        assertEquals(100, DriverBalance.intercityCommission(trips, 10, now))
    }

    @Test
    fun cancelledAndEmptyTripsAreFree() {
        val trips = listOf(trip(now - 1, 3, 500, IntercityTrip.CANCELLED), trip(now - 1, 0, 500))
        assertEquals(0, DriverBalance.intercityCommission(trips, 10, now))
    }

    @Test
    fun commissionIsPartOfTheDebt() {
        assertEquals(130, DriverBalance(commissionSom = 80, paidSom = 50, intercityCommissionSom = 100).debtSom)
    }
}
