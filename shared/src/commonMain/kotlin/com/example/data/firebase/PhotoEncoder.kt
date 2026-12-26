package com.example.data.firebase

import com.example.data.db.PhoneContext

/** A photo the person took or picked. On Android it is the Uri. */
expect abstract class PhotoRef {
    /** Its address on the phone. */
    abstract override fun toString(): String
}

/** Shrinks a camera photo to max 1280 px and JPEG ~60% so it fits a Firestore document. Null when it cannot be read. */
expect suspend fun encodePhoto(context: PhoneContext, uri: PhotoRef): String?
