package com.example.data.firebase

import android.content.Context
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.google.firebase.Firebase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date

/** A driver's own intercity trip: seats are booked one by one, the price is per seat. */
data class IntercityTrip(
    val id: String,
    val driverId: String,
    val driverName: String,
    val driverCar: String,
    val driverPlate: String,
    val fromCity: String,
    val toCity: String,
    val departureMillis: Long,
    val seatsTotal: Int,
    val seatsLeft: Int,
    val pricePerSeat: Int,
    val comment: String,
    val status: String,
    val bookedIds: List<String>,
    /** Seat numbers already taken (1 = next to the driver, 2.. = rows behind). */
    val takenSeats: List<Int> = emptyList()
) {
    companion object {
        const val OPEN = "open"
        /** The driver has set off with the passengers. */
        const val STARTED = "started"
        const val CANCELLED = "cancelled"
        const val COMPLETED = "completed"

        fun from(d: DocumentSnapshot): IntercityTrip? {
            if (!d.exists()) return null
            return IntercityTrip(
                id = d.id,
                driverId = d.getString("driverId") ?: return null,
                driverName = d.getString("driverName").orEmpty(),
                driverCar = d.getString("driverCar").orEmpty(),
                driverPlate = d.getString("driverPlate").orEmpty(),
                fromCity = d.getString("fromCity").orEmpty(),
                toCity = d.getString("toCity").orEmpty(),
                departureMillis = d.getTimestamp("departureAt")?.toDate()?.time ?: return null,
                seatsTotal = d.getLong("seatsTotal")?.toInt() ?: 0,
                seatsLeft = d.getLong("seatsLeft")?.toInt() ?: 0,
                pricePerSeat = d.getLong("pricePerSeat")?.toInt() ?: 0,
                comment = d.getString("comment").orEmpty(),
                status = d.getString("status").orEmpty(),
                bookedIds = (d.get("bookedIds") as? List<*>)?.filterIsInstance<String>().orEmpty(),
                takenSeats = (d.get("takenSeats") as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }.orEmpty()
            )
        }
    }
}

/** "Поехали" is offered: it is nearly time, or every seat is taken. */
fun IntercityTrip.canStart(now: Long = System.currentTimeMillis()): Boolean =
    status == IntercityTrip.OPEN && (seatsLeft == 0 || departureMillis < now + 60 * 60 * 1000L)

/** The time to leave has passed (within a day) and there are still free seats. */
fun IntercityTrip.isLate(now: Long = System.currentTimeMillis()): Boolean =
    status == IntercityTrip.OPEN && seatsLeft > 0 && departureMillis <= now && departureMillis > now - 24 * 60 * 60 * 1000L

/** A driver's offer for an open intercity pre-order: the price for the whole order. */
data class RideOffer(
    val driverId: String, val name: String, val car: String, val plate: String, val payPhone: String,
    val ratingAvg: Double, val trips: Int, val priceSom: Int, val status: String, val askDiscount: Boolean
) {
    companion object {
        const val PENDING = "pending"
        const val DECLINED = "declined"

        fun from(d: DocumentSnapshot): RideOffer? {
            if (!d.exists()) return null
            return RideOffer(
                driverId = d.id, name = d.getString("driverName").orEmpty(), car = d.getString("driverCar").orEmpty(),
                plate = d.getString("driverPlate").orEmpty(), payPhone = d.getString("driverPayPhone").orEmpty(),
                ratingAvg = d.getDouble("driverRatingAvg") ?: 0.0, trips = d.getLong("driverTrips")?.toInt() ?: 0,
                priceSom = d.getLong("priceSom")?.toInt() ?: 0, status = d.getString("status").orEmpty(),
                askDiscount = d.getBoolean("askDiscount") ?: false
            )
        }
    }
}

/** A message of the talk before the booking. */
data class TripMessage(val id: String, val fromDriver: Boolean, val text: String, val at: Long)

/** A talk of one passenger with the driver: who and the last words. */
data class TripChatThread(val passengerId: String, val name: String, val lastText: String, val lastFromDriver: Boolean, val lastAt: Long)

