package com.example.data.firebase

import android.content.Context
import com.example.data.db.AndroidDb

/** Makes the picked picture small and saves it as the driver's payment QR. */
suspend fun PayQrRepository.save(context: Context, uri: android.net.Uri): Boolean {
    if (AndroidDb.uid() == null) return false
    return savePhoto(encodePhoto(context, uri) ?: return false)
}
