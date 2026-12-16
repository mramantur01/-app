package com.example

import com.example.util.DriverPriority
import org.junit.Assert.assertEquals
import org.junit.Test

class DriverPriorityTest {
    @Test fun moreDocumentsMeanOrdersSooner() {
        assertEquals(0, DriverPriority.level(setOf("passport")))
        assertEquals(1, DriverPriority.level(setOf("insurance")))
        assertEquals(2, DriverPriority.level(setOf("insurance", "taxi_license")))
        assertEquals(10_000L, DriverPriority.delayMs(0))
        assertEquals(5_000L, DriverPriority.delayMs(1))
        assertEquals(0L, DriverPriority.delayMs(2))
    }
}
