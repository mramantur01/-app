package com.example.data.firebase

import android.content.Context
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/** One driver application as the owner sees it. */
data class OwnerApplication(
    val uid: String,
    val fullName: String,
    val phone: String,
    val city: String,
    val car: String,
    val plate: String,
    val licenseNumber: String,
    val passportNumber: String,
    val experienceYears: Int,
    val payPhone: String,
    val tariffs: List<String>,
    val status: String,
    val createdAtMillis: Long,
    val birthDate: String = "",
    val workType: String = "",
    val insuranceUntil: String = "",
    val taxiLicenseUntil: String = ""
)

data class OwnerDriver(
    val uid: String,
    val name: String,
    val car: String,
    val plate: String,
    val tariffs: List<String>,
    val blocked: Boolean,
    /** ОСАГО and техосмотр end dates, "ДД.ММ.ГГГГ" (empty = not set). */
    val insuranceUntil: String = "",
    val inspectionUntil: String = "",
    val taxiLicenseUntil: String = ""
)

data class OwnerDayStats(
    val ridesTotal: Int = 0,
    val ridesDone: Int = 0,
    val ridesCancelled: Int = 0,
    val revenueSom: Int = 0,
    /** Best drivers of the period: name to completed trips and revenue. */
    val topDrivers: List<Triple<String, Int, Int>> = emptyList(),
    /** Why orders were cancelled in the period: reason to count. */
    val cancelReasons: List<Pair<String, Int>> = emptyList(),
    /** Rows for the spreadsheet export. */
    val rows: List<OwnerRideRow> = emptyList(),
    /** Pickup points of orders cancelled before any driver took them: where cars were missing. */
    val unserved: List<com.example.data.model.GeoPoint> = emptyList()
)

data class OwnerRideRow(
    val createdAtMillis: Long,
    val city: String,
    val from: String,
    val to: String,
    val tariff: String,
    val priceSom: Int,
    val status: String,
    val payment: String,
    val passenger: String,
    val driver: String
)

/**
 * Owner (role "admin") tools: review driver applications with their photos,
 * approve or reject, list drivers, see today's numbers. Every write matches firestore.rules.
 */
