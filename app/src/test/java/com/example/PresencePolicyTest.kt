package com.example

import com.example.util.PresencePolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PresencePolicyTest {
    @Test
    fun freeCar() {
        assertTrue(PresencePolicy.shouldPublish(null, 0, false, false))
        assertFalse(PresencePolicy.shouldPublish(400.0, 15_000, false, false))
        assertTrue(PresencePolicy.shouldPublish(400.0, 30_000, false, false))
        assertFalse(PresencePolicy.shouldPublish(20.0, 90_000, false, false))
        // Still on the map: reported well before it counts as gone.
        assertTrue(PresencePolicy.shouldPublish(0.0, 120_000, false, false))
    }

    @Test
    fun busyCarAndRide() {
        assertTrue(PresencePolicy.shouldPublish(0.0, 1_000, true, true))
        assertFalse(PresencePolicy.shouldPublish(900.0, 60_000, true, false))
        assertFalse(PresencePolicy.shouldShareOnRide(10.0, 20_000))
        assertTrue(PresencePolicy.shouldShareOnRide(80.0, 10_000))
    }
}
