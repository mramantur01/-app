package com.example.data.firebase

import android.content.Context
import android.net.Uri
import com.example.R
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/** The bank QR a driver loads (a screenshot from MBank, O!Деньги…); passengers scan it to pay. Not the account top-up QR. */
class PayQrRepository(private val context: Context) {
    private val db get() = FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))
    private val uid get() = FirebaseAuth.getInstance().currentUser?.uid

    suspend fun save(uri: Uri): Boolean {
        val me = uid ?: return false
        val data = RegistrationRepository(context).encodePhoto(uri) ?: return false
        return runCatching {
            db.collection("driver_pay_qr").document(me).set(mapOf("data" to data, "updatedAt" to FieldValue.serverTimestamp())).await()
        }.isSuccess
    }

    suspend fun fetch(driverId: String): String? = runCatching {
        db.collection("driver_pay_qr").document(driverId).get().await().getString("data")
    }.getOrNull()

    suspend fun delete(): Boolean {
        val me = uid ?: return false
        return runCatching { db.collection("driver_pay_qr").document(me).delete().await() }.isSuccess
    }
}
