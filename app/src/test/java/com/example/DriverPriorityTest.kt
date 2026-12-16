package com.example

import com.example.util.DriverPriority
import org.junit.Assert.assertEquals
import org.junit.Test

class DriverPriorityTest {
    @Test fun morePointsMeanOrdersSooner() {
        assertEquals(100, DriverPriority.MAX)
        assertEquals(0, DriverPriority.points(DriverPriority.earned(setOf("passport"), null, emptyList(), false, 0, 0, 0, 2026)))
        assertEquals(10, DriverPriority.points(DriverPriority.earned(setOf("insurance"), 79, listOf(5), false, 9, 0, 2015, 2026)))
        assertEquals(100, DriverPriority.points(DriverPriority.earned(DriverPriority.DOCS.toSet(), 80, List(5) { 5 }, true, 50, 10, 2016, 2026)))
        assertEquals(2018, DriverPriority.carYear("Toyota Camry 2018, белый"))
        assertEquals(0, DriverPriority.carYear("Тестовая машина"))
        assertEquals(10_000L, DriverPriority.delayMs(0))
        assertEquals(0L, DriverPriority.delayMs(100))
    }
}
