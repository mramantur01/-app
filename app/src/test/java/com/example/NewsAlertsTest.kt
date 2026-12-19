package com.example

import com.example.data.firebase.IntercityTrip
import com.example.util.NewsAlerts
import com.example.data.firebase.TripRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsAlertsTest {
    private val trip = IntercityTrip("t1", "d1", "Бакыт", "Toyota", "02KG1", "Бишкек", "Ош", 1_000_000L, 4, 3, 2000, "", "open", listOf("p"))

    @Test fun aNewTimeIsToldOnlyAfterTheOldOneWasSeen() {
        assertTrue(NewsAlerts.passengerTrips(listOf(trip), emptySet()).single().silent)
        val moved = NewsAlerts.passengerTrips(listOf(trip.copy(departureMillis = 2_000_000L)), setOf("time_t1_1000000")).single()
        assertEquals("time_t1_2000000", moved.key)
        assertTrue(!moved.silent)
    }

    @Test fun aCancelledTripIsTold() {
        assertEquals("cancel_t1", NewsAlerts.passengerTrips(listOf(trip.copy(status = "cancelled")), emptySet()).single().key)
    }

    @Test fun onlyAnAnsweredRequestIsTold() {
        val r = TripRequest("p", "Айбек", "", listOf(2), TripRequest.PENDING, 0)
        assertEquals(null, NewsAlerts.requestAnswer("t1", r))
        assertEquals("answer_t1_1500", NewsAlerts.requestAnswer("t1", r.copy(status = TripRequest.ACCEPTED, agreedSom = 1500))?.key)
    }
}
