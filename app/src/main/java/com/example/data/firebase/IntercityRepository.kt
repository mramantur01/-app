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
    val bookedIds: List<String>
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
                bookedIds = (d.get("bookedIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
            )
        }
    }
}

/** One passenger's booking inside a trip. */
data class SeatBooking(val passengerId: String, val name: String, val phone: String, val seats: Int)

/**
 * intercity_trips/{id} + bookings/{passengerId} + private/contact (the driver's phone, only for
 * passengers who booked). Seats change only together with a booking, which the rules check.
 */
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
                    SeatBooking(it.id, it.getString("passengerName").orEmpty(), it.getString("passengerPhone").orEmpty(), it.getLong("seats")?.toInt() ?: 0)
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
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(doc.collection("private").document("contact"), mapOf("phone" to driverPhone.take(20)))
        batch.commit().await()
    }

    /** The driver changes time, seats, price or comment. Seats already booked stay booked. */
    suspend fun updateTrip(tripId: String, departureMillis: Long, seats: Int, pricePerSeat: Int, comment: String): Result<Unit> = runCatching {
        val doc = trips.document(tripId)
        db.runTransaction { t ->
            val snap = t.get(doc)
            val booked = (snap.getLong("seatsTotal")?.toInt() ?: 0) - (snap.getLong("seatsLeft")?.toInt() ?: 0)
            check(seats >= booked) { "Уже забронировано мест: $booked" }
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

    /** Takes [seats] places: the trip counter and the booking change in one transaction. */
    suspend fun book(tripId: String, seats: Int, name: String, phone: String): Result<Unit> = runCatching {
        val me = uid ?: error("Войдите в аккаунт")
        val trip = trips.document(tripId)
        val booking = trip.collection("bookings").document(me)
        db.runTransaction { t ->
            val snap = t.get(trip)
            val left = snap.getLong("seatsLeft")?.toInt() ?: 0
            check(snap.getString("status") == IntercityTrip.OPEN) { "Поездка отменена" }
            check(seats in 1..left) { "Свободных мест осталось: $left" }
            check((snap.get("bookedIds") as? List<*>)?.contains(me) != true) { "Вы уже забронировали эту поездку" }
            t.set(booking, mapOf("passengerId" to me, "passengerName" to name.take(80), "passengerPhone" to phone.take(20), "seats" to seats, "createdAt" to FieldValue.serverTimestamp()))
            t.update(trip, mapOf("seatsLeft" to left - seats, "bookedIds" to FieldValue.arrayUnion(me), "updatedAt" to FieldValue.serverTimestamp()))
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
            val left = snap.getLong("seatsLeft")?.toInt() ?: 0
            t.delete(booking)
            t.update(trip, mapOf("seatsLeft" to left + seats, "bookedIds" to FieldValue.arrayRemove(me), "updatedAt" to FieldValue.serverTimestamp()))
            null
        }.await()
        Unit
    }

    /** The driver's phone: readable only after booking. */
    suspend fun driverPhone(tripId: String): String? = runCatching {
        trips.document(tripId).collection("private").document("contact").get().await().getString("phone")
    }.getOrNull()
}
