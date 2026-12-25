package com.example

import com.example.data.firebase.AppConfig
import com.example.util.hourOfDay
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

/** The night tariff depends on the hour, so the shared hour must be the phone's own. */
class HourOfDayTest {
    private fun at(hour: Int) = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 26, hour, 30, 0)
    }.timeInMillis

    @Test
    fun everyHourMatchesTheCalendar() {
        for (h in 0..23) assertEquals(h, hourOfDay(at(h)))
    }

    @Test
    fun nightSurchargeAcrossMidnight() {
        val c = AppConfig(nightPercent = 20, nightFromHour = 23, nightToHour = 6, holidayPercent = 5)
        assertEquals(25, c.timeSurchargePercent(at(23)))
        assertEquals(25, c.timeSurchargePercent(at(0)))
        assertEquals(25, c.timeSurchargePercent(at(5)))
        assertEquals(5, c.timeSurchargePercent(at(6)))
        assertEquals(5, c.timeSurchargePercent(at(22)))
    }
}
