package com.example

import com.example.ui.components.monthChangePercent
import com.example.util.DriverReminders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar

class DriverRemindersTest {
    private fun at(h: Int, m: Int) = Calendar.getInstance().apply {
        clear(); set(2026, Calendar.DECEMBER, 19, h, m)
    }.timeInMillis

    @Test fun aQuarterOfAnHourBeforeTheBestHour() {
        assertEquals("9:45", DriverReminders.goTimeLabel(10))
        assertEquals("23:45", DriverReminders.goTimeLabel(0))
        assertEquals(45 * 60_000L, DriverReminders.goDelayMs(10, at(9, 0)))
        assertEquals((23 * 60 + 45) * 60_000L, DriverReminders.goDelayMs(10, at(10, 0)))
    }

    @Test fun carDatesAreAnnouncedAWeekAndADayBefore() {
        assertEquals(0, DriverReminders.dueStage(8))
        assertEquals(1, DriverReminders.dueStage(7))
        assertEquals(2, DriverReminders.dueStage(1))
        assertEquals(2, DriverReminders.dueStage(-3))
    }

    @Test fun thisMonthAgainstTheLast() {
        assertEquals(12, monthChangePercent(112, 100))
        assertEquals(-50, monthChangePercent(50, 100))
        assertNull(monthChangePercent(50, 0))
    }
}
