package com.example

import com.example.util.DriverSteps
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A step of the driver's trip made without a connection reaches the page late, once, and never blocks the trip. */
class DriverStepsTest {
    @Test fun lateAnswerStillMovesThePageOnce() = runTest {
        val steps = DriverSteps(backgroundScope); val server = CompletableDeferred<Unit>(); var sent = 0; var moved = 0
        suspend fun tap() = steps.send("ride", "ARRIVED") { sent++; server.await(); moved++ }

        assertFalse("no answer yet", tap())
        assertTrue(steps.waits("ride", "ARRIVED"))
        val again = async { tap() }
        advanceTimeBy(5_000); assertEquals("a second tap must not send it twice", 1, sent)
        server.complete(Unit); runCurrent()
        assertTrue(again.await()); assertEquals(1, moved); assertFalse(steps.waits("ride", "ARRIVED"))
    }

    @Test fun cancelDoesNotWaitForTheStepBefore() = runTest {
        val steps = DriverSteps(backgroundScope); val server = CompletableDeferred<Unit>(); val done = mutableListOf<String>()
        assertFalse(steps.send("ride", "ARRIVED") { server.await(); done += "arrived" })
        assertTrue(steps.send("ride", "CANCELLED") { done += "cancelled" })
        assertEquals(listOf("cancelled"), done)
    }

    @Test fun answeredStepCanBeSentAgain() = runTest {
        val steps = DriverSteps(backgroundScope); var sent = 0
        repeat(2) { assertTrue(steps.send("ride", "COMPLETED") { sent++ }) }
        assertEquals("after a refusal the driver tries again", 2, sent)
    }
}
