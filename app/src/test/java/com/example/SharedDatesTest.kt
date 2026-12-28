package com.example

import com.example.i18n.dateLocale
import com.example.ui.screens.ageFromRuDate
import com.example.ui.screens.parseRuDate
import com.example.util.dayStart
import com.example.util.daysInMonth
import com.example.util.localDay
import com.example.util.OwnerPayoutGatewayClient
import com.example.util.dayMonth
import com.example.util.departureMillis
import com.example.util.formatDate
import com.example.util.formatDeparture
import com.example.util.millisOf
import com.example.util.momentOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.random.Random

/** The shared date code must give what the Android calendar code gave before. */
class SharedDatesTest {
    private val random = Random(7)
    private val moments = List(3000) { random.nextLong(0L, 2_200_000_000_000L) }

    @Test
    fun momentsMatchTheCalendar() = moments.forEach { at ->
        val c = Calendar.getInstance().apply { timeInMillis = at }
        val m = momentOf(at)
        assertEquals(c.get(Calendar.YEAR), m.year)
        assertEquals(c.get(Calendar.MONTH) + 1, m.month)
        assertEquals(c.get(Calendar.DAY_OF_MONTH), m.day)
        assertEquals(c.get(Calendar.DAY_OF_WEEK), m.weekDay)
        assertEquals(at / 60_000 * 60_000, millisOf(m.year, m.month, m.day, m.hour, m.minute))
    }

    /**
     * The month report goes back over the new year. Dates from 2006 on: before that Kyrgyzstan moved the clocks at
     * midnight of 1 April, and the old code then ended the month an hour late (the shared code gives the real midnight).
     */
    @Test
    fun monthsBackMatchTheCalendar() = moments.filter { it > 1_151_700_000_000L }.take(500).forEach { at ->
        for (back in 0..5) {
            val c = Calendar.getInstance().apply {
                timeInMillis = at
                set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); add(Calendar.MONTH, -back)
            }
            val m = momentOf(at)
            assertEquals(c.timeInMillis, millisOf(m.year, m.month - back, 1))
            c.add(Calendar.MONTH, 1)
            assertEquals(c.timeInMillis, millisOf(m.year, m.month - back + 1, 1))
        }
    }

    /** The driver's day, week and month start where the calendar says; years with the old midnight clock change aside. */
    @Test
    fun startsMatchTheCalendar() = moments.filter { it > 1_151_700_000_000L }.take(1000).forEach { at ->
        fun start(change: Calendar.() -> Unit) = Calendar.getInstance().apply {
            timeInMillis = at
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            change()
        }.timeInMillis
        assertEquals(start {}, dayStart(at))
        assertEquals(start { add(Calendar.DAY_OF_MONTH, -((get(Calendar.DAY_OF_WEEK) + 5) % 7)) }, dayStart(at, week = true))
        assertEquals(start { set(Calendar.DAY_OF_MONTH, 1) }, dayStart(at, month = true))
        assertEquals(Calendar.getInstance().apply { timeInMillis = at }.getActualMaximum(Calendar.DAY_OF_MONTH), daysInMonth(at))
        val london = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = at / 86_400_000L * 86_400_000L }
        val here = Calendar.getInstance().apply { clear(); set(london.get(Calendar.YEAR), london.get(Calendar.MONTH), london.get(Calendar.DAY_OF_MONTH)) }
        assertEquals(here.timeInMillis, localDay(london.timeInMillis))
    }

    @Test
    fun textsMatchTheOldFormat() = moments.take(500).forEach { at ->
        for (p in listOf("dd.MM.yyyy HH:mm", "d MMMM", "EE, d MMM", "LLLL yyyy")) {
            assertEquals(SimpleDateFormat(p, Locale("ru")).format(at), formatDate(at, p, english = false))
            assertEquals(SimpleDateFormat(p, Locale.US).format(at), formatDate(at, p, english = true))
        }
        assertEquals(SimpleDateFormat("EE, d MMM", dateLocale).format(at), formatDate(at, "EE, d MMM"))
        assertEquals(SimpleDateFormat("dd.MM", Locale.US).format(at), dayMonth(at))
    }

    @Test
    fun departuresMatchTheOldCode() = moments.take(1000).forEach { now ->
        for (day in 0..5) {
            val hour = random.nextInt(24)
            val old = Calendar.getInstance().apply {
                timeInMillis = now; add(Calendar.DAY_OF_YEAR, day); set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            assertEquals(old, departureMillis(day, hour, now))
            val date = SimpleDateFormat("dd.MM", Locale.US).format(old)
            val time = SimpleDateFormat("HH:mm", Locale.US).format(old)
            val expected = when (day) { 0 -> "сегодня $date, $time"; 1 -> "завтра $date, $time"; 2 -> "послезавтра $date, $time"; else -> "$date $time" }
            assertEquals(expected, formatDeparture(old, now))
        }
    }

    @Test
    fun birthDates() {
        val f = SimpleDateFormat("dd.MM.yyyy", Locale.US).apply { isLenient = false }
        for (d in listOf("01.01.1990", "29.02.2024", "31.12.1999", "15.08.2005")) assertEquals(f.parse(d)!!.time, parseRuDate(d))
        for (d in listOf("31.02.2020", "29.02.2023", "00.01.2000", "12.13.2000", "1.1.2000", "aa.bb.cccc", "", "01.01.20")) assertNull(d, parseRuDate(d))
        val c = Calendar.getInstance()
        fun born(year: Int) = "%02d.%02d.%04d".format(c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1, year)
        if (born(2000) != "29.02.2000") assertEquals(20, ageFromRuDate(born(c.get(Calendar.YEAR) - 20)))
        assertNull(ageFromRuDate("01.01.${c.get(Calendar.YEAR) + 2}"))
    }

    /** What the payout address check answered with java.net.URI. */
    @Test
    fun payoutAddresses() {
        val ok = listOf("https://api.kgtaxi.kg/pay", "HTTPS://bank.kg", "https://bank.kg:8443/x?y=1", " https://bank.kg/a ")
        val no = listOf("", "https://", "ftp://bank.kg", "bank.kg", "https://user@127.0.0.1/", "https://localhost:80/", "https://[::1]/", "https://10.1.2.3?x", "https://ba nk.kg", "https://bank_1.kg", "https://банк.kg")
        ok.forEach { assertEquals(it, true, OwnerPayoutGatewayClient.isSafePublicHttpsUrl(it)) }
        no.forEach { assertEquals(it, false, OwnerPayoutGatewayClient.isSafePublicHttpsUrl(it)) }
    }
}
