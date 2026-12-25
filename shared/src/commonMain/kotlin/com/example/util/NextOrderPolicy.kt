package com.example.util

/** When a driver with a passenger may be offered the order that starts near the drop-off. */
object NextOrderPolicy {
    const val NEAR_MIN = 10

    /** Only the time left counts, jams included. Unknown time (no GPS yet) offers nothing. */
    fun ready(remainingMin: Int?): Boolean = remainingMin != null && remainingMin <= NEAR_MIN
}
