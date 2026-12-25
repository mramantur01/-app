package com.example.data.firebase

import com.example.data.db.Db
import com.example.data.db.ServerTime
import com.example.data.model.GeoPoint
import com.example.data.model.KgGeoCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/** A place where free cars wait in line: airport, railway station. */
data class QueueSpot(val id: String, val nameRu: String, val nameKg: String, val point: GeoPoint, val radiusKm: Double)

object QueueSpots {
    val all = listOf(
        QueueSpot("manas", "Аэропорт Манас", "Манас аэропорту", GeoPoint(43.0613, 74.4776), 1.5),
        QueueSpot("osh_airport", "Аэропорт Ош", "Ош аэропорту", GeoPoint(40.6090, 72.7933), 1.2),
        QueueSpot("bishkek2", "Вокзал Бишкек-2", "Бишкек-2 вокзалы", GeoPoint(42.8644, 74.6055), 0.5)
    )

    fun at(point: GeoPoint): QueueSpot? = all.firstOrNull { KgGeoCatalog.haversineKm(point, it.point) <= it.radiusKm }
}

data class QueueEntry(val uid: String, val joinedAtMillis: Long, val updatedAtMillis: Long)

/** driver_queue/{uid}: which line the free driver stands in and since when. */
class DriverQueueRepository(db: Db, private val uid: () -> String?) {
    private val queue = db.collection("driver_queue")

    private val me: String? get() = uid()

    suspend fun join(spotId: String): Result<Unit> = runCatching {
        val uid = me ?: error("not signed in")
        runCatching { queue.document(uid).delete() }
        queue.document(uid).set(
            mapOf("spot" to spotId, "joinedAt" to ServerTime, "updatedAt" to ServerTime)
        )
        Unit
    }

    /** "I am still here": entries without it for 3 minutes drop out of the line. */
    suspend fun beat(): Result<Unit> = runCatching {
        val uid = me ?: error("not signed in")
        queue.document(uid).update("updatedAt", ServerTime)
        Unit
    }

    suspend fun leave(): Result<Unit> = runCatching {
        val uid = me ?: error("not signed in")
        queue.document(uid).delete()
        Unit
    }

    fun observe(spotId: String): Flow<List<QueueEntry>> =
        queue.whereEqualTo("spot", spotId).snapshots()
            .map { qs ->
                qs.documents.map { d ->
                    QueueEntry(
                        d.id,
                        d.getMillis("joinedAt", estimate = true) ?: 0L,
                        d.getMillis("updatedAt", estimate = true) ?: 0L
                    )
                }
            }
            .catch { emit(emptyList()) }
}
