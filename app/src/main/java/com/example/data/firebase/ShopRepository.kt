package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.MenuItem
import com.example.data.model.Shop
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull

/** Where a venue order stands. */
data class OrderStep(val status: String, val readyMin: Int, val reason: String, val shopId: String)

/** Cafes and shops of one city. Nothing to show (or no access yet) simply means an empty list. */
class ShopRepository(context: Context) {
    private val db = FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))
    private val col = db.collection("shops")
    private val orders = db.collection("shop_orders")

    /** The venue's copy of an order: what to cook and the courier's number for it, nothing about the customer. */
    fun placeOrder(shopId: String, rideId: String, passengerId: String, passengerName: String, number: String, items: String, totalSom: Int) {
        orders.document(rideId).set(
            mapOf(
                "shopId" to shopId, "passengerId" to passengerId, "passengerName" to passengerName.trim().substringBefore(' ').take(30), "number" to number, "items" to items,
                "totalSom" to totalSom, "status" to "new", "createdAt" to FieldValue.serverTimestamp()
            )
        )
    }

    /** What the venue says about this order: its step, the cooking time and the reason of a refusal. */
    fun observeOrder(rideId: String): Flow<OrderStep> = orders.document(rideId).snapshots()
        .mapNotNull { d ->
            d.getString("status")?.let { OrderStep(it, d.getLong("readyMin")?.toInt() ?: 0, d.getString("reason").orEmpty(), d.getString("shopId").orEmpty()) }
        }
        .catch { e -> if (e is CancellationException) throw e }

    /** One mark per delivered order; the rules check that this customer really got it. */
    fun rate(rideId: String, shopId: String, city: String, stars: Int) {
        db.collection("shop_ratings").document(rideId)
            .set(mapOf("shopId" to shopId, "city" to city, "stars" to stars, "createdAt" to FieldValue.serverTimestamp()))
    }

    /** Average mark and number of marks of every venue of the city. */
    fun observeRatings(city: String): Flow<Map<String, Pair<Double, Int>>> =
        db.collection("shop_ratings").whereEqualTo("city", city).limit(2000).snapshots()
            .map { qs ->
                qs.documents.mapNotNull { d -> d.getString("shopId")?.let { id -> d.getLong("stars")?.let { id to it.toInt() } } }
                    .groupBy({ it.first }, { it.second })
                    .mapValues { (_, stars) -> stars.average() to stars.size }
            }
            .catch { e ->
                if (e is CancellationException) throw e
                emit(emptyMap())
            }

    /** The courier has picked the order up. */
    fun onTheWay(rideId: String) {
        orders.document(rideId).update("status", "onway")
    }

    /** The courier's photo at the door; then the venue sees the order as delivered. Both wait for the network if there is none. */
    fun delivered(rideId: String, driverId: String, photo: String) {
        db.collection("delivery_photos").document(rideId)
            .set(mapOf("driverId" to driverId, "data" to photo, "createdAt" to FieldValue.serverTimestamp()))
        // Refused (and harmless) for a delivery that was not ordered from a venue.
        orders.document(rideId).update("status", "delivered")
    }

    /** Tells the venue not to cook. For a ride without a venue there is no such record and the write is refused. */
    fun cancelOrder(rideId: String) {
        orders.document(rideId).update("status", "cancelled")
    }

    fun observe(city: String): Flow<List<Shop>> =
        col.whereEqualTo("city", city).whereEqualTo("approved", true).limit(100).snapshots()
            .map { qs ->
                qs.documents.mapNotNull { d ->
                    if (d.getBoolean("active") == false) return@mapNotNull null
                    val menu = (d.get("menu") as? List<*>).orEmpty().mapNotNull { row ->
                        val m = row as? Map<*, *> ?: return@mapNotNull null
                        val name = (m["name"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        val left = (m["qty"] as? Number)?.toInt() ?: 0
                        // Run out: not shown at all.
                        if (left <= 0) return@mapNotNull null
                        MenuItem(name, (m["price"] as? Number)?.toInt()?.coerceAtLeast(0) ?: 0, left)
                    }
                    Shop(
                        id = d.id,
                        name = d.getString("name").orEmpty(),
                        kind = d.getString("kind").orEmpty(),
                        city = d.getString("city").orEmpty(),
                        address = d.getString("address").orEmpty(),
                        hours = d.getString("hours").orEmpty(),
                        menu = menu,
                        point = d.getDouble("lat")?.let { lat -> d.getDouble("lng")?.let { lng -> com.example.data.model.GeoPoint(lat, lng) } }
                    )
                }.sortedBy { it.name }
            }
            .catch { e ->
                if (e is CancellationException) throw e
                emit(emptyList())
            }
}
