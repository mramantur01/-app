package com.example

import com.example.util.DriverLevels
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Test

class DriverLevelsTest {
    private fun day(month: Int) = Calendar.getInstance().apply { clear(); set(2026, month, 10, 12, 0) }.timeInMillis

    @Test fun levelIsHeldFromLastMonth() {
        val now = day(Calendar.DECEMBER)
        val november = List(20) { DriverLevels.Trip(day(Calendar.NOVEMBER), 5) }
        val december = List(3) { DriverLevels.Trip(now, null) }
        assertEquals(30, DriverLevels.monthPoints(november + december, now))
        assertEquals(300, DriverLevels.monthPoints(november + december, now, 1))
        assertEquals(1, DriverLevels.level(november + december, now))
        assertEquals(0, DriverLevels.level(december, now))
        assertEquals(3, DriverLevels.levelFor(5000))
    }
}
