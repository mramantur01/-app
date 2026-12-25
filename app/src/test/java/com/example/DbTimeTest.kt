package com.example

import com.example.data.db.DbTime
import com.example.data.db.fromNative
import com.example.data.db.toNative
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Test

/** A time read from one document and written to another must stay exactly the same (the park copy rule compares them). */
class DbTimeTest {
    @Test
    fun timestampSurvivesTheTripExactly() {
        for (t in listOf(Timestamp(1_766_700_000, 123_456_789), Timestamp(0, 0), Timestamp(-5, 999_999_999))) {
            assertEquals(t, toNative(fromNative(t)))
            assertEquals(mapOf("a" to listOf(t)), toNative(fromNative(mapOf("a" to listOf(t)))))
        }
    }

    @Test
    fun millisMatchTheAndroidReading() {
        for (ms in listOf(0L, 1L, 999L, 1000L, 1_766_700_123_456L, -1L, -1001L)) {
            assertEquals(ms, DbTime.ofMillis(ms).millis)
            val t = toNative(DbTime.ofMillis(ms)) as Timestamp
            assertEquals(ms, t.toDate().time)
        }
        assertEquals(1_766_700_000_123L, DbTime(1_766_700_000, 123_456_789).millis)
    }
}
