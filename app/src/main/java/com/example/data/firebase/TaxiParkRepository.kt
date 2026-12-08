package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.ParkRate
import com.example.data.model.ParkSpan
import com.example.data.model.TaxPeriod
import com.example.data.model.TaxiParks
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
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

    /** One reading, for the owner panel. */
    suspend fun fetch(uid: String): List<TaxPeriod> {
        val mine = spans(db.collection("roles").document(uid).get().await())
        val byPark = mine.map { it.park }.distinct().associateWith { park -> rates(park).get().await().documents.map(::rate) }
        return TaxiParks.periods(mine, byPark)
    }
}
