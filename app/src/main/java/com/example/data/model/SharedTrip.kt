package com.example.data.model

import com.example.data.firebase.RideStatus
import com.example.data.firebase.SharedRide

/** One intercity car run made of several pre-orders: same direction, departures within an hour. */
object SharedTrip {
    const val SEATS = 7
    private const val WINDOW_MILLIS = 60 * 60_000L
    private const val SAME_PLACE_KM = 10.0

    private fun SharedRide.isIntercityPreorder() = serviceType == ServiceType.INTERCITY.name && scheduledAtMillis != null

    fun sameTrip(a: SharedRide, b: SharedRide): Boolean =
        a.isIntercityPreorder() && b.isIntercityPreorder() && a.city == b.city &&
            kotlin.math.abs(a.scheduledAtMillis!! - b.scheduledAtMillis!!) <= WINDOW_MILLIS &&
            KgGeoCatalog.straightKm(GeoPoint(a.dropoffLat, a.dropoffLng), GeoPoint(b.dropoffLat, b.dropoffLng)) <= SAME_PLACE_KM

    /** The driver's passengers of the run [anchor] belongs to, in pick-up order. Cancelled ones are gone. */
    fun members(mine: List<SharedRide>, anchor: SharedRide): List<SharedRide> =
        mine.filter { it.status != RideStatus.CANCELLED && it.status != RideStatus.SEARCHING && sameTrip(anchor, it) }
            .sortedWith(compareBy<SharedRide> { it.scheduledAtMillis ?: 0L }.thenBy { it.createdAtMillis })

    /** A run with two or more passengers that has set off and still has someone to carry. */
    fun running(mine: List<SharedRide>): SharedRide? = mine.firstOrNull { r ->
        r.isIntercityPreorder() && r.status in RideStatus.ACTIVE && members(mine, r).size >= 2
    }

    /** «Бишкек → Чолпон-Ата»: the towns, not the whole address. */
    fun title(r: SharedRide): String =
        r.city + " → " + (KgGeoCatalog.intercityRoutes.firstOrNull { it.fromCity == r.city && r.dropoffAddress.contains(it.toCity) }?.toCity ?: r.dropoffAddress.take(50))

    fun seatsTaken(members: List<SharedRide>): Int = members.sumOf { it.seats ?: 1 }

    fun freeSeats(members: List<SharedRide>, bookedInApp: Int = 0, seats: Int = SEATS): Int = (seats - seatsTaken(members) - bookedInApp).coerceAtLeast(0)

    /** Open pre-orders that fit into this run. */
    fun suggestions(open: List<SharedRide>, anchor: SharedRide, free: Int): List<SharedRide> =
        open.filter { it.status == RideStatus.SEARCHING && sameTrip(anchor, it) && (it.seats ?: 1) <= free }
}
