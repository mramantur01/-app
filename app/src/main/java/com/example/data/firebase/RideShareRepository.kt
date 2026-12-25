package com.example.data.firebase

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/**
 * ride_shares/{token}: what loved ones see on the tracking page (site track.html?t=token).
 * Only the passenger writes it; anyone with the long random token can read that one document.
 * No phone numbers and no passenger name.
 */
class RideShareRepository(
    context: Context,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val shares = FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))
        .collection("ride_shares")

    suspend fun write(token: String, ride: SharedRide, etaMin: Int): Result<Unit> = runCatching {
        val me = auth.currentUser?.uid ?: error("not signed in")
        val data = mutableMapOf<String, Any>(
            "passengerId" to me,
            "status" to ride.status,
            "city" to ride.city.take(50),
            "pickupAddress" to ride.pickupAddress.take(200),
            "dropoffAddress" to ride.dropoffAddress.take(200),
            "pickupLat" to ride.pickupLat,
            "pickupLng" to ride.pickupLng,
            "dropoffLat" to ride.dropoffLat,
            "dropoffLng" to ride.dropoffLng,
            "driverName" to ride.driverName.orEmpty().substringBefore(' ').take(40),
            "driverCar" to ride.driverCar.orEmpty().take(80),
            "driverPlate" to ride.driverPlate.orEmpty().take(20),
            "etaMin" to etaMin.coerceIn(0, 600),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val lat = ride.driverLat
        val lng = ride.driverLng
        if (lat != null && lng != null) {
            data["driverLat"] = lat
            data["driverLng"] = lng
        }
        shares.document(token).set(data).await()
        Unit
    }

    companion object {
        private const val ALPHABET = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        const val TRACK_URL = "https://mramantur-site.vercel.app/track.html?t="

        fun newToken(): String {
            val rnd = java.security.SecureRandom()
            return (1..22).map { ALPHABET[rnd.nextInt(ALPHABET.length)] }.joinToString("")
        }
    }
}
