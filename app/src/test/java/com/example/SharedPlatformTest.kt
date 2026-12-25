package com.example

import com.example.util.dayKey
import com.example.util.fixed
import com.example.util.pad2
import com.example.util.withoutPlusCode
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.Locale

/** The shared helpers that replaced Java-only calls must give the same results as before. */
class SharedPlatformTest {
    @Test
    fun fixedMatchesStringFormat() {
        val rates = listOf(87.5, 95.0, 0.92, 0.17, 1.0)
        for (som in 0..20000 step 7) for (rate in rates) {
            val v = som / rate
            assertEquals("som=$som rate=$rate", String.format(Locale.US, "%.2f", v), v.fixed(2))
            assertEquals("som=$som rate=$rate", String.format(Locale.US, "%.1f", v), v.fixed(1))
        }
        for (i in 0..5000) {
            val avg = 1.0 + i / 1250.0
            assertEquals(String.format(Locale.US, "%.1f", avg), avg.fixed(1))
        }
        assertEquals("-1.50", (-1.5).fixed(2))
        assertEquals("0.00", (-0.001).fixed(2))
    }

    @Test
    fun pad2MatchesFormat() {
        for (m in 0..1439) assertEquals("%02d:%02d".format(m / 60, m % 60), (m / 60).pad2() + ":" + (m % 60).pad2())
    }

    @Test
    fun dayKeyMatchesCalendar() {
        val start = 1_735_689_600_000L // 2025-01-01
        for (d in 0..800) {
            val millis = start + d * 86_400_000L + 3_600_000L * (d % 24)
            val c = Calendar.getInstance().apply { timeInMillis = millis }
            assertEquals(c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR), dayKey(millis))
        }
    }

    @Test
    fun plusCodeIsDropped() {
        assertEquals("проспект Чуй 203, Бишкек", withoutPlusCode("8GQ6+2X, проспект Чуй 203, Бишкек"))
        assertEquals("улица Киевская", withoutPlusCode("улица Киевская"))
    }
}
