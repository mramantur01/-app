package com.example.util

import java.util.Calendar

/**
 * Driver levels: points for the month's completed trips. A level earned this month or last month is
 * held, so it does not drop on the first day of a new month.
 */
object DriverLevels {
    const val TRIP_POINTS = 10
    const val FIVE_STAR_POINTS = 5

    /** Points needed in a month for each level: newcomer, master, pro, expert. */
    val NEEDED = listOf(0, 300, 600, 900)

    /** Seconds of head start on a new order that each level adds on top of the priority points. */
    const val SECONDS_PER_LEVEL = 2

    /** One completed trip: when it was and the passenger's mark, if any. */
    data class Trip(val atMillis: Long, val stars: Int?)

    private fun month(millis: Long): Int = Calendar.getInstance().run {
        timeInMillis = millis
        get(Calendar.YEAR) * 12 + get(Calendar.MONTH)
    }

    fun tripPoints(trip: Trip): Int = TRIP_POINTS + if (trip.stars == 5) FIVE_STAR_POINTS else 0

    /** Points of the month that is [monthsAgo] months before [now]. */
    fun monthPoints(trips: List<Trip>, now: Long, monthsAgo: Int = 0): Int {
        val wanted = month(now) - monthsAgo
        return trips.filter { month(it.atMillis) == wanted }.sumOf { tripPoints(it) }
    }

    fun levelFor(points: Int): Int = NEEDED.indexOfLast { points >= it }.coerceAtLeast(0)

    fun level(trips: List<Trip>, now: Long): Int = maxOf(levelFor(monthPoints(trips, now)), levelFor(monthPoints(trips, now, 1)))

    fun headStartMs(level: Int): Long = level * SECONDS_PER_LEVEL * 1000L
}
