package com.example.data.firebase

import com.example.util.nowMillis

/** Statuses of a shared ride, same strings as in firestore.rules. */
object RideStatus {
    const val SEARCHING = "SEARCHING"
    const val ASSIGNED = "ASSIGNED"
    const val ARRIVED = "ARRIVED"
    const val IN_PROGRESS = "IN_PROGRESS"
    const val COMPLETED = "COMPLETED"
    const val CANCELLED = "CANCELLED"
    /** Intercity pre-order taken by a driver; the trip starts later (BOOKED -> ASSIGNED). */
    const val BOOKED = "BOOKED"

    val ACTIVE = setOf(SEARCHING, ASSIGNED, ARRIVED, IN_PROGRESS)
}

/** One order in the shared `rides` collection, seen by the passenger, the driver and dispatchers. */
data class SharedRide(
    val id: String,
    val passengerId: String,
    val passengerName: String,
    val passengerPhone: String = "",
    /** The dispatcher gave this order to the driver. */
    val assignedByDispatcher: Boolean = false,
    val status: String,
    val driverId: String?,
    val driverName: String?,
    val driverCar: String?,
    val driverPlate: String?,
    /** Phone number for a direct MBank / O!Деньги transfer to the driver. */
    val driverPayPhone: String?,
    val serviceType: String,
    val city: String,
    val pickupAddress: String,
    val dropoffAddress: String,
    val pickupLat: Double,
    val pickupLng: Double,
    val dropoffLat: Double,
    val dropoffLng: Double,
    val priceSom: Int,
    val comment: String?,
    val driverLat: Double?,
    val driverLng: Double?,
    val createdAtMillis: Long = 0L,
    /** Stars the passenger gave the driver (1..5), null if not rated. */
    val driverRating: Int? = null,
    /** Stars the driver gave the passenger (1..5). */
    val passengerRating: Int? = null,
    /** Driver's average rating at the moment of accepting. */
    val driverRatingAvg: Double? = null,
    val cancelReason: String? = null,
    /** Departure time of an intercity pre-order, null for "right now" orders. */
    val scheduledAtMillis: Long? = null,
    val seats: Int? = null,
    /** Seats taken in the driver's car on this trip (all passengers): the driver app writes it. */
    val carSeatsTaken: Int? = null,
    /** Passenger seats in the driver's car. */
    val carSeatsTotal: Int? = null,
    val tariffId: String? = null,
    val tariffName: String? = null,
    /** "CASH" = cash or QR / transfer to the driver, "CARD" = card linked in the app. */
    val paymentMethod: String = "CASH",
    /** Paid by card to the service. Written only by the server after the bank confirms. */
    val paidOnline: Boolean = false,
    val passengerRatingAvg: Double? = null,
    val passengerTrips: Int? = null,
    val driverTrips: Int? = null,
    /** Passenger's pending/answered route change during the trip. */
    val routeRequest: com.example.data.model.RouteRequest? = null,
    /** Stop on the way, set when the driver accepted a route change. */
    val stopAddress: String? = null,
    /** Compliments (or complaints) the passenger chose with the rating. */
    val driverTags: List<String> = emptyList(),
    /** What the driver ticked about the passenger. */
    val passengerRatingReasons: List<String> = emptyList(),
    /** Driver is deaf or hard of hearing: write in chat instead of calling. */
    val driverDeaf: Boolean = false,
    /** Paid waiting at the pickup, already included in priceSom. */
    val waitingFeeSom: Int = 0,
    /** When each step happened; null for orders made before 3.21. */
    val acceptedAtMillis: Long? = null,
    val arrivedAtMillis: Long? = null,
    val startedAtMillis: Long? = null,
    val completedAtMillis: Long? = null,
    val cancelledAtMillis: Long? = null,
    val tipSom: Int = 0,
    /** Driver uids the passenger does not want, and the ones who see the order first. */
    val blockedDrivers: List<String> = emptyList(),
    val favoriteDrivers: List<String> = emptyList(),
    /** The driver the server is offering this order to right now. */
    val offeredTo: List<String> = emptyList()
) {
    val isActive: Boolean get() = status in RideStatus.ACTIVE

    /** A pre-order that leaves more than 30 minutes from now (not for the "now" order feed). */
    val isFuturePreorder: Boolean
        get() = scheduledAtMillis != null && scheduledAtMillis > nowMillis() + 30 * 60_000L

    /** Nobody took it and its time passed over an hour ago: drivers no longer see it. */
    val isExpired: Boolean
        get() = status == RideStatus.SEARCHING && scheduledAtMillis != null && scheduledAtMillis < nowMillis() - 60 * 60_000L

    companion object {
        fun from(snap: Doc): SharedRide? {
            if (!snap.exists()) return null
            return SharedRide(
                id = snap.id,
                passengerId = snap.getString("passengerId") ?: return null,
                passengerName = snap.getString("passengerName") ?: "Пассажир",
                passengerPhone = snap.getString("passengerPhone").orEmpty(),
                assignedByDispatcher = !snap.getString("assignedBy").isNullOrEmpty(),
                status = snap.getString("status") ?: return null,
                driverId = snap.getString("driverId"),
                driverName = snap.getString("driverName"),
                driverCar = snap.getString("driverCar"),
                driverPlate = snap.getString("driverPlate"),
                driverPayPhone = snap.getString("driverPayPhone"),
                serviceType = snap.getString("serviceType") ?: "TAXI",
                city = snap.getString("city") ?: "",
                pickupAddress = com.example.util.withoutPlusCode(snap.getString("pickupAddress") ?: ""),
                dropoffAddress = com.example.util.withoutPlusCode(snap.getString("dropoffAddress") ?: ""),
                pickupLat = snap.getDouble("pickupLat") ?: 0.0,
                pickupLng = snap.getDouble("pickupLng") ?: 0.0,
                dropoffLat = snap.getDouble("dropoffLat") ?: 0.0,
                dropoffLng = snap.getDouble("dropoffLng") ?: 0.0,
                priceSom = snap.getLong("priceSom")?.toInt() ?: 0,
                comment = snap.getString("comment"),
                driverLat = snap.getDouble("driverLat"),
                driverLng = snap.getDouble("driverLng"),
                createdAtMillis = snap.getMillis("createdAt") ?: 0L,
                driverRating = snap.getLong("driverRating")?.toInt(),
                passengerRating = snap.getLong("passengerRating")?.toInt(),
                driverRatingAvg = snap.getDouble("driverRatingAvg"),
                cancelReason = snap.getString("cancelReason"),
                scheduledAtMillis = snap.getMillis("scheduledAt"),
                seats = snap.getLong("seats")?.toInt(),
                carSeatsTaken = snap.getLong("carSeatsTaken")?.toInt(),
                carSeatsTotal = snap.getLong("carSeatsTotal")?.toInt(),
                tariffId = snap.getString("tariffId"),
                tariffName = snap.getString("tariffName"),
                paymentMethod = snap.getString("paymentMethod") ?: "CASH",
                paidOnline = snap.getBoolean("paidOnline") == true,
                passengerRatingAvg = snap.getDouble("passengerRatingAvg"),
                passengerTrips = snap.getLong("passengerTrips")?.toInt(),
                driverTrips = snap.getLong("driverTrips")?.toInt(),
                routeRequest = com.example.data.model.RouteRequest.from(snap.get("routeRequest") as? Map<*, *>),
                stopAddress = snap.getString("stopAddress"),
                driverTags = (snap.get("driverTags") as? List<*>).orEmpty().filterIsInstance<String>(),
                passengerRatingReasons = (snap.get("passengerRatingReasons") as? List<*>).orEmpty().filterIsInstance<String>(),
                driverDeaf = snap.getBoolean("driverDeaf") == true,
                waitingFeeSom = snap.getLong("waitingFeeSom")?.toInt() ?: 0,
                acceptedAtMillis = snap.getMillis("acceptedAt"),
                arrivedAtMillis = snap.getMillis("arrivedAt"),
                startedAtMillis = snap.getMillis("startedAt"),
                completedAtMillis = snap.getMillis("completedAt"),
                cancelledAtMillis = snap.getMillis("cancelledAt"),
                tipSom = snap.getLong("tipSom")?.toInt() ?: 0,
                blockedDrivers = (snap.get("blockedDrivers") as? List<*>).orEmpty().filterIsInstance<String>(),
                favoriteDrivers = (snap.get("favoriteDrivers") as? List<*>).orEmpty().filterIsInstance<String>(),
                offeredTo = (snap.get("offeredTo") as? List<*>).orEmpty().filterIsInstance<String>()
            )
        }
    }
}

/** The server says it is dispatching when it has spoken lately; a phone clock may be a few minutes off. */
fun serverIsDispatching(seenAtMillis: Long?, now: Long): Boolean =
    seenAtMillis != null && kotlin.math.abs(now - seenAtMillis) < 15 * 60_000L

/**
 * The town an order belongs to is the town of its pickup, not of the person ordering:
 * someone in Kant may call a car for a relative in Bishkek.
 */
fun orderCity(lat: Double, lng: Double, ordererCity: String): String {
    val here = com.example.data.model.KgSettlements.nearest(com.example.data.model.GeoPoint(lat, lng)) ?: return ordererCity
    return com.example.data.model.KgSettlements.cityFor(here).name
}

/** The phone in the «Для: имя телефон» note of an order made for someone else; null when none was given. */
fun recipientPhone(comment: String?): String? {
    val note = comment?.split(" • ")?.firstOrNull { it.startsWith("Для: ") } ?: return null
    val phone = Regex("""(?<![0-9])(\+[0-9]|996|0)[0-9 ()-]*$""").find(note.trim())?.value?.filter { it.isDigit() || it == '+' } ?: return null
    return phone.takeIf { it.count(Char::isDigit) >= 9 }
}