/** Phone numbers stay hidden until the booking: a text with 7 or more digits (also spread out) is not sent. */
fun hidesPhone(text: String): Boolean = text.count { it.isDigit() } >= 7 || text.contains("+996")

/** One passenger's booking inside a trip. */
data class SeatBooking(val passengerId: String, val name: String, val phone: String, val seats: Int, val seatIds: List<Int> = emptyList(), val priceSom: Int = 0)

/** A passenger asks for a discount; the driver answers with the agreed total price for all the seats, or refuses. */
data class TripRequest(
    val passengerId: String, val name: String, val phone: String, val seatIds: List<Int>,
    val status: String, val agreedSom: Int
) {
    companion object {
        const val PENDING = "pending"
        const val ACCEPTED = "accepted"
        const val DECLINED = "declined"

        fun from(d: DocumentSnapshot): TripRequest? {
            if (!d.exists()) return null
            return TripRequest(
                passengerId = d.id,
                name = d.getString("passengerName").orEmpty(),
                phone = "",
                seatIds = (d.get("seatIds") as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }.orEmpty(),
                status = d.getString("status").orEmpty(),
                agreedSom = d.getLong("agreedSom")?.toInt() ?: 0
            )
        }
    }
}

/**
 * intercity_trips/{id} + bookings/{passengerId} + private/contact (the driver's phone, only for
 * passengers who booked). Seats change only together with a booking, which the rules check.
 */
private val carPhotoCache = java.util.concurrent.ConcurrentHashMap<String, String>()

