package com.example.data.firebase

import com.example.data.db.Cloud
import com.example.data.db.PhoneContext

/** Makes the picked picture small and saves it as the driver's payment QR. */
suspend fun PayQrRepository.save(context: PhoneContext, uri: PhotoRef): Boolean {
    if (Cloud.accounts.uid == null) return false
    return savePhoto(encodePhoto(context, uri) ?: return false)
}
