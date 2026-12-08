package com.example

import com.example.data.firebase.IntercityTrip
import com.example.data.model.DriverBalance
import com.example.data.model.TaxPeriod
import org.junit.Assert.assertEquals
import org.junit.Test

class DriverTaxTest {
    private fun trip(departure: Long, booked: Int, price: Int) = IntercityTrip(
        id = "t", driverId = "d", driverName = "", driverCar = "", driverPlate = "", fromCity = "Кант", toCity = "Бишкек",
        departureMillis = departure, seatsTotal = 4, seatsLeft = 4 - booked, pricePerSeat = price, comment = "",
        status = IntercityTrip.OPEN, bookedIds = emptyList()
    )

    @Test
    fun onlyOrdersInsideAPeriodWithItsOwnRates() {
        val periods = listOf(TaxPeriod(100, 200, 1, 1), TaxPeriod(200, 0, 2, 1))
        // Before the first period: free. 1000 at 1%+1% = 20, 1000 at 2%+1% = 30.
        val trips = listOf(trip(50, 2, 500), trip(150, 2, 500), trip(250, 2, 500))
        assertEquals(50, DriverBalance.tax(emptyList(), trips, periods, now = 1000))
    }

    @Test
    fun noPeriodsNoTaxAndTaxIsPartOfTheDebt() {
        assertEquals(0, DriverBalance.tax(emptyList(), listOf(trip(1, 4, 500)), emptyList(), now = 1000))
        assertEquals(34, DriverBalance(commissionSom = 80, paidSom = 50, taxSom = 4).debtSom)
    }
}
