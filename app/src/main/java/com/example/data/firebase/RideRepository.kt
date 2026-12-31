package com.example.data.firebase

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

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
        get() = scheduledAtMillis != null && scheduledAtMillis > System.currentTimeMillis() + 30 * 60_000L

    /** Nobody took it and its time passed over an hour ago: drivers no longer see it. */
    val isExpired: Boolean
        get() = status == RideStatus.SEARCHING && scheduledAtMillis != null && scheduledAtMillis < System.currentTimeMillis() - 60 * 60_000L

    companion object {
        fun from(snap: DocumentSnapshot): SharedRide? {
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
                pickupAddress = com.example.util.LocationAndVoiceHelper.withoutPlusCode(snap.getString("pickupAddress") ?: ""),
                dropoffAddress = com.example.util.LocationAndVoiceHelper.withoutPlusCode(snap.getString("dropoffAddress") ?: ""),
                pickupLat = snap.getDouble("pickupLat") ?: 0.0,
                pickupLng = snap.getDouble("pickupLng") ?: 0.0,
                dropoffLat = snap.getDouble("dropoffLat") ?: 0.0,
                dropoffLng = snap.getDouble("dropoffLng") ?: 0.0,
                priceSom = snap.getLong("priceSom")?.toInt() ?: 0,
                comment = snap.getString("comment"),
                driverLat = snap.getDouble("driverLat"),
                driverLng = snap.getDouble("driverLng"),
                createdAtMillis = snap.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
                driverRating = snap.getLong("driverRating")?.toInt(),
                passengerRating = snap.getLong("passengerRating")?.toInt(),
                driverRatingAvg = snap.getDouble("driverRatingAvg"),
                cancelReason = snap.getString("cancelReason"),
                scheduledAtMillis = snap.getTimestamp("scheduledAt")?.toDate()?.time,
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
                acceptedAtMillis = snap.getTimestamp("acceptedAt")?.toDate()?.time,
                arrivedAtMillis = snap.getTimestamp("arrivedAt")?.toDate()?.time,
                startedAtMillis = snap.getTimestamp("startedAt")?.toDate()?.time,
                completedAtMillis = snap.getTimestamp("completedAt")?.toDate()?.time,
                cancelledAtMillis = snap.getTimestamp("cancelledAt")?.toDate()?.time,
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

/**
 * Real ride orders through Firestore. Every write here matches a rule in firestore.rules:
 * a passenger creates and cancels, a driver (role "driver") accepts and moves the trip forward.
 */
class RideRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val rides get() = db.collection("rides")

    val currentUid: String? get() = auth.currentUser?.uid

    /** The id of an order before it is sent: a cancel can then follow it even while it is still on its way. */
    fun newRideId(): String = rides.document().id

    /** Creates an order. Returns its id. Only cash payment is allowed by the rules for now. */
    suspend fun createRide(
        passengerName: String,
        serviceType: String,
        city: String,
        pickupAddress: String,
        dropoffAddress: String,
        pickupLat: Double,
        pickupLng: Double,
        dropoffLat: Double,
        dropoffLng: Double,
        priceSom: Int,
        comment: String?,
        passengerPhone: String = "",
        scheduledAtMillis: Long? = null,
        seats: Int? = null,
        tariffId: String? = null,
        tariffName: String? = null,
        paymentMethod: String = "CASH",
        passengerRatingAvg: Double? = null,
        passengerTrips: Int = 0,
        blockedDrivers: List<String> = emptyList(),
        favoriteDrivers: List<String> = emptyList(),
        rideId: String = newRideId()
    ): Result<String> {
        val uid = currentUid ?: return Result.failure(IllegalStateException("Войдите в аккаунт, чтобы заказать"))
        val doc = rides.document(rideId)
        val payload = hashMapOf<String, Any?>(
            "passengerId" to uid,
            "passengerName" to passengerName.ifBlank { "Пассажир" }.take(80),
            "status" to RideStatus.SEARCHING,
            "driverId" to null,
            "serviceType" to when (serviceType) { "INTERCITY" -> "INTERCITY"; "FOOD" -> "FOOD"; else -> "TAXI" },
            "city" to orderCity(pickupLat, pickupLng, city).ifBlank { "Бишкек" }.take(50),
            "pickupAddress" to pickupAddress.ifBlank { "Точка на карте" }.take(200),
            "dropoffAddress" to dropoffAddress.ifBlank { "Точка на карте" }.take(200),
            "pickupLat" to pickupLat,
            "pickupLng" to pickupLng,
            "dropoffLat" to dropoffLat,
            "dropoffLng" to dropoffLng,
            "priceSom" to priceSom.coerceIn(1, 100000),
            "paymentMethod" to if (paymentMethod == "CARD") "CARD" else "CASH",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        // A food order lists every venue and ends with the PIN, so it may be long; cutting it would lose the PIN and the venues.
        if (!comment.isNullOrBlank()) payload["comment"] = comment.take(2000)
        if (passengerPhone.isNotBlank()) payload["passengerPhone"] = passengerPhone.take(20)
        if (scheduledAtMillis != null) {
            payload["scheduledAt"] = com.google.firebase.Timestamp(java.util.Date(scheduledAtMillis))
        }
        if (seats != null) payload["seats"] = seats.coerceIn(1, 7)
        if (!tariffId.isNullOrBlank()) payload["tariffId"] = tariffId.take(30)
        payload["passengerTrips"] = passengerTrips.coerceIn(0, 100000)
        if (passengerRatingAvg != null) payload["passengerRatingAvg"] = passengerRatingAvg.coerceIn(0.0, 5.0)
        if (!tariffName.isNullOrBlank()) payload["tariffName"] = tariffName.take(30)
        if (blockedDrivers.isNotEmpty()) payload["blockedDrivers"] = blockedDrivers.take(com.example.data.model.DriverMarks.MAX)
        if (favoriteDrivers.isNotEmpty()) payload["favoriteDrivers"] = favoriteDrivers.take(com.example.data.model.DriverMarks.MAX)
        return runWrite(OperationType.CREATE, "rides/${doc.id}") {
            doc.set(payload).await()
            doc.id
        }
    }

    /** Live updates of one ride (for the passenger and the assigned driver). */
    fun observeRide(rideId: String): Flow<SharedRide?> =
        rides.document(rideId).snapshots()
            .map { SharedRide.from(it) }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.GET, "rides/$rideId")
                emit(null)
            }

    /**
     * Open orders for this driver. While the server dispatches, the phone reads only the orders offered to it
     * (and the pre-orders of the city), so thousands of drivers do not all read every order.
     * Without the server it reads the newest orders of the city, as before.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun observeOpenRides(city: String): Flow<List<SharedRide>> {
        val uid = currentUid ?: return emptyFlow()
        return flow {
            while (true) {
                emit(serverDispatches())
                delay(5 * 60_000L)
            }
        }.distinctUntilChanged().flatMapLatest { dispatched ->
            if (!dispatched) openList(cityOrders(city), "rides?status=SEARCHING&city=$city")
            else combine(
                openList(rides.whereEqualTo("status", RideStatus.SEARCHING).whereArrayContains("offeredTo", uid).limit(30), "rides?status=SEARCHING&offeredTo"),
                openList(cityPreorders(city), "rides?status=SEARCHING&preorders")
            ) { offered, preorders -> (offered + preorders).distinctBy { it.id }.sortedByDescending { it.createdAtMillis } }
        }
    }

    private suspend fun serverDispatches(): Boolean = runCatching {
        val doc = db.collection("config").document("dispatch").get().await()
        serverIsDispatching(doc.getTimestamp("seenAt")?.toDate()?.time, System.currentTimeMillis())
    }.getOrDefault(false)

    private fun cityOrders(city: String) = rides
        .whereEqualTo("status", RideStatus.SEARCHING)
        .whereEqualTo("city", city)
        .orderBy("createdAt", Query.Direction.DESCENDING)
        .limit(30)

    private fun cityPreorders(city: String) = rides
        .whereEqualTo("status", RideStatus.SEARCHING)
        .whereEqualTo("city", city)
        .whereGreaterThan("scheduledAt", com.google.firebase.Timestamp(java.util.Date(System.currentTimeMillis() - 60 * 60_000L)))
        .orderBy("scheduledAt")
        .limit(30)

    /** Driver: open intercity pre-orders of every city (newest first; filtered on the phone, no extra index needed). */
    fun observeOpenIntercityOrders(): Flow<List<SharedRide>> {
        if (currentUid == null) return emptyFlow()
        val q = rides.whereEqualTo("status", RideStatus.SEARCHING).orderBy("createdAt", Query.Direction.DESCENDING).limit(100)
        return openList(q, "rides?status=SEARCHING&intercity").map { list ->
            val from = System.currentTimeMillis() - 60 * 60_000L
            list.filter { it.serviceType == "INTERCITY" && (it.scheduledAtMillis ?: 0L) > from }.sortedBy { it.scheduledAtMillis }
        }
    }

    private fun openList(query: Query, label: String): Flow<List<SharedRide>> = query.snapshots()
        // A driver the passenger blocked never sees the order.
        .map { qs -> qs.documents.mapNotNull { SharedRide.from(it) }.filter { currentUid !in it.blockedDrivers } }
        .catch { e ->
            if (e is CancellationException) throw e
            handleFirestoreError(e, OperationType.LIST, label)
            emit(emptyList())
        }

    /** One-time read of open pre-orders in a city (for the background alert check). */
    suspend fun fetchOpenPreorders(city: String): List<SharedRide> {
        if (currentUid == null) return emptyList()
        // The narrow query needs its index; until that is published, the newest orders of the city.
        val found = runCatching { cityPreorders(city).get().await() }.getOrElse { cityOrders(city).get().await() }
        return found.documents
            .mapNotNull { SharedRide.from(it) }
            .filter { it.scheduledAtMillis != null && currentUid !in it.blockedDrivers }
    }

    /** All active rides (searching or on the way), newest first — the dispatcher's board. */
    fun observeActiveRides(): Flow<List<SharedRide>> {
        if (currentUid == null) return emptyFlow()
        return rides
            .whereIn("status", (RideStatus.ACTIVE + RideStatus.BOOKED).toList())
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(100)
            .snapshots()
            .map { qs -> qs.documents.mapNotNull { SharedRide.from(it) } }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, "rides?status in ACTIVE")
                emit(emptyList())
            }
    }

    /** My last rides (as passenger or as driver), newest first — for history and earnings. */
    fun observeMyRides(asDriver: Boolean, limit: Long = 100): Flow<List<SharedRide>> {
        val uid = currentUid ?: return emptyFlow()
        val field = if (asDriver) "driverId" else "passengerId"
        return rides
            .whereEqualTo(field, uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit)
            .snapshots()
            .map { qs -> qs.documents.mapNotNull { SharedRide.from(it) } }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, "rides?$field=me")
                emit(emptyList())
            }
    }

    /** One read of my orders, for the background news check. */
    suspend fun fetchMyRides(asDriver: Boolean): List<SharedRide> {
        val me = currentUid ?: return emptyList()
        return rides.whereEqualTo(if (asDriver) "driverId" else "passengerId", me)
            .orderBy("createdAt", Query.Direction.DESCENDING).limit(30).get().await()
            .documents.mapNotNull { SharedRide.from(it) }
    }

    suspend fun cancelAsPassenger(rideId: String, reason: String? = null): Result<Unit> =
        run {
            val data = mutableMapOf<String, Any>("status" to RideStatus.CANCELLED, "updatedAt" to FieldValue.serverTimestamp())
            if (!reason.isNullOrBlank()) data["cancelReason"] = reason.take(100)
            updateStamped(rideId, data, "cancelledAt")
        }

    /** No driver yet: the passenger offers more (rules allow a higher price, at most double). */
    suspend fun raisePrice(rideId: String, priceSom: Int): Result<Unit> =
        runWrite(OperationType.UPDATE, "rides/$rideId") {
            rides.document(rideId).update(mapOf("priceSom" to priceSom, "updatedAt" to FieldValue.serverTimestamp())).await()
        }

    /** Passenger rates the driver once after a completed ride. */
    suspend fun rateDriver(rideId: String, stars: Int, tipSom: Int, tags: List<String> = emptyList()): Result<Unit> =
        runWrite(OperationType.UPDATE, "rides/$rideId") {
            val data = mutableMapOf<String, Any>(
                "driverRating" to stars.coerceIn(1, 5),
                "tipSom" to tipSom.coerceIn(0, 100000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (tags.isNotEmpty()) data["driverTags"] = tags.take(6).map { it.take(40) }
            rides.document(rideId).update(data).await()
        }

    /** Driver rates the passenger once after a completed ride. */
    /** The driver's own list of passengers: not wanted again, and favorites. Only the driver can read it. */
    suspend fun loadDriverMarks(): Pair<List<String>, List<String>>? {
        val uid = currentUid ?: return null
        return runCatching {
            val d = db.collection("driver_marks").document(uid).get().await()
            fun list(k: String) = (d.get(k) as? List<*>).orEmpty().filterIsInstance<String>()
            list("blocked") to list("favorites")
        }.getOrNull()
    }

    suspend fun saveDriverMarks(blocked: Collection<String>, favorites: Collection<String>) {
        val uid = currentUid ?: return
        runCatching {
            db.collection("driver_marks").document(uid).set(
                mapOf("blocked" to blocked.toList().takeLast(200), "favorites" to favorites.toList().takeLast(200), "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }
    }

    suspend fun ratePassenger(rideId: String, stars: Int, reasons: List<String> = emptyList()): Result<Unit> =
        runWrite(OperationType.UPDATE, "rides/$rideId") {
            val data = mutableMapOf<String, Any>("passengerRating" to stars.coerceIn(1, 5), "updatedAt" to FieldValue.serverTimestamp())
            if (reasons.isNotEmpty()) data["passengerRatingReasons"] = reasons.take(6).map { it.take(40) }
            try {
                rides.document(rideId).update(data).await()
            } catch (e: com.google.firebase.firestore.FirebaseFirestoreException) {
                // Old rules do not know the reasons: save at least the mark.
                if (e.code != com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED || "passengerRatingReasons" !in data) throw e
                rides.document(rideId).update(data - "passengerRatingReasons").await()
            }
        }

    /**
     * A driver takes an open order. Runs in a transaction so two drivers can't take the same order:
     * the second one gets "Заказ уже принят другим водителем".
     */
    suspend fun acceptAsDriver(
        rideId: String,
        driverName: String,
        driverCar: String,
        driverPlate: String,
        driverPayPhone: String = "",
        driverRatingAvg: Double? = null,
        driverTrips: Int = 0,
        driverDeaf: Boolean = false
    ): Result<Unit> {
        val uid = currentUid ?: return Result.failure(IllegalStateException("Войдите в аккаунт"))
        val ref = rides.document(rideId)
        suspend fun take(withTime: Boolean) = runWrite(OperationType.UPDATE, "rides/$rideId") {
            db.runTransaction { tx ->
                val snap = tx.get(ref)
                if (snap.getString("status") != RideStatus.SEARCHING || snap.getString("driverId") != null) {
                    throw IllegalStateException("Заказ уже принят другим водителем")
                }
                tx.update(
                    ref,
                    listOfNotNull(
                        ("acceptedAt" to FieldValue.serverTimestamp()).takeIf { withTime },
                        "status" to RideStatus.ASSIGNED,
                        "driverId" to uid,
                        "driverName" to driverName.ifBlank { "Водитель" }.take(80),
                        "driverCar" to driverCar.take(80),
                        "driverPlate" to driverPlate.take(20),
                        "driverPayPhone" to driverPayPhone.take(20),
                        "driverRatingAvg" to (driverRatingAvg ?: 0.0),
                        "driverTrips" to driverTrips.coerceIn(0, 100000),
                        "driverDeaf" to driverDeaf,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).toMap<String, Any>()
                )
            }.await()
            Unit
        }
        val first = take(true)
        return if (first.isSuccess || first.exceptionOrNull() is IllegalStateException) first else take(false)
    }

    /** A driver books an intercity pre-order for later. Same race protection as [acceptAsDriver]. */
    suspend fun bookPreorder(
        rideId: String,
        driverName: String,
        driverCar: String,
        driverPlate: String,
        driverPayPhone: String = "",
        driverRatingAvg: Double? = null,
        driverTrips: Int = 0
    ): Result<Unit> {
        val uid = currentUid ?: return Result.failure(IllegalStateException("Войдите в аккаунт"))
        val ref = rides.document(rideId)
        return runWrite(OperationType.UPDATE, "rides/$rideId") {
            db.runTransaction { tx ->
                val snap = tx.get(ref)
                if (snap.getString("status") != RideStatus.SEARCHING || snap.getString("driverId") != null) {
                    throw IllegalStateException("Предзаказ уже взял другой водитель")
                }
                tx.update(
                    ref,
                    mapOf(
                        "status" to RideStatus.BOOKED,
                        "driverId" to uid,
                        "driverName" to driverName.ifBlank { "Водитель" }.take(80),
                        "driverCar" to driverCar.take(80),
                        "driverPlate" to driverPlate.take(20),
                        "driverPayPhone" to driverPayPhone.take(20),
                        "driverRatingAvg" to (driverRatingAvg ?: 0.0),
                        "driverTrips" to driverTrips.coerceIn(0, 100000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Unit
        }
    }

    /** The booked driver gives the pre-order back to other drivers. */
    suspend fun releasePreorder(rideId: String): Result<Unit> =
        runWrite(OperationType.UPDATE, "rides/$rideId") {
            rides.document(rideId).update(
                mapOf(
                    "status" to RideStatus.SEARCHING,
                    "driverId" to null,
                    "driverName" to null,
                    "driverCar" to null,
                    "driverPlate" to null,
                    "driverPayPhone" to null,
                    "driverRatingAvg" to null,
                    "driverTrips" to null,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    /** Driver face photo for the passenger (null if the driver has none yet). */
    suspend fun fetchDriverAvatar(driverId: String): String? = try {
        db.collection("driver_avatars").document(driverId).get().await().getString("data")
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** The assigned driver moves the trip: ARRIVED, IN_PROGRESS, COMPLETED or CANCELLED. */
    suspend fun setStatusAsDriver(rideId: String, newStatus: String, cancelReason: String? = null): Result<Unit> =
        run {
            val data = mutableMapOf<String, Any>("status" to newStatus, "updatedAt" to FieldValue.serverTimestamp())
            if (newStatus == RideStatus.CANCELLED && !cancelReason.isNullOrBlank()) data["cancelReason"] = "Водитель: " + cancelReason.take(80)
            val stamp = when (newStatus) {
                RideStatus.IN_PROGRESS -> "startedAt"
                RideStatus.COMPLETED -> "completedAt"
                RideStatus.CANCELLED -> "cancelledAt"
                else -> null
            }
            updateStamped(rideId, data, stamp)
        }

    /** The driver tells every booked passenger how many seats of the car are taken. */
    suspend fun setCarSeats(rideId: String, taken: Int, total: Int): Result<Unit> = runCatching {
        rides.document(rideId).update(mapOf("carSeatsTaken" to taken.coerceIn(0, 7), "carSeatsTotal" to total.coerceIn(1, 7), "updatedAt" to FieldValue.serverTimestamp())).await()
        Unit
    }

    /** Arrived at the pickup: remembers the time, so paid waiting can be checked. Falls back to the plain status. */
    suspend fun setArrived(rideId: String): Result<Unit> {
        val full = runWrite(OperationType.UPDATE, "rides/$rideId") {
            rides.document(rideId).update(
                mapOf("status" to RideStatus.ARRIVED, "arrivedAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Unit
        }
        return if (full.isSuccess) full else setStatusAsDriver(rideId, RideStatus.ARRIVED)
    }

    /** Starts the trip and adds paid waiting to the price. Returns how much was really added. */
    suspend fun startTripWithWaiting(rideId: String, feeSom: Int): Result<Int> {
        if (feeSom > 0) {
            val full = updateStamped(
                rideId,
                mapOf(
                    "status" to RideStatus.IN_PROGRESS,
                    "waitingFeeSom" to feeSom,
                    "priceSom" to FieldValue.increment(feeSom.toLong()),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                "startedAt"
            ).map { feeSom }
            if (full.isSuccess) return full
        }
        return setStatusAsDriver(rideId, RideStatus.IN_PROGRESS).map { 0 }
    }

    /** The passenger switches between cash and a transfer to the driver ("CASH" / "TRANSFER"). */
    suspend fun setPaymentAsPassenger(rideId: String, method: String): Result<Unit> =
        runWrite(OperationType.UPDATE, "rides/$rideId") {
            rides.document(rideId).update(mapOf("paymentMethod" to method, "updatedAt" to FieldValue.serverTimestamp())).await()
            Unit
        }

    /** How much the driver has already paid to the service (written by the owner). */
    fun observeMyPaidSom(): Flow<Int> {
        val uid = currentUid ?: return emptyFlow()
        // Nothing is reported until the amount is really known: a failed or empty read must not look like an empty account.
        return db.collection("driver_balances").document(uid).snapshots(com.google.firebase.firestore.MetadataChanges.INCLUDE)
            .filter { it.exists() || !it.metadata.isFromCache }
            // Minus what the driver has taken out to a card.
            .map { ((it.getLong("paidSom") ?: 0L) - (it.getLong("withdrawnSom") ?: 0L)).toInt() }
            .distinctUntilChanged()
            .catch { e ->
                if (e is CancellationException) throw e
            }
    }

    /**
     * The driver's account number («лицевой счёт»): six digits, given once and never changed.
     * The two documents are written together, so a number already taken is refused and another is tried.
     */
    suspend fun myAccountNumber(): String? {
        val uid = currentUid ?: return null
        val mine = db.collection("driver_account_ids").document(uid)
        return try {
            mine.get().await().getString("number") ?: (1..5).firstNotNullOfOrNull {
                val number = (100_000..999_999).random().toString()
                try {
                    db.batch()
                        .set(db.collection("account_numbers").document(number), mapOf("uid" to uid, "createdAt" to FieldValue.serverTimestamp()))
                        .set(mine, mapOf("number" to number, "createdAt" to FieldValue.serverTimestamp()))
                        .commit().await()
                    number
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** Passenger asks to change where to go (and maybe a stop on the way). The driver must accept it. */
    /** Before the trip starts the passenger changes the address without asking the driver. */
    suspend fun changeRouteAsPassenger(rideId: String, req: com.example.data.model.RouteRequest): Result<Unit> =
        runWrite(OperationType.UPDATE, "rides/$rideId") {
            rides.document(rideId).update(
                mapOf(
                    "dropoffAddress" to req.dropoffAddress.take(200),
                    "dropoffLat" to req.dropoffLat,
                    "dropoffLng" to req.dropoffLng,
                    "priceSom" to req.priceSom,
                    "stopAddress" to (req.stopAddress?.take(200)?.takeIf { it.isNotBlank() } ?: FieldValue.delete()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun requestRouteChange(rideId: String, req: com.example.data.model.RouteRequest): Result<Unit> =
        runWrite(OperationType.UPDATE, "rides/$rideId") {
            rides.document(rideId).update(
                mapOf("routeRequest" to req.copy(status = "pending").toMap(), "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }

    /** Driver accepts (route and price change) or declines the passenger's route change. */
    suspend fun answerRouteChange(rideId: String, req: com.example.data.model.RouteRequest, accept: Boolean): Result<Unit> =
        runWrite(OperationType.UPDATE, "rides/$rideId") {
            val data = mutableMapOf<String, Any>(
                "routeRequest" to req.copy(status = if (accept) "accepted" else "rejected").toMap(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (accept) {
                data["dropoffAddress"] = req.dropoffAddress
                data["dropoffLat"] = req.dropoffLat
                data["dropoffLng"] = req.dropoffLng
                data["priceSom"] = req.priceSom
                if (!req.stopAddress.isNullOrBlank()) data["stopAddress"] = req.stopAddress
            }
            rides.document(rideId).update(data).await()
        }

    /** The assigned driver shares where the car is, so the passenger sees it move. */
    suspend fun updateDriverLocation(rideId: String, lat: Double, lng: Double): Result<Unit> =
        runWrite(OperationType.UPDATE, "rides/$rideId") {
            rides.document(rideId).update(
                mapOf("driverLat" to lat, "driverLng" to lng, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }

    // --- Chat between the passenger and the driver of one ride: rides/{rideId}/messages ---

    data class ChatMessage(val id: String, val senderId: String, val text: String, val createdAtMillis: Long, val role: String? = null)

    fun observeMessages(rideId: String): Flow<List<ChatMessage>> =
        rides.document(rideId).collection("messages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limit(200)
            .snapshots()
            .map { qs ->
                qs.documents.mapNotNull { d ->
                    ChatMessage(
                        id = d.id,
                        senderId = d.getString("senderId") ?: return@mapNotNull null,
                        text = d.getString("text") ?: return@mapNotNull null,
                        createdAtMillis = d.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis(),
                        role = d.getString("role")
                    )
                }
            }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, "rides/$rideId/messages")
                emit(emptyList())
            }

    /** [role] is "driver" or "passenger": the same account can sit in both apps, so the sender id alone cannot tell who wrote. */
    suspend fun sendMessage(rideId: String, text: String, role: String): Result<Unit> {
        val uid = currentUid ?: return Result.failure(IllegalStateException("Войдите в аккаунт"))
        val clean = text.trim().take(500)
        if (clean.isEmpty()) return Result.success(Unit)
        return runWrite(OperationType.CREATE, "rides/$rideId/messages") {
            val col = rides.document(rideId).collection("messages")
            val full = mapOf("senderId" to uid, "role" to role, "text" to clean, "createdAt" to FieldValue.serverTimestamp())
            try {
                col.add(full).await()
            } catch (e: com.google.firebase.firestore.FirebaseFirestoreException) {
                // Rules that do not know "role" yet: send without it, so the chat never breaks.
                if (e.code != com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
                col.add(full - "role").await()
            }
            Unit
        }
    }

    /** Writes the change with the time of the step; without it if the database refuses the new field. */
    private suspend fun updateStamped(rideId: String, data: Map<String, Any>, stamp: String?): Result<Unit> {
        suspend fun send(fields: Map<String, Any>) = runWrite(OperationType.UPDATE, "rides/$rideId") {
            rides.document(rideId).update(fields).await()
            Unit
        }
        if (stamp == null) return send(data)
        val full = send(data + (stamp to FieldValue.serverTimestamp()))
        return if (full.isSuccess) full else send(data)
    }

    private suspend fun <T> runWrite(op: OperationType, path: String, block: suspend () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val root = generateSequence<Throwable>(e) { it.cause }.firstOrNull { it is IllegalStateException }
            if (root == null) handleFirestoreError(e, op, path)
            Result.failure(root ?: e)
        }
}
