package com.example.data.firebase

import android.content.Context
import android.content.SharedPreferences
import com.example.R
import com.example.data.model.ParkRate
import com.example.data.model.ParkSpan
import com.example.data.model.TaxPeriod
import com.example.data.model.TaxiParks
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/** The taxi park share of one driver's orders. */
class TaxiParkRepository(context: Context) {
    private val db = FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))

    private fun spans(role: DocumentSnapshot): List<ParkSpan> =
        (role.get("parkSpans") as? List<*>).orEmpty().mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val park = m["park"] as? String ?: return@mapNotNull null
            ParkSpan(park, (m["from"] as? Number)?.toLong() ?: 0L, (m["to"] as? Number)?.toLong() ?: 0L)
        }

    private fun rate(d: DocumentSnapshot) = ParkRate(
        d.getTimestamp("from")?.toDate()?.time ?: System.currentTimeMillis(),
        d.getLong("percent")?.toInt() ?: 0
    )

    /** Names of the parks that work now, for the driver's registration; empty when none or when the list cannot be read. */
    suspend fun activeNames(): List<String> =
        runCatching {
            db.collection("parks").whereEqualTo("active", true).limit(100).get().await()
                .documents.mapNotNull { it.getString("name")?.trim()?.takeIf { n -> n.isNotEmpty() } }.distinct().sorted()
        }.getOrDefault(emptyList())

    private fun rates(park: String) = db.collection("parks").document(park).collection("rates")

    /** Follows both the driver's park and the park's percent. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(uid: String): Flow<List<TaxPeriod>> =
        db.collection("roles").document(uid).snapshots()
            .map { spans(it) }
            .flatMapLatest { mine ->
                val parks = mine.map { it.park }.distinct()
                if (parks.isEmpty()) flowOf(emptyList())
                else combine(parks.map { park -> rates(park).snapshots().map { qs -> park to qs.documents.map(::rate) } }) { all ->
                    TaxiParks.periods(mine, all.toMap())
                }
            }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.GET, "roles/$uid/park")
            }

    /** The park the driver is in now, or empty. */
    fun parkId(uid: String): Flow<String> =
        db.collection("roles").document(uid).snapshots()
            .map { it.getString("parkId").orEmpty() }
            .distinctUntilChanged()
            .catch { e ->
                if (e is CancellationException) throw e
                emit("")
            }

    /**
     * While the driver is in a park, keeps park_rides/ copies of the driver's orders up to date.
     * The copies have no passenger name or phone. [sent] remembers what is already written.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun mirrorRides(uid: String, sent: SharedPreferences): Flow<Unit> =
        db.collection("roles").document(uid).snapshots()
            .map { it.getString("parkId").orEmpty() }
            .distinctUntilChanged()
            .flatMapLatest { park ->
                if (park.isEmpty()) emptyFlow()
                else db.collection("rides").whereEqualTo("driverId", uid)
                    .orderBy("createdAt", Query.Direction.DESCENDING).limit(100)
                    .snapshots().map { copy(it, sent) }
            }
            .catch { e ->
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, "park_rides")
            }

    private fun copy(rides: QuerySnapshot, sent: SharedPreferences) {
        if (rides.metadata.isFromCache || rides.metadata.hasPendingWrites()) return
        val seen = HashSet<String>()
        for (d in rides.documents) {
            seen += d.id
            val status = d.getString("status") ?: continue
            val createdAt = d.getTimestamp("createdAt") ?: continue
            val price = d.getLong("priceSom") ?: continue
            val payment = d.getString("paymentMethod") ?: "CASH"
            val paidOnline = d.getBoolean("paidOnline") == true
            val mark = "$status|$price|$payment" + if (paidOnline) "|paid" else ""
            if (sent.getString(d.id, null) == mark) continue
            db.collection("park_rides").document(d.id).set(
                listOfNotNull(
                    ("paidOnline" to true).takeIf { paidOnline },
                    "driverId" to d.getString("driverId"),
                    "status" to status,
                    "priceSom" to price,
                    "paymentMethod" to payment,
                    "pickupAddress" to d.getString("pickupAddress"),
                    "dropoffAddress" to d.getString("dropoffAddress"),
                    "createdAt" to createdAt
                ).toMap()
            ).addOnSuccessListener { sent.edit().putString(d.id, mark).apply() }
        }
        // An unfinished order that is no longer this driver's: remove its copy.
        sent.all.forEach { (id, mark) ->
            if (id !in seen && (mark as? String)?.substringBefore('|') !in setOf("COMPLETED", "CANCELLED")) {
                db.collection("park_rides").document(id).delete()
                sent.edit().remove(id).apply()
            }
        }
    }

    /** One reading, for the owner panel. */
    suspend fun fetch(uid: String): List<TaxPeriod> {
        val mine = spans(db.collection("roles").document(uid).get().await())
        val byPark = mine.map { it.park }.distinct().associateWith { park -> rates(park).get().await().documents.map(::rate) }
        return TaxiParks.periods(mine, byPark)
    }
}
