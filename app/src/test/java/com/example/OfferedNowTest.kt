package com.example

import com.example.data.firebase.offeredNow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfferedNowTest {
    private val first = listOf("a")
    private val next = listOf("b")

    @Test
    fun wavesOpenInTurn() {
        assertTrue(offeredNow(first, next, "a", 0, true))
        assertFalse(offeredNow(first, next, "b", 19_000, true))
        assertTrue(offeredNow(first, next, "b", 20_000, true))
        assertFalse(offeredNow(first, next, "c", 39_000, true))
        assertTrue(offeredNow(first, next, "c", 40_000, true))
    }

    @Test
    fun withoutServerEveryoneSeesAtOnce() {
        assertTrue(offeredNow(emptyList(), emptyList(), "c", 0, false))
        assertFalse(offeredNow(emptyList(), emptyList(), "c", 0, true))
        assertTrue(offeredNow(emptyList(), emptyList(), "c", 5_000, true))
    }
}
