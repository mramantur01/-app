package com.example

import com.example.util.Busy
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BusyTest {
    @Test fun aButtonWithNoAnswerComesBack() = runTest {
        Busy.launch(this, "stuck") { awaitCancellation() }
        runCurrent()
        assertTrue("stuck" in Busy)
        advanceTimeBy(Busy.LIMIT_MS + 1)
        runCurrent()
        assertFalse("stuck" in Busy)
    }
}
