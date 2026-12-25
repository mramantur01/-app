package com.example.data.model

/**
 * Drivers the passenger marked as favourite or blocked, kept on the phone as "uid|name".
 * An order carries only the uids: a blocked driver never gets it, a favourite sees it first.
 */
object DriverMarks {
    /** The database accepts at most this many in one order. */
    const val MAX = 20

    /** How long an order waits for a favourite driver before everyone sees it. */
    const val HEAD_START_MS = 30_000L

    fun entry(driverId: String, name: String): String = "$driverId|${name.trim()}"

    /** Empty for old demo entries that held only a name. */
    fun id(entry: String): String = entry.substringBefore('|', "")

    fun name(entry: String): String = entry.substringAfter('|')

    fun find(entries: Set<String>, driverId: String): String? = entries.firstOrNull { id(it) == driverId }

    fun ids(entries: Set<String>): List<String> = entries.map { id(it) }.filter { it.isNotEmpty() }.distinct().take(MAX)

    /** True while the order is kept for the favourite drivers and [myId] is not one of them. */
    fun heldBack(favorites: List<String>, myId: String?, createdAtMillis: Long, now: Long): Boolean =
        favorites.isNotEmpty() && myId !in favorites && createdAtMillis > 0 && now - createdAtMillis < HEAD_START_MS
}
