package com.example.data.firebase

import com.example.data.db.Db
import com.example.data.db.ServerTime

/** The bank QR a driver loads (a screenshot from MBank, O!Деньги…); passengers scan it to pay. Not the account top-up QR. */
class PayQrRepository(private val db: Db, private val uid: () -> String?) {
    /** [photo] is the picture already made small and turned into text (each app does that its own way). */
    suspend fun savePhoto(photo: String): Boolean {
        val me = uid() ?: return false
        return runCatching {
            db.collection("driver_pay_qr").document(me).set(mapOf("data" to photo, "updatedAt" to ServerTime))
        }.isSuccess
    }

    suspend fun fetch(driverId: String): String? = runCatching {
        db.collection("driver_pay_qr").document(driverId).get().getString("data")
    }.getOrNull()

    suspend fun delete(): Boolean {
        val me = uid() ?: return false
        return runCatching { db.collection("driver_pay_qr").document(me).delete() }.isSuccess
    }
}
