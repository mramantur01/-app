package com.example

import com.example.data.model.ParkRate
import com.example.data.model.ParkSpan
import com.example.data.model.TaxPeriod
import com.example.data.model.TaxiParks
import org.junit.Assert.assertEquals
import org.junit.Test

class TaxiParkTest {
    @Test
    fun shareStartsWhenDriverJoinsAndFollowsThePercent() {
        val periods = TaxiParks.periods(
            listOf(ParkSpan("a", 100, 0)),
            mapOf("a" to listOf(ParkRate(500, 5), ParkRate(0, 3)))
        )
        assertEquals(listOf(TaxPeriod(100, 500, 3, 0), TaxPeriod(500, 0, 5, 0)), periods)
        assertEquals(6, periods[0].taxOn(200))
    }

    @Test
    fun noShareAfterLeavingOrAtZeroPercent() {
        val periods = TaxiParks.periods(
            listOf(ParkSpan("a", 100, 300)),
            mapOf("a" to listOf(ParkRate(0, 3), ParkRate(200, 0), ParkRate(400, 4)))
        )
        assertEquals(listOf(TaxPeriod(100, 200, 3, 0)), periods)
    }
}
