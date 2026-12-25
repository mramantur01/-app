package com.example.data.model

/** A message the owner sends from the panel: announcements/{id}. */
data class Announcement(
    val id: String,
    /** "drivers", "passengers", "all", or "park": from a taxi park to its own drivers. */
    val audience: String,
    /** City name, or empty for every city. */
    val city: String,
    val text: String,
    val createdAtMillis: Long,
    val parkId: String = ""
) {
    companion object {
        /** Old news is not shown to someone who installs or opens the app much later. */
        const val FRESH_MILLIS = 7 * 24 * 60 * 60 * 1000L

        /** Drops the messages of other taxi parks; [myPark] is empty for a driver without one. */
        fun forPark(list: List<Announcement>, myPark: String): List<Announcement> =
            list.filter { it.audience != "park" || (myPark.isNotEmpty() && it.parkId == myPark) }

        /** The newest message for this reader that is still fresh and not closed yet. */
        fun pick(list: List<Announcement>, isDriver: Boolean, city: String, seenMillis: Long, now: Long): Announcement? {
            val mine = if (isDriver) "drivers" else "passengers"
            return list
                .filter { it.audience == mine || it.audience == "all" || (isDriver && it.audience == "park") }
                .filter { it.city.isEmpty() || it.city == city }
                .filter { it.createdAtMillis > seenMillis && now - it.createdAtMillis < FRESH_MILLIS }
                .maxByOrNull { it.createdAtMillis }
        }
    }
}
