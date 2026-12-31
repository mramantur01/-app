package com.example.util

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The steps of the driver's trip on their way to the server: arrived, started, finished, cancelled.
 * Without a connection the database keeps a step and sends it later by itself. So a step is sent once, a second tap only waits
 * for the same answer, and the work after the answer is done however late it comes.
 */
class DriverSteps(private val scope: CoroutineScope) {
    private val onTheirWay = mutableMapOf<String, Job>()

    fun waits(rideId: String, step: String): Boolean = onTheirWay["$rideId/$step"]?.isActive == true

    /** False: no answer within [limitMs], the step is still on its way. */
    suspend fun send(rideId: String, step: String, limitMs: Long = 15_000L, work: suspend () -> Unit): Boolean {
        val key = "$rideId/$step"
        val job = onTheirWay[key]?.takeIf { it.isActive } ?: scope.launch { work() }.also { onTheirWay[key] = it }
        return withTimeoutOrNull(limitMs) { job.join(); true } == true
    }
}
