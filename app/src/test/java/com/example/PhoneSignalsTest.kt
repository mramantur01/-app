package com.example

import com.example.data.local.LocalProfileEntity
import com.example.data.local.LocalTripEntity
import com.example.util.BookedTrip
import com.example.util.CueSound
import com.example.util.Note
import com.example.util.PageMark
import com.example.util.SoundCue
import com.example.util.TripReminder
import com.example.util.TripsReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import javax.sound.sampled.AudioSystem

/** What both phones share about signals: sounds, reminders, the page of the PDF. */
class PhoneSignalsTest {
    @Test fun everySignalIsASoundFileOtherProgramsCanRead() = SoundCue.entries.forEach { cue ->
        val notes = CueSound.notes(cue)
        AudioSystem.getAudioInputStream(ByteArrayInputStream(CueSound.wav(notes))).use { sound ->
            assertEquals(1, sound.format.channels)
            assertEquals(16, sound.format.sampleSizeInBits)
            assertEquals(notes.sumOf { it.ms } / 1000.0, sound.frameLength / sound.format.sampleRate.toDouble(), 0.001)
        }
    }

    @Test fun aToneIsLoudAndHasItsPitch() {
        val bytes = CueSound.wav(listOf(Note(1000, 1000))).drop(44)
        val samples = bytes.chunked(2) { (lo, hi) -> (hi.toInt() shl 8) or (lo.toInt() and 0xFF) }
        assertTrue(samples.max() in 18_000..20_000)
        assertEquals(1000.0, samples.zipWithNext().count { (a, b) -> a < 0 && b >= 0 }.toDouble(), 2.0)
        assertEquals("starts and ends in silence", 0, samples.first() + samples.last())
    }

    private fun trip(id: String, at: Long, found: Boolean = false) = BookedTrip(id, at, "Бишкек → Ош", found)

    @Test fun anAlarmTheSystemHasShownIsNotRepeated() {
        val now = 1_000_000L
        val first = TripReminder.late(listOf(trip("a", now + 5)), emptySet(), emptySet(), now)
        assertEquals(listOf("a"), first.ahead.map { it.rideId })
        assertTrue(first.tell.isEmpty())
        val alarms = first.ahead.map(TripReminder::key).toSet()

        val later = TripReminder.late(listOf(trip("a", now + 5)), alarms, first.told, now + 10)
        assertTrue(later.ahead.isEmpty() && later.tell.isEmpty())
        val again = TripReminder.late(listOf(trip("a", now + 5)), emptySet(), later.told, now + 20)
        assertTrue("told once is enough", again.tell.isEmpty())
    }

    @Test fun aTripWhoseTimePassedWithoutAnAlarmIsToldOnce() {
        val plan = TripReminder.late(listOf(trip("a", 5), trip("b", 5, found = true)), emptySet(), emptySet(), 10)
        assertEquals(listOf("a"), plan.tell.map { it.rideId })
        assertTrue(TripReminder.late(listOf(trip("a", 5)), emptySet(), plan.told, 10).tell.isEmpty())
        assertEquals("a new time is a new notice", 1, TripReminder.late(listOf(trip("a", 6)), emptySet(), plan.told, 10).tell.size)
    }

    @Test fun theDriverIsRemindedHalfAnHourBeforeAndThePassengerAnHour() {
        assertEquals(3_600_000L - 1_800_000L, TripReminder.at(3_600_000L, passenger = false))
        assertEquals(0L, TripReminder.at(3_600_000L, passenger = true))
    }

    @Test fun theReportKeepsToOnePage() {
        val trips = List(40) {
            LocalTripEntity("t$it", "TAXI", "Комфорт", "Бишкек", "ул. Чуй, 1", "ул. Манаса, 2", 1.25, 7, 100, "Наличные", "COMPLETED",
                "Бакыт", "Toyota", "1234", 5, 10, false, "", 0L)
        }
        val page = TripsReport.page(LocalProfileEntity(displayName = "Айбек"), trips, now = 0L)
        val words = page.filterIsInstance<PageMark.Words>()
        assertTrue(words.all { it.y < TripsReport.HEIGHT })
        assertTrue(words.any { it.text == "Сводка: поездок — 15, дистанция — 18.8 км, итого — 1650 сом" })
        assertTrue(words.any { it.text == "Пассажир: Айбек" })
        val receipt = TripsReport.page(LocalProfileEntity(), trips, trips[3], now = 0L).filterIsInstance<PageMark.Words>()
        assertTrue(receipt.any { it.text == "ОФИЦИАЛЬНЫЙ ЭЛЕКТРОННЫЙ ЧЕК" } && receipt.any { it.text.endsWith("итого — 110 сом") })
    }
}
