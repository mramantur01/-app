package com.example

import com.example.util.AutoTripStatus
import com.example.util.AutoTripStatus.Step
import org.junit.Assert.assertEquals
import org.junit.Test

class AutoTripStatusTest {
    @Test fun arrivesAtThePickupOnlyWhenSwitchedOn() {
        val auto = AutoTripStatus()
        assertEquals(Step.NONE, auto.onFix(0.5, false, true, false))
        assertEquals(Step.NONE, auto.onFix(0.05, false, false, false))
        assertEquals(Step.ARRIVE, auto.onFix(0.05, false, true, false))
    }

    @Test fun startsAfterTwoReadingsAwayFromThePickup() {
        val auto = AutoTripStatus()
        // Never at the pickup: a far reading must not start the trip.
        assertEquals(Step.NONE, auto.onFix(1.0, true, true, true))
        assertEquals(Step.NONE, auto.onFix(1.0, true, true, true))
        assertEquals(Step.NONE, auto.onFix(0.05, true, true, true))
        assertEquals(Step.NONE, auto.onFix(0.4, true, true, true))
        assertEquals(Step.START, auto.onFix(0.6, true, true, true))
    }
}