class OwnerRepository(context: Context) {
    private val parks = TaxiParkRepository(context)
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    )

    fun observeApplications(): Flow<List<OwnerApplication>> =
        db.collection("driver_applications")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(100)
            .snapshots()
            .map { qs ->
                qs.documents.map { d ->
                    @Suppress("UNCHECKED_CAST")
                    OwnerApplication(
                        uid = d.id,
                        fullName = d.getString("fullName").orEmpty(),
                        phone = d.getString("phone").orEmpty(),
                        city = d.getString("city").orEmpty(),
                        car = d.getString("car").orEmpty(),
                        plate = d.getString("plate").orEmpty(),
                        licenseNumber = d.getString("licenseNumber").orEmpty(),
                        passportNumber = d.getString("passportNumber").orEmpty(),
                        experienceYears = d.getLong("experienceYears")?.toInt() ?: 0,
                        payPhone = d.getString("payPhone").orEmpty(),
                        tariffs = (d.get("tariffs") as? List<String>).orEmpty(),
                        status = d.getString("status") ?: "pending",
                        createdAtMillis = d.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
                        birthDate = d.getString("birthDate").orEmpty(),
                        workType = d.getString("workType").orEmpty(),
                        insuranceUntil = d.getString("insuranceUntil").orEmpty(),
                        taxiLicenseUntil = d.getString("taxiLicenseUntil").orEmpty()
                    )
                }
            }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, "driver_applications")
                emit(emptyList())
            }

    /** Base64 JPEGs of one applicant, by photo kind id. */
    suspend fun fetchPhotos(uid: String): Map<String, String> = try {
        db.collection("registrations").document(uid).collection("photos").get().await()
            .documents.mapNotNull { d -> d.getString("data")?.let { d.id to it } }.toMap()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.LIST, "registrations/$uid/photos")
        emptyMap()
    }

    suspend fun approve(app: OwnerApplication): Result<Unit> = write("roles/${app.uid}") {
        val face = runCatching {
            db.collection("registrations").document(app.uid).collection("photos").document("driver_face").get().await().getString("data")
        }.getOrNull()
        val batch = db.batch()
        if (!face.isNullOrBlank()) {
            batch.set(
                db.collection("driver_avatars").document(app.uid),
                mapOf("data" to face, "updatedAt" to FieldValue.serverTimestamp())
            )
        }
        batch.set(
            db.collection("roles").document(app.uid),
            mapOf(
                "role" to "driver",
                "name" to app.fullName,
                "car" to app.car,
                "plate" to app.plate,
                "payPhone" to app.payPhone.ifBlank { app.phone },
                "tariffs" to app.tariffs,
                "blocked" to false,
                "approvedAt" to FieldValue.serverTimestamp()
            ),
            // Merge: a re-approved driver keeps the taxi park and document dates.
            com.google.firebase.firestore.SetOptions.merge()
        )
        batch.update(
            db.collection("driver_applications").document(app.uid),
            mapOf("status" to "approved", "reviewedAt" to FieldValue.serverTimestamp())
        )
        batch.commit().await()
        // The ОСАГО date from the application, so reminders work from day one (best effort).
        if (app.insuranceUntil.length == 10) {
            runCatching { db.collection("roles").document(app.uid).update("insuranceUntil", app.insuranceUntil).await() }
        }
        if (app.taxiLicenseUntil.length == 10) {
            runCatching { db.collection("roles").document(app.uid).update("taxiLicenseUntil", app.taxiLicenseUntil).await() }
        }
    }

    /** Owner sets the ОСАГО, техосмотр and taxi licence end dates of a driver ("ДД.ММ.ГГГГ" or empty). */
    suspend fun setDocDates(uid: String, insuranceUntil: String, inspectionUntil: String, taxiLicenseUntil: String): Result<Unit> = write("roles/$uid") {
        val dates = mutableMapOf<String, Any>("insuranceUntil" to insuranceUntil.take(10), "inspectionUntil" to inspectionUntil.take(10))
        dates["taxiLicenseUntil"] = taxiLicenseUntil.take(10)
        db.collection("roles").document(uid).update(dates).await()
    }

    /** Owner opens or closes tariffs of an approved driver (a new child seat, another car). */
    suspend fun setDriverTariffs(uid: String, tariffs: List<String>): Result<Unit> = write("roles/$uid") {
        db.collection("roles").document(uid).update("tariffs", tariffs.take(25)).await()
    }

    suspend fun reject(uid: String, reason: String): Result<Unit> = write("driver_applications/$uid") {
        db.collection("driver_applications").document(uid).update(
            mapOf(
                "status" to "rejected",
                "rejectReason" to reason.take(200),
                "reviewedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    fun observeDrivers(): Flow<List<OwnerDriver>> =
        db.collection("roles").whereEqualTo("role", "driver").limit(10000).snapshots()
            .map { qs ->
                qs.documents.map { d ->
                    @Suppress("UNCHECKED_CAST")
                    OwnerDriver(
                        uid = d.id,
                        name = d.getString("name").orEmpty(),
                        car = d.getString("car").orEmpty(),
                        plate = d.getString("plate").orEmpty(),
                        tariffs = (d.get("tariffs") as? List<String>).orEmpty(),
                        blocked = d.getBoolean("blocked") == true,
                        insuranceUntil = d.getString("insuranceUntil").orEmpty(),
                        inspectionUntil = d.getString("inspectionUntil").orEmpty(),
                        taxiLicenseUntil = d.getString("taxiLicenseUntil").orEmpty()
                    )
                }
            }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, "roles?role=driver")
                emit(emptyList())
            }

    /** Blocks or unblocks a driver: a blocked driver keeps the role record but can't take orders. */
    /** Debt of one driver: his completed rides and what he already paid. */
    suspend fun fetchDriverBalance(
        uid: String,
        commissionPercent: Int,
        goalTrips: Int,
        goalBonusSom: Int,
        taxPeriods: List<com.example.data.model.TaxPeriod> = emptyList(),
        history: List<com.example.data.model.CommissionPeriod> = emptyList()
    ): com.example.data.model.DriverBalance? = try {
        val rides = db.collection("rides").whereEqualTo("driverId", uid).whereEqualTo("status", RideStatus.COMPLETED)
            .limit(10000).get().await().documents.mapNotNull { SharedRide.from(it) }
        // Money the driver has taken out to a card (written by the server) lowers the account.
        val money = db.collection("driver_balances").document(uid).get().await()
        val paid = ((money.getLong("paidSom") ?: 0L) - (money.getLong("withdrawnSom") ?: 0L)).toInt()
        val intercity = db.collection("intercity_trips").whereEqualTo("driverId", uid).limit(10000).get().await()
            .documents.mapNotNull { IntercityTrip.from(it) }
        val park = parks.fetch(uid)
        com.example.data.model.DriverBalance.compute(rides, commissionPercent, goalTrips, goalBonusSom, paid, history)
            .copy(
                parkSom = com.example.data.model.DriverBalance.tax(rides, intercity, park),
                intercityCommissionSom = com.example.data.model.DriverBalance.intercityCommission(intercity, commissionPercent, history = history),
                taxSom = com.example.data.model.DriverBalance.tax(rides, intercity, taxPeriods)
            )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.LIST, "rides?driverId=$uid")
        null
    }

    /** Owner got money from the driver: add it to what the driver has paid. */
    suspend fun addDriverPayment(uid: String, amountSom: Int): Result<Unit> = write("driver_balances/$uid") {
        val balance = db.collection("driver_balances").document(uid)
        val batch = db.batch()
        batch.set(
            balance,
            mapOf("paidSom" to FieldValue.increment(amountSom.toLong()), "updatedAt" to FieldValue.serverTimestamp()),
            com.google.firebase.firestore.SetOptions.merge()
        )
        // The history of payments, one row each.
        batch.set(balance.collection("topups").document(), mapOf("amountSom" to amountSom, "createdAt" to FieldValue.serverTimestamp()))
        batch.commit().await()
    }

    suspend fun setBlocked(uid: String, blocked: Boolean): Result<Unit> = write("roles/$uid") {
        db.collection("roles").document(uid).update(
            // The owner's own block must not be lifted by a taxi park.
            mapOf("role" to if (blocked) "driver_blocked" else "driver", "blocked" to blocked, "blockedByPark" to FieldValue.delete())
        ).await()
    }

    fun observeBlockedDrivers(): Flow<List<OwnerDriver>> =
        db.collection("roles").whereEqualTo("role", "driver_blocked").limit(10000).snapshots()
            .map { qs ->
                qs.documents.map { d ->
                    @Suppress("UNCHECKED_CAST")
                    OwnerDriver(
                        uid = d.id,
                        name = d.getString("name").orEmpty(),
                        car = d.getString("car").orEmpty(),
                        plate = d.getString("plate").orEmpty(),
                        tariffs = (d.get("tariffs") as? List<String>).orEmpty(),
                        blocked = true
                    )
                }
            }
            .catch { e ->
                if (e is CancellationException) throw e
                emit(emptyList())
            }

    /** Rides created since [fromMillis] (today), for the owner's numbers. */
    fun observeRidesSince(fromMillis: Long): Flow<OwnerDayStats> =
        db.collection("rides")
            .whereGreaterThanOrEqualTo("createdAt", Timestamp(java.util.Date(fromMillis)))
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(10000)
            .snapshots()
            .map { qs ->
                val docs = qs.documents
                val done = docs.filter { it.getString("status") == RideStatus.COMPLETED }
                OwnerDayStats(
                    ridesTotal = docs.size,
                    ridesDone = done.size,
                    ridesCancelled = docs.count { it.getString("status") == RideStatus.CANCELLED },
                    revenueSom = done.sumOf { (it.getLong("priceSom") ?: 0L).toInt() },
                    topDrivers = done.groupBy { it.getString("driverName").orEmpty().ifBlank { "Без имени" } }
                        .map { (name, list) -> Triple(name, list.size, list.sumOf { (it.getLong("priceSom") ?: 0L).toInt() }) }
                        .sortedByDescending { it.second }
                        .take(5),
                    cancelReasons = docs.filter { it.getString("status") == RideStatus.CANCELLED }
                        .groupingBy { it.getString("cancelReason")?.takeIf { r -> r.isNotBlank() } ?: "Без причины" }
                        .eachCount().toList().sortedByDescending { it.second },
                    unserved = docs.filter {
                        it.getString("status") == RideStatus.CANCELLED && it.getString("driverId").isNullOrBlank()
                    }.mapNotNull { d ->
                        val lat = d.getDouble("pickupLat") ?: return@mapNotNull null
                        val lng = d.getDouble("pickupLng") ?: return@mapNotNull null
                        if (lat == 0.0 && lng == 0.0) null else com.example.data.model.GeoPoint(lat, lng)
                    },
                    rows = docs.map { d ->
                        OwnerRideRow(
                            createdAtMillis = d.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
                            city = d.getString("city").orEmpty(),
                            from = d.getString("pickupAddress").orEmpty(),
                            to = d.getString("dropoffAddress").orEmpty(),
                            tariff = d.getString("tariffName") ?: if (d.getString("serviceType") == "INTERCITY") "Межгород" else "Такси",
                            priceSom = (d.getLong("priceSom") ?: 0L).toInt(),
                            status = d.getString("status").orEmpty(),
                            payment = if (d.getString("paymentMethod") == "CARD") "Карта" else "Наличные/QR",
                            passenger = d.getString("passengerName").orEmpty(),
                            driver = d.getString("driverName").orEmpty()
                        )
                    }
                )
            }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, "rides?createdAt>=today")
                emit(OwnerDayStats())
            }

    private suspend fun write(path: String, block: suspend () -> Unit): Result<Unit> =
        try {
            block()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
}
