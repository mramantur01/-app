package com.example.data.firebase

import com.example.data.db.Cloud
import com.example.data.db.ServerTime
import com.example.util.AppKind

/**
 * Tells the server where to send this person's pushes: [token] is the phone's address. The two apps write to
 * different places (passenger: device_tokens/{uid}, driver: driver_tokens/{uid}), so one account using both
 * does not overwrite its own address. Throws when it could not be written.
 */
suspend fun savePushAddress(token: String, city: String, driverOnline: Boolean) {
    val uid = Cloud.accounts.uid ?: return
    Cloud.database().collection(if (AppKind.isDriver) "driver_tokens" else "device_tokens").document(uid).set(
        mapOf(
            "userId" to uid,
            "token" to token,
            "city" to city.take(50),
            "driverOnline" to driverOnline,
            "updatedAt" to ServerTime
        )
    )
}
