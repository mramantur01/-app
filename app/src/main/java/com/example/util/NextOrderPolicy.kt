package com.example.util

/** When a driver with a passenger may be offered the order that starts near the drop-off. */
object NextOrderPolicy {
    const val NEAR_KM = 2.0
    const val NEAR_MIN = 10

    /** Unknown distance and time (no GPS yet) offer nothing. */
    fun ready(remainingKm: Double?, remainingMin: Int?): Boolean =
        (remainingKm != null && remainingKm <= NEAR_KM) || (remainingMin != null && remainingMin <= NEAR_MIN)
}
