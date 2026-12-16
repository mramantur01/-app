package com.example.util

/**
 * Points that raise a driver's priority: with more of them a new order shows up sooner.
 * The app itself holds the order back, so this is a head start, not a server-side queue.
 */
object DriverPriority {
    /** Optional document photos; the ids are those of the photos. */
    const val INSURANCE = "insurance"
    const val TAXI_LICENSE = "taxi_license"
    const val ACCEPTANCE = "acceptance"
    const val RATING = "rating"
    val DOCS = listOf(INSURANCE, TAXI_LICENSE)

    const val MIN_ACCEPTANCE = 80
    const val MIN_RATING = 4.9
    const val MIN_RATINGS = 5

    val POINTS: Map<String, Int> = linkedMapOf(INSURANCE to 15, TAXI_LICENSE to 15, ACCEPTANCE to 30, RATING to 9)
    val MAX = POINTS.values.sum()

    /** Which of the items this driver has now. */
    fun earned(sentDocs: Set<String>, acceptancePercent: Int?, ratings: List<Int>): Set<String> = buildSet {
        addAll(DOCS.filter { it in sentDocs })
        if (acceptancePercent != null && acceptancePercent >= MIN_ACCEPTANCE) add(ACCEPTANCE)
        if (ratings.size >= MIN_RATINGS && ratings.average() >= MIN_RATING) add(RATING)
    }

    fun points(earned: Set<String>): Int = earned.sumOf { POINTS[it] ?: 0 }

    /** How long a new order stays hidden: from 10 seconds with no points to none with all of them. */
    fun delayMs(points: Int): Long = (MAX - points.coerceIn(0, MAX)) * 10_000L / MAX
}
