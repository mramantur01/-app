package com.example

import com.example.data.model.Announcement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnnouncementTest {
    private val now = 1_000_000_000_000L
    private fun news(id: String, audience: String, city: String = "", ago: Long = 1000) = Announcement(id, audience, city, id, now - ago)

    @Test
    fun parkNewsReachesOnlyThatParksDrivers() {
        val item = Announcement("park1", "park", "", "text", 1_000L, parkId = "p1")
        assertEquals(item, Announcement.pick(Announcement.forPark(listOf(item), "p1"), true, "Ош", 0, 2_000L))
        assertNull(Announcement.pick(Announcement.forPark(listOf(item), "p2"), true, "Ош", 0, 2_000L))
        assertNull(Announcement.pick(Announcement.forPark(listOf(item), ""), true, "Ош", 0, 2_000L))
        assertNull(Announcement.pick(Announcement.forPark(listOf(item), "p1"), false, "Ош", 0, 2_000L))
    }

    @Test
    fun readerGetsOnlyOwnAudienceAndCity() {
        val list = listOf(news("p", "passengers"), news("osh", "drivers", "Ош"), news("d", "drivers", ago = 5000))
        assertEquals("d", Announcement.pick(list, true, "Бишкек", 0, now)?.id)
        assertEquals("osh", Announcement.pick(list, true, "Ош", 0, now)?.id)
        assertEquals("p", Announcement.pick(list, false, "Бишкек", 0, now)?.id)
    }

    @Test
    fun closedAndOldNewsStayHidden() {
        val item = news("a", "all")
        assertNull(Announcement.pick(listOf(item), false, "Бишкек", item.createdAtMillis, now))
        assertNull(Announcement.pick(listOf(news("old", "all", ago = Announcement.FRESH_MILLIS + 1)), false, "Бишкек", 0, now))
    }
}
