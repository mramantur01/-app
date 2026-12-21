package com.example.data.firebase

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/** Where a driver on the line is now. */
data class DriverLocation(
    val driverId: String,
    val lat: Double,
    val lng: Double,
    val city: String,
    val name: String,
    val car: String,
    val plate: String,
    val busy: Boolean,
    val updatedAtMillis: Long
)

/** A car seen by passengers: rough point, no driver details. */
data class NearbyCar(val id: String, val lat: Double, val lng: Double, val busy: Boolean, val updatedAtMillis: Long)

/** driver_locations/{uid}: written by the driver while on the line, read by the owner and dispatchers. */
class DriverLocationRepository(
    context: Context,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val locations = FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))
        .collection("driver_locations")
    private val cars = FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))
        .collection("cars_nearby")

    val uid: String? get() = auth.currentUser?.uid

    suspend fun publish(lat: Double, lng: Double, city: String, name: String, car: String, plate: String, busy: Boolean, delivery: Boolean = false): Result<Unit> = runCatching {
        val me = uid ?: error("not signed in")
        locations.document(me).set(
            mapOf(
                "lat" to lat,
                "lng" to lng,
                "city" to city.take(50),
                "name" to name.take(80),
                "car" to car.take(80),
                "plate" to plate.take(20),
                "busy" to busy,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        // Public, anonymous copy for passengers: rough point only, no name or plate.
        runCatching {
            cars.document(me).set(
                mapOf(
                    "lat" to roundCoord(lat),
                    "lng" to roundCoord(lng),
                    "city" to city.take(50),
                    "busy" to busy,
                    "delivery" to delivery,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Unit
    }

    suspend fun remove(): Result<Unit> = runCatching {
        val me = uid ?: error("not signed in")
        runCatching { cars.document(me).delete().await() }
        locations.document(me).delete().await()
        Unit
    }

    /**
     * The cars around one place, for the passenger map (no names, rough points). Read once, not listened to,
     * and only near the place: what a passenger reads must not grow with the number of cars in the city.
     */
    suspend fun nearest(city: String, lat: Double, lng: Double): Result<List<NearbyCar>> = runCatching {
        val inCity = cars.whereEqualTo("city", city)
        val found = try {
            // North and south of the passenger, closest first. Needs the (city, lat) indexes.
            val north = inCity.whereGreaterThanOrEqualTo("lat", lat).whereLessThanOrEqualTo("lat", lat + NEAR_DEG)
                .orderBy("lat", com.google.firebase.firestore.Query.Direction.ASCENDING).limit(NEAR_HALF).get().await()
            val south = inCity.whereLessThan("lat", lat).whereGreaterThanOrEqualTo("lat", lat - NEAR_DEG)
                .orderBy("lat", com.google.firebase.firestore.Query.Direction.DESCENDING).limit(NEAR_HALF).get().await()
            north.documents + south.documents
        } catch (e: com.google.firebase.firestore.FirebaseFirestoreException) {
            if (e.code != com.google.firebase.firestore.FirebaseFirestoreException.Code.FAILED_PRECONDITION) throw e
            // The index is not published yet: read the city as before.
            inCity.limit(200).get().await().documents
        }
        nearestCars(found.mapNotNull { d ->
            NearbyCar(
                id = d.id,
                lat = d.getDouble("lat") ?: return@mapNotNull null,
                lng = d.getDouble("lng") ?: return@mapNotNull null,
                busy = d.getBoolean("busy") == true,
                updatedAtMillis = d.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis()
            )
        }, lat, lng)
    }

    /** All positions; the screen hides the ones that stopped updating. */
    fun observeAll(): Flow<List<DriverLocation>> =
        locations.limit(500).snapshots()
            .map { qs ->
                qs.documents.mapNotNull { d ->
                    DriverLocation(
                        driverId = d.id,
                        lat = d.getDouble("lat") ?: return@mapNotNull null,
                        lng = d.getDouble("lng") ?: return@mapNotNull null,
                        city = d.getString("city").orEmpty(),
                        name = d.getString("name").orEmpty(),
                        car = d.getString("car").orEmpty(),
                        plate = d.getString("plate").orEmpty(),
                        busy = d.getBoolean("busy") == true,
                        // A just-written document has no server time yet: treat it as now.
                        updatedAtMillis = d.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis()
                    )
                }
            }
            .catch { emit(emptyList()) }

    companion object {
        /** About 100 m: enough for a car icon, not enough to follow a person. */
        fun roundCoord(v: Double): Double = Math.round(v * 1000.0) / 1000.0

        /** A car that has not reported for this long is considered gone. */
        const val STALE_AFTER_MS = 3 * 60_000L
    }
}

/** How far north and south the map looks for cars (about 5 km), and how many it takes from each side. */
private const val NEAR_DEG = 0.045
private const val NEAR_HALF = 15L
const val NEAR_SHOWN = 20

/** The closest cars that are free and still reporting. */
fun nearestCars(cars: List<NearbyCar>, lat: Double, lng: Double, now: Long = System.currentTimeMillis()): List<NearbyCar> {
    // Unrounded squared distance: enough to order cars a few kilometres away.
    val narrow = kotlin.math.cos(Math.toRadians(lat))
    return cars.filter { !it.busy && now - it.updatedAtMillis < DriverLocationRepository.STALE_AFTER_MS }
        .sortedBy { (it.lat - lat) * (it.lat - lat) + (it.lng - lng) * narrow * (it.lng - lng) * narrow }
        .take(NEAR_SHOWN)
}
