package com.example.util

/**
 * Points that raise a driver's priority: with more of them a new order shows up sooner.
 * The app itself holds the order back, so this is a head start, not a server-side queue.
 */
object DriverPriority {
    /** Optional document photos; the ids are those of the photos. */
    const val INSURANCE = "insurance"
    const val TAXI_LICENSE = "taxi_license"
    const val NO_CRIMINAL = "no_criminal"
    const val TECH_PASSPORT = "tech_passport"
    const val PHOTO_CHECK = "photo_check"
    const val ACCEPTANCE = "acceptance"
    const val FEW_CANCELS = "few_cancels"
    const val RATING = "rating"
    const val TRIPS = "trips"
    const val NEW_CAR = "new_car"
    val DOCS = listOf(INSURANCE, TAXI_LICENSE, NO_CRIMINAL, TECH_PASSPORT)

    const val MIN_ACCEPTANCE = 80
    const val MAX_CANCEL_PERCENT = 10
    /** Few cancellations only count after this many trips, or a new driver would get them for free. */
    const val MIN_TRIPS_FOR_CANCELS = 10
    const val MIN_RATING = 4.9
    const val MIN_RATINGS = 5
    const val MIN_TRIPS = 50
    /** A car is new enough if it is at most this many years old. */
    const val MAX_CAR_AGE = 10

    /** The year written in the car line ("Toyota Camry 2018, белый"), or 0 when there is none. */
    fun carYear(car: String): Int = Regex("\\b(19|20)\\d\\d\\b").findAll(car).lastOrNull()?.value?.toInt() ?: 0

    /** 100 points in total. */
    val POINTS: Map<String, Int> = linkedMapOf(
        PHOTO_CHECK to 15, INSURANCE to 10, TAXI_LICENSE to 10, NO_CRIMINAL to 10, TECH_PASSPORT to 5,
        NEW_CAR to 10, ACCEPTANCE to 15, FEW_CANCELS to 10, RATING to 10, TRIPS to 5
    )
    val MAX = POINTS.values.sum()

    /** Which of the items this driver has now. */
    fun earned(
        sentDocs: Set<String>,
        acceptancePercent: Int?,
        ratings: List<Int>,
        photoCheckPassed: Boolean,
        completedTrips: Int,
        cancelPercent: Int,
        carYear: Int,
        thisYear: Int
    ): Set<String> = buildSet {
        addAll(DOCS.filter { it in sentDocs })
        if (photoCheckPassed) add(PHOTO_CHECK)
        if (acceptancePercent != null && acceptancePercent >= MIN_ACCEPTANCE) add(ACCEPTANCE)
        if (completedTrips >= MIN_TRIPS_FOR_CANCELS && cancelPercent <= MAX_CANCEL_PERCENT) add(FEW_CANCELS)
        if (ratings.size >= MIN_RATINGS && ratings.average() >= MIN_RATING) add(RATING)
        if (completedTrips >= MIN_TRIPS) add(TRIPS)
        if (carYear > 0 && thisYear - carYear <= MAX_CAR_AGE) add(NEW_CAR)
    }

    fun points(earned: Set<String>): Int = earned.sumOf { POINTS[it] ?: 0 }

    /** How long a new order stays hidden: from 10 seconds with no points to none with all of them. */
    fun delayMs(points: Int): Long = (MAX - points.coerceIn(0, MAX)) * 10_000L / MAX
}
