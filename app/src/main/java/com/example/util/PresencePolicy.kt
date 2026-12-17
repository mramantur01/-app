package com.example.util

/**
 * When a position is worth paying for: every database write costs money, so a car reports only when
 * it has really moved, and otherwise just often enough not to drop off the map (stale after 3 minutes).
 */
object PresencePolicy {
    /** [movedM] is null before the first report. */
    fun shouldPublish(movedM: Double?, sinceMs: Long, busy: Boolean, busyChanged: Boolean): Boolean = when {
        movedM == null || busyChanged -> true
        sinceMs >= 120_000 -> true
        // A car with an order is hidden from passengers, and its own passenger follows it on the ride itself.
        busy -> false
        else -> movedM > 150.0 && sinceMs >= 30_000
    }

    /** The position on an active ride, watched by its passenger. */
    fun shouldShareOnRide(movedM: Double?, sinceMs: Long): Boolean = movedM == null || movedM > 30.0 || sinceMs >= 60_000
}
