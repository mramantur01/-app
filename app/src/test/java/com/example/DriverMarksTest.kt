package com.example

import com.example.data.model.DriverMarks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DriverMarksTest {
    @Test
    fun onlyRealDriverIdsGoIntoAnOrder() {
        val saved = setOf(DriverMarks.entry("uid1", " Азамат "), "Нурлан Т.")
        assertEquals(listOf("uid1"), DriverMarks.ids(saved))
        assertEquals("Азамат", DriverMarks.name(DriverMarks.find(saved, "uid1")!!))
        assertEquals("Нурлан Т.", DriverMarks.name("Нурлан Т."))
    }

    @Test
    fun othersWaitWhileTheFavouriteHasTheFirstTry() {
        val fav = listOf("uid1")
        assertTrue(DriverMarks.heldBack(fav, "uid2", createdAtMillis = 1_000, now = 11_000))
        assertFalse(DriverMarks.heldBack(fav, "uid1", createdAtMillis = 1_000, now = 11_000))
        assertFalse(DriverMarks.heldBack(fav, "uid2", createdAtMillis = 1_000, now = 40_000))
        assertFalse(DriverMarks.heldBack(emptyList(), "uid2", createdAtMillis = 1_000, now = 2_000))
    }
}
