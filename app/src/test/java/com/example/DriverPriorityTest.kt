package com.example

import com.example.util.DriverPriority
import org.junit.Assert.assertEquals
import org.junit.Test

class DriverPriorityTest {
    @Test fun morePointsMeanOrdersSooner() {
        assertEquals(69, DriverPriority.MAX)
        assertEquals(0, DriverPriority.points(DriverPriority.earned(setOf("passport"), null, emptyList())))
        assertEquals(15, DriverPriority.points(DriverPriority.earned(setOf("insurance"), 79, listOf(5))))
        assertEquals(69, DriverPriority.points(DriverPriority.earned(setOf("insurance", "taxi_license"), 80, List(5) { 5 })))
        assertEquals(10_000L, DriverPriority.delayMs(0))
        assertEquals(0L, DriverPriority.delayMs(69))
    }
}
