package com.example.util

/**
 * Optional documents raise a driver's priority: with a higher one a new order shows up sooner.
 * The app itself holds the order back, so this is a head start, not a server-side queue.
 */
object DriverPriority {
    /** Document photo ids that give +1 each. */
    val DOCS = listOf("insurance", "taxi_license")

    fun level(sentDocs: Set<String>): Int = DOCS.count { it in sentDocs }

    /** How long a new order stays hidden from a driver of this level. */
    fun delayMs(level: Int): Long = (DOCS.size - level.coerceIn(0, DOCS.size)) * 5_000L
}
