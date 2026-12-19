package com.example

import com.example.util.OfferSkips
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfferSkipsTest {
    @Test fun aSkippedOrderStaysAwayForAMinute() {
        assertFalse(OfferSkips.hidden(null, 5_000))
        assertTrue(OfferSkips.hidden(1_000, 1_000 + OfferSkips.PAUSE_MS - 1))
        assertFalse(OfferSkips.hidden(1_000, 1_000 + OfferSkips.PAUSE_MS))
    }
}
