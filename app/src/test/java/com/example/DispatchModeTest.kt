package com.example

import com.example.data.firebase.serverIsDispatching
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DispatchModeTest {
    @Test
    fun onlyARecentSignOfLifeCounts() {
        val now = 100_000_000L
        assertFalse(serverIsDispatching(null, now))
        assertTrue(serverIsDispatching(now - 5 * 60_000L, now))
        // A server that stopped (say, unpaid) sends the phones back to reading the city.
        assertFalse(serverIsDispatching(now - 20 * 60_000L, now))
    }
}
