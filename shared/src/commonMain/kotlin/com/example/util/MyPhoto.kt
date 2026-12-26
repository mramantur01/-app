package com.example.util

import com.example.data.db.PhoneContext
import com.example.data.firebase.PhotoRef

// The passenger's own picture. It stays on the phone.

/** The picture file, or null when there is none. */
expect fun MyData.photo(c: PhoneContext): ByteArray?

/** Copies a camera or gallery photo, made smaller. False when it cannot be read. */
expect fun MyData.savePhoto(c: PhoneContext, uri: PhotoRef): Boolean

expect fun MyData.deletePhoto(c: PhoneContext)
