package com.example

import com.example.data.firebase.failureArea
import org.junit.Assert.assertEquals
import org.junit.Test

class FailureAreaTest {
    @Test
    fun reportNamesKeepNoIds() {
        assertEquals("rides", failureArea("rides/abc123"))
        assertEquals("users/trips", failureArea("users/uid42/trips/t1"))
        assertEquals("unknown", failureArea(null))
    }
}