class IntercityRepository(
    private val context: Context,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val db = FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))
    private val trips get() = db.collection("intercity_trips")

    val uid: String? get() = auth.currentUser?.uid

    /** Open trips that have not left yet, nearest departure first. */
    fun observeOpenTrips(): Flow<List<IntercityTrip>> =
        trips.whereEqualTo("status", IntercityTrip.OPEN).limit(200).snapshots()
            .map { qs -> qs.documents.mapNotNull { IntercityTrip.from(it) }.upcoming()
                // A car that has left cannot be booked (the database refuses it), so it is not offered.
                .filter { it.departureMillis > System.currentTimeMillis() } }
            .catch { emit(emptyList()) }

    fun observeMyDriverTrips(driverId: String): Flow<List<IntercityTrip>> =
        trips.whereEqualTo("driverId", driverId).limit(100).snapshots()
            .map { qs -> qs.documents.mapNotNull { IntercityTrip.from(it) }.filter { it.status != IntercityTrip.CANCELLED }.upcoming() }
            .catch { emit(emptyList()) }

    /** One read of my trips, for the background booking check. */
    suspend fun fetchMyDriverTrips(): List<IntercityTrip> {
        val me = uid ?: return emptyList()
        return trips.whereEqualTo("driverId", me).limit(100).get().await().documents.mapNotNull { IntercityTrip.from(it) }.upcoming()
    }

    suspend fun fetchMyBookedTrips(): List<IntercityTrip> {
        val me = uid ?: return emptyList()
        return trips.whereArrayContains("bookedIds", me).limit(50).get().await().documents.mapNotNull { IntercityTrip.from(it) }.upcoming()
    }

    suspend fun fetchOffers(rideId: String): List<RideOffer> =
        offers(rideId).get().await().documents.mapNotNull { RideOffer.from(it) }.filter { it.status == RideOffer.PENDING }

    suspend fun fetchRequests(tripId: String): List<TripRequest> =
        trips.document(tripId).collection("requests").get().await().documents.mapNotNull { TripRequest.from(it) }.filter { it.status == TripRequest.PENDING }

    suspend fun fetchMyRequest(tripId: String): TripRequest? {
        val me = uid ?: return null
        return TripRequest.from(trips.document(tripId).collection("requests").document(me).get().await())
    }

    /** Every trip of the driver, past ones too: used to count the commission. */
    fun observeAllDriverTrips(driverId: String): Flow<List<IntercityTrip>> =
        trips.whereEqualTo("driverId", driverId).limit(2000).snapshots()
            .map { qs -> qs.documents.mapNotNull { IntercityTrip.from(it) } }
            .catch { emit(emptyList()) }

    /** Trips where this passenger holds seats (also cancelled ones, so they learn about it). */
    fun observeMyBookedTrips(passengerId: String): Flow<List<IntercityTrip>> =
        trips.whereArrayContains("bookedIds", passengerId).limit(50).snapshots()
            .map { qs -> qs.documents.mapNotNull { IntercityTrip.from(it) }.upcoming() }
            .catch { emit(emptyList()) }

    /** Keeps trips that left less than 3 hours ago. */
    private fun List<IntercityTrip>.upcoming(): List<IntercityTrip> =
        filter {
            it.departureMillis > System.currentTimeMillis() - 3 * 60 * 60 * 1000L ||
                // Not set off yet: the driver has a day to move it to a new time or to leave.
                (it.status == IntercityTrip.OPEN && it.departureMillis > System.currentTimeMillis() - 24 * 60 * 60 * 1000L) ||
                (it.status == IntercityTrip.STARTED && it.departureMillis > System.currentTimeMillis() - 48 * 60 * 60 * 1000L) ||
                (it.status == IntercityTrip.COMPLETED && it.departureMillis > System.currentTimeMillis() - 48 * 60 * 60 * 1000L)
        }.sortedBy { it.departureMillis }

    fun observeBookings(tripId: String): Flow<List<SeatBooking>> =
        trips.document(tripId).collection("bookings").snapshots()
            .map { qs ->
                qs.documents.map {
                    SeatBooking(
                        it.id, it.getString("passengerName").orEmpty(), it.getString("passengerPhone").orEmpty(), it.getLong("seats")?.toInt() ?: 0,
                        (it.get("seatIds") as? List<*>)?.mapNotNull { s -> (s as? Number)?.toInt() }.orEmpty(), it.getLong("priceSom")?.toInt() ?: 0
                    )
                }
            }
            .catch { emit(emptyList()) }

    suspend fun createTrip(
        driverName: String,
        driverCar: String,
        driverPlate: String,
        driverPhone: String,
        fromCity: String,
        toCity: String,
        departureMillis: Long,
        seats: Int,
        pricePerSeat: Int,
        comment: String
    ): Result<Unit> = runCatching {
        val me = uid ?: error("Войдите в аккаунт")
        val doc = trips.document()
        val batch = db.batch()
        batch.set(
            doc,
            mapOf(
                "driverId" to me,
                "driverName" to driverName.take(80),
                "driverCar" to driverCar.take(80),
                "driverPlate" to driverPlate.take(20),
                "fromCity" to fromCity.take(50),
                "toCity" to toCity.take(50),
                "departureAt" to Timestamp(Date(departureMillis)),
                "seatsTotal" to seats,
                "seatsLeft" to seats,
                "pricePerSeat" to pricePerSeat,
                "comment" to comment.take(120),
                "status" to IntercityTrip.OPEN,
                "bookedIds" to emptyList<String>(),
                "takenSeats" to emptyList<Int>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(doc.collection("private").document("contact"), mapOf("phone" to driverPhone.take(20)))
        batch.commit().await()
        shareCarPhoto(onlyIfMissing = true)
    }

    /** The driver changes time, seats, price or comment. Seats already booked stay booked. */
    suspend fun updateTrip(tripId: String, departureMillis: Long, seats: Int, pricePerSeat: Int, comment: String): Result<Unit> = runCatching {
        val doc = trips.document(tripId)
        db.runTransaction { t ->
            val snap = t.get(doc)
            val booked = (snap.getLong("seatsTotal")?.toInt() ?: 0) - (snap.getLong("seatsLeft")?.toInt() ?: 0)
            check(seats >= booked) { "Уже забронировано мест: $booked" }
            val highest = (snap.get("takenSeats") as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }?.maxOrNull() ?: 0
            check(seats >= highest) { "Занято место номер $highest: меньше мест поставить нельзя" }
            t.update(
                doc,
                mapOf(
                    "departureAt" to Timestamp(Date(departureMillis)),
                    "seatsTotal" to seats,
                    "seatsLeft" to seats - booked,
                    "pricePerSeat" to pricePerSeat,
                    "comment" to comment.take(120),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            null
        }.await()
        Unit
    }

    /** The driver sets off: the trip leaves the public list. */
    suspend fun startTrip(tripId: String): Result<Unit> = runCatching {
        trips.document(tripId).update(mapOf("status" to IntercityTrip.STARTED, "updatedAt" to FieldValue.serverTimestamp())).await()
        Unit
    }

    /** The driver finishes the trip: the passengers can rate it from now on. */
    suspend fun completeTrip(tripId: String): Result<Unit> = runCatching {
        trips.document(tripId).update(mapOf("status" to IntercityTrip.COMPLETED, "updatedAt" to FieldValue.serverTimestamp())).await()
        Unit
    }

    /** A passenger of a finished trip gives the driver 1..5 stars (once). */
    suspend fun rateTrip(tripId: String, stars: Int): Result<Unit> = runCatching {
        val me = uid ?: error("Войдите в аккаунт")
        trips.document(tripId).collection("ratings").document(me)
            .set(mapOf("stars" to stars.coerceIn(1, 5), "createdAt" to FieldValue.serverTimestamp())).await()
        Unit
    }

    /** My own stars for this trip (null = not rated yet). */
    fun observeMyRating(tripId: String, passengerId: String): Flow<Int?> =
        trips.document(tripId).collection("ratings").document(passengerId).snapshots()
            .map { it.getLong("stars")?.toInt() }.catch { emit(null) }

    /** The driver: all stars of this trip. */
    fun observeRatings(tripId: String): Flow<List<Int>> =
        trips.document(tripId).collection("ratings").snapshots()
            .map { qs -> qs.documents.mapNotNull { it.getLong("stars")?.toInt() } }.catch { emit(emptyList()) }

    suspend fun cancelTrip(tripId: String): Result<Unit> = runCatching {
        trips.document(tripId).update(mapOf("status" to IntercityTrip.CANCELLED, "updatedAt" to FieldValue.serverTimestamp())).await()
        Unit
    }

    /**
     * Takes the chosen seats: the trip counter, the seat numbers and the booking change in one transaction.
     * [priceSom] is the total when the driver agreed to a discount; the answered request is removed.
     */
    suspend fun book(tripId: String, seatIds: List<Int>, name: String, phone: String, priceSom: Int? = null): Result<Unit> = runCatching {
        val me = uid ?: error("Войдите в аккаунт")
        val trip = trips.document(tripId)
        val booking = trip.collection("bookings").document(me)
        val request = trip.collection("requests").document(me)
        db.runTransaction { t ->
            val snap = t.get(trip)
            val left = snap.getLong("seatsLeft")?.toInt() ?: 0
            val taken = (snap.get("takenSeats") as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }.orEmpty()
            val seats = seatIds.size
            val pricePerSeat = snap.getLong("pricePerSeat")?.toInt() ?: 0
            check(snap.getString("status") != IntercityTrip.STARTED) { "Машина уже выехала" }
            check(snap.getString("status") == IntercityTrip.OPEN) { "Поездка отменена" }
            check(seats in 1..left) { "Свободных мест осталось: $left" }
            check(seatIds.none { it in taken }) { "Это место уже занято, выберите другое" }
            check((snap.get("bookedIds") as? List<*>)?.contains(me) != true) { "Вы уже забронировали эту поездку" }
            val hasRequest = t.get(request).exists()
            t.set(
                booking,
                mapOf(
                    "passengerId" to me, "passengerName" to name.take(80), "passengerPhone" to phone.take(20),
                    "seats" to seats, "seatIds" to seatIds, "priceSom" to (priceSom ?: (pricePerSeat * seats)),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            t.update(
                trip,
                mapOf(
                    "seatsLeft" to left - seats, "bookedIds" to FieldValue.arrayUnion(me),
                    "takenSeats" to FieldValue.arrayUnion(*seatIds.toTypedArray()), "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (hasRequest) t.delete(request)
            null
        }.await()
        Unit
    }

    suspend fun cancelBooking(tripId: String): Result<Unit> = runCatching {
        val me = uid ?: error("Войдите в аккаунт")
        val trip = trips.document(tripId)
        val booking = trip.collection("bookings").document(me)
        db.runTransaction { t ->
            val snap = t.get(trip)
            val mine = t.get(booking)
            val seats = mine.getLong("seats")?.toInt() ?: 0
            val seatIds = (mine.get("seatIds") as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }.orEmpty()
            val left = snap.getLong("seatsLeft")?.toInt() ?: 0
            t.delete(booking)
            t.update(
                trip,
                mapOf(
                    "seatsLeft" to left + seats, "bookedIds" to FieldValue.arrayRemove(me),
                    "takenSeats" to (if (seatIds.isEmpty()) FieldValue.arrayRemove() else FieldValue.arrayRemove(*seatIds.toTypedArray())),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            null
        }.await()
        Unit
    }

    fun observeChat(tripId: String, passengerId: String): Flow<List<TripMessage>> =
        trips.document(tripId).collection("chats").document(passengerId).collection("messages").orderBy("createdAt").limitToLast(100).snapshots()
            .map { qs ->
                qs.documents.map {
                    TripMessage(it.id, it.getBoolean("fromDriver") ?: false, it.getString("text").orEmpty(), it.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis())
                }
            }
            .catch { emit(emptyList()) }

    /** The driver's list of talks on one trip. */
    fun observeChatThreads(tripId: String): Flow<List<TripChatThread>> =
        trips.document(tripId).collection("chats").snapshots()
            .map { qs ->
                qs.documents.map {
                    TripChatThread(
                        it.id, it.getString("passengerName").orEmpty(), it.getString("lastText").orEmpty(),
                        it.getBoolean("lastFromDriver") ?: false, it.getTimestamp("lastAt")?.toDate()?.time ?: 0L
                    )
                }.sortedByDescending { it.lastAt }
            }
            .catch { emit(emptyList()) }

    /** Sends a text to the other side of the talk with [passengerId]. */
    suspend fun sendChat(tripId: String, passengerId: String, passengerName: String, text: String, asDriver: Boolean): Result<Unit> = runCatching {
        val me = uid ?: error("Войдите в аккаунт")
        val clean = text.trim().take(300)
        require(clean.isNotEmpty())
        require(!hidesPhone(clean)) { "Номер телефона писать нельзя" }
        val thread = trips.document(tripId).collection("chats").document(passengerId)
        val batch = db.batch()
        batch.set(
            thread,
            mapOf("passengerId" to passengerId, "passengerName" to passengerName.take(80), "lastText" to clean, "lastFromDriver" to asDriver, "lastAt" to FieldValue.serverTimestamp())
        )
        batch.set(
            thread.collection("messages").document(),
            mapOf("senderId" to me, "fromDriver" to asDriver, "text" to clean, "createdAt" to FieldValue.serverTimestamp())
        )
        batch.commit().await()
    }

    private fun offers(rideId: String) = db.collection("rides").document(rideId).collection("offers")

    /** The passenger: offers of the drivers for this pre-order (the ones not turned down). */
    fun observeOffers(rideId: String): Flow<List<RideOffer>> =
        offers(rideId).snapshots()
            .map { qs -> qs.documents.mapNotNull { RideOffer.from(it) }.filter { it.status == RideOffer.PENDING }.sortedBy { it.priceSom } }
            .catch { emit(emptyList()) }

    /** The driver: my own offer for this pre-order (null when I made none). */
    fun observeMyOffer(rideId: String, driverId: String): Flow<RideOffer?> =
        offers(rideId).document(driverId).snapshots().map { RideOffer.from(it) }.catch { emit(null) }

    suspend fun sendOffer(rideId: String, name: String, car: String, plate: String, payPhone: String, ratingAvg: Double?, trips: Int, priceSom: Int): Result<Unit> = runCatching {
        val me = uid ?: error("Войдите в аккаунт")
        offers(rideId).document(me).set(
            mapOf(
                "driverId" to me, "driverName" to name.ifBlank { "Водитель" }.take(80), "driverCar" to car.take(80), "driverPlate" to plate.take(20),
                "driverPayPhone" to payPhone.take(20), "driverRatingAvg" to (ratingAvg ?: 0.0), "driverTrips" to trips.coerceIn(0, 100000),
                "priceSom" to priceSom, "status" to RideOffer.PENDING, "askDiscount" to false,
                "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        shareCarPhoto(onlyIfMissing = true)
        shareCarShots()
        Unit
    }

    suspend fun withdrawOffer(rideId: String): Result<Unit> = runCatching {
        val me = uid ?: error("Войдите в аккаунт")
        offers(rideId).document(me).delete().await()
        Unit
    }

    /** The driver gives a lower price after the passenger asked for a discount. */
    suspend fun lowerOffer(rideId: String, priceSom: Int): Result<Unit> = runCatching {
        val me = uid ?: error("Войдите в аккаунт")
        offers(rideId).document(me).update(mapOf("priceSom" to priceSom, "askDiscount" to false, "updatedAt" to FieldValue.serverTimestamp())).await()
        Unit
    }

    /** The passenger asks one driver for a discount. */
    suspend fun askOfferDiscount(rideId: String, driverId: String): Result<Unit> = runCatching {
        offers(rideId).document(driverId).update(mapOf("askDiscount" to true, "updatedAt" to FieldValue.serverTimestamp())).await()
        Unit
    }

    suspend fun declineOffer(rideId: String, driverId: String): Result<Unit> = runCatching {
        offers(rideId).document(driverId).update(mapOf("status" to RideOffer.DECLINED, "askDiscount" to false, "updatedAt" to FieldValue.serverTimestamp())).await()
        Unit
    }

    /** The passenger takes this offer: the pre-order becomes the driver's booked trip at the offered price. */
    suspend fun acceptOffer(rideId: String, offer: RideOffer): Result<Unit> = runCatching {
        val ride = db.collection("rides").document(rideId)
        db.runTransaction { t ->
            val snap = t.get(ride)
            check(snap.getString("status") == "SEARCHING" && snap.getString("driverId") == null) { "Предзаказ уже занят" }
            val fresh = RideOffer.from(t.get(offers(rideId).document(offer.driverId))) ?: error("Предложение отозвано")
            check(fresh.status == RideOffer.PENDING) { "Предложение отозвано" }
            t.update(
                ride,
                mapOf(
                    "status" to "BOOKED", "driverId" to fresh.driverId, "driverName" to fresh.name, "driverCar" to fresh.car,
                    "driverPlate" to fresh.plate, "driverPayPhone" to fresh.payPhone, "driverRatingAvg" to fresh.ratingAvg,
                    "driverTrips" to fresh.trips, "priceSom" to fresh.priceSom, "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            null
        }.await()
        Unit
    }

    /** The passenger's own request for this trip (null when there is none). */
    fun observeMyRequest(tripId: String, passengerId: String): Flow<TripRequest?> =
        trips.document(tripId).collection("requests").document(passengerId).snapshots()
            .map { TripRequest.from(it) }
            .catch { emit(null) }

    /** Requests waiting for the driver's answer. */
    fun observeRequests(tripId: String): Flow<List<TripRequest>> =
        trips.document(tripId).collection("requests").snapshots()
            .map { qs -> qs.documents.mapNotNull { TripRequest.from(it) }.filter { it.status == TripRequest.PENDING } }
            .catch { emit(emptyList()) }

    /** Asks the driver for a discount on the chosen seats. */
    suspend fun requestDiscount(tripId: String, seatIds: List<Int>, name: String): Result<Unit> = runCatching {
        val me = uid ?: error("Войдите в аккаунт")
        trips.document(tripId).collection("requests").document(me).set(
            mapOf(
                "passengerId" to me, "passengerName" to name.take(80),
                "seats" to seatIds.size, "seatIds" to seatIds, "status" to TripRequest.PENDING,
                "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        com.example.util.NewsAlerts.watchRequest(context, tripId)
        Unit
    }

    suspend fun withdrawRequest(tripId: String): Result<Unit> = runCatching {
        val me = uid ?: error("Войдите в аккаунт")
        trips.document(tripId).collection("requests").document(me).delete().await()
        Unit
    }

    /** The driver gives the price [agreedSom] (all seats together) or refuses with [agreedSom] = null. */
    suspend fun answerRequest(tripId: String, passengerId: String, agreedSom: Int?): Result<Unit> = runCatching {
        val data = mutableMapOf<String, Any>("status" to (if (agreedSom != null) TripRequest.ACCEPTED else TripRequest.DECLINED), "updatedAt" to FieldValue.serverTimestamp())
        if (agreedSom != null) data["agreedSom"] = agreedSom
        trips.document(tripId).collection("requests").document(passengerId).update(data).await()
        Unit
    }

    /** Copies the driver's own car photo (private) to where passengers can see it. Best effort. */
    suspend fun shareCarPhoto(onlyIfMissing: Boolean = false) {
        val me = uid ?: return
        runCatching {
            val pub = db.collection("driver_car_photos").document(me)
            if (onlyIfMissing && pub.get().await().exists()) return
            val data = db.collection("registrations").document(me).collection("photos").document("car_front").get().await().getString("data") ?: return
            pub.set(mapOf("data" to data, "updatedAt" to FieldValue.serverTimestamp())).await()
        }
    }

    /** Copies one more photo of the car (a side, the cabin, the trunk) to where passengers can see it. Best effort. */
    suspend fun shareCarShot(kind: RegPhoto) {
        val me = uid ?: return
        runCatching {
            val data = db.collection("registrations").document(me).collection("photos").document(kind.id).get().await().getString("data") ?: return
            db.collection("driver_car_photos").document(me).collection("shots").document(kind.id)
                .set(mapOf("data" to data, "updatedAt" to FieldValue.serverTimestamp())).await()
        }
    }

    /** All photos of the car, those not shared yet only. */
    suspend fun shareCarShots() {
        val me = uid ?: return
        runCatching {
            val shots = db.collection("driver_car_photos").document(me).collection("shots")
            val have = shots.get().await().documents.map { it.id }.toSet()
            RegPhoto.CAR.filter { it.id !in have }.forEach { shareCarShot(it) }
        }
    }

    /** The photos of a driver's car for the gallery: sides, cabin, trunk. */
    suspend fun fetchCarShots(driverId: String): List<Pair<RegPhoto, String>> = runCatching {
        val byId = db.collection("driver_car_photos").document(driverId).collection("shots").get().await().documents
            .mapNotNull { d -> d.getString("data")?.let { d.id to it } }.toMap()
        RegPhoto.CAR.mapNotNull { k -> byId[k.id]?.let { k to it } }
    }.getOrDefault(emptyList())

    /** Forget a deleted car photo, so this phone stops showing it. */
    fun forgetCarPhoto() {
        uid?.let { carPhotoCache.remove(it) }
    }

    /** The car photo of a driver as base64 (null when the driver has not added one). */
    suspend fun fetchCarPhoto(driverId: String): String? = carPhotoCache.getOrPut(driverId) {
        runCatching { db.collection("driver_car_photos").document(driverId).get().await().getString("data") }.getOrNull().orEmpty()
    }.ifBlank { null }

    /** The driver's phone: readable only after booking. */
    suspend fun driverPhone(tripId: String): String? = runCatching {
        trips.document(tripId).collection("private").document("contact").get().await().getString("phone")
    }.getOrNull()
}
