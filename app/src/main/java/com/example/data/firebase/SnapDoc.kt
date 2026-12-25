package com.example.data.firebase

import com.example.data.db.ADoc
import com.example.data.db.DocRef
import com.example.data.db.fromNative
import com.google.firebase.firestore.DocumentSnapshot

/** An Android Firestore document seen through the shared [Doc]. */
class SnapDoc(private val s: DocumentSnapshot) : Doc {
    override val id: String get() = s.id
    override fun exists(): Boolean = s.exists()
    override fun getString(field: String): String? = s.getString(field)
    override fun getLong(field: String): Long? = s.getLong(field)
    override fun getDouble(field: String): Double? = s.getDouble(field)
    override fun getBoolean(field: String): Boolean? = s.getBoolean(field)
    override fun get(field: String): Any? = fromNative(s.get(field))
    override fun getMillis(field: String, estimate: Boolean): Long? =
        (if (estimate) s.getTimestamp(field, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) else s.getTimestamp(field))?.toDate()?.time
    override val fromCache: Boolean get() = s.metadata.isFromCache
    override val hasPendingWrites: Boolean get() = s.metadata.hasPendingWrites()
    override val ref: DocRef get() = ADoc(s.reference)
}

fun SharedRide.Companion.from(snap: DocumentSnapshot): SharedRide? = from(SnapDoc(snap))
fun IntercityTrip.Companion.from(d: DocumentSnapshot): IntercityTrip? = from(SnapDoc(d))
fun RideOffer.Companion.from(d: DocumentSnapshot): RideOffer? = from(SnapDoc(d))
fun TripRequest.Companion.from(d: DocumentSnapshot): TripRequest? = from(SnapDoc(d))
