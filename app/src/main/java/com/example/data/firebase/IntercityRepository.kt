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
        const val CANCELLED = "cancelled"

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
    context: Context,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val db = FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))
    private val trips get() = db.collection("intercity_trips")

    val uid: String? get() = auth.currentUser?.uid

    /** Open trips that have not left yet, nearest departure first. */
    fun observeOpenTrips(): Flow<List<IntercityTrip>> =
        trips.whereEqualTo("status", IntercityTrip.OPEN).limit(200).snapshots()
            .map { qs -> qs.documents.mapNotNull { IntercityTrip.from(it) }.upcoming() }
            .catch { emit(emptyList()) }

    fun observeMyDriverTrips(driverId: String): Flow<List<IntercityTrip>> =
        trips.whereEqualTo("driverId", driverId).limit(100).snapshots()
            .map { qs -> qs.documents.mapNotNull { IntercityTrip.from(it) }.filter { it.status == IntercityTrip.OPEN }.upcoming() }
            .catch { emit(emptyList()) }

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
        filter { it.departureMillis > System.currentTimeMillis() - 3 * 60 * 60 * 1000L }.sortedBy { it.departureMillis }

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

    /** The car photo of a driver as base64 (null when the driver has not added one). */
    suspend fun fetchCarPhoto(driverId: String): String? = carPhotoCache.getOrPut(driverId) {
        runCatching { db.collection("driver_car_photos").document(driverId).get().await().getString("data") }.getOrNull().orEmpty()
    }.ifBlank { null }

    /** The driver's phone: readable only after booking. */
    suspend fun driverPhone(tripId: String): String? = runCatching {
        trips.document(tripId).collection("private").document("contact").get().await().getString("phone")
    }.getOrNull()
}
