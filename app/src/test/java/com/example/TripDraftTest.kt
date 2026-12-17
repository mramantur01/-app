package com.example

import com.example.data.firebase.IntercityTrip
import com.example.ui.screens.TripDraft
import org.junit.Assert.assertEquals
import org.junit.Test

class TripDraftTest {
    private val day = 24 * 60 * 60_000L
    private val trip = IntercityTrip("1", "d", "", "", "", "Бишкек", "Ош", 10 * day, 4, 1, 1800, "Беру багаж", IntercityTrip.OPEN, listOf("p"))

    @Test
    fun repeatIsTheNextDayAndReturnSwapsTheTowns() {
        val again = TripDraft.again(trip, back = false, now = 5 * day)
        assertEquals(TripDraft("Бишкек", "Ош", 11 * day, 4, 1800, "Беру багаж"), again)
        val back = TripDraft.again(trip, back = true, now = 12 * day + 1)
        assertEquals(TripDraft("Ош", "Бишкек", 13 * day, 4, 1800, ""), back)
    }
}
