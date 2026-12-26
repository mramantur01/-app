package com.example.util

import androidx.compose.runtime.Composable
import com.example.data.db.PhoneContext
import com.example.data.firebase.PhotoRef

/** Opens the camera or the gallery for one photo. */
class PhotoTaker(val camera: () -> Unit, val gallery: () -> Unit)

/** [name]: how the file of a new picture begins. [onTaken] is not called when the person changes their mind. */
@Composable
expect fun rememberPhotoTaker(name: String, onTaken: (PhotoRef) -> Unit): PhotoTaker

/** The photo kept earlier at [address] (see [PhotoRef.toString]), or null when its file is gone. */
expect fun PhoneContext.photoAt(address: String): PhotoRef?

/** The file of the photo at [address] (see [PhotoRef.toString]), or null when it is gone. */
expect suspend fun PhoneContext.readPhoto(address: String): ByteArray?

/** Saves a picture that came as text (base64) to the phone's gallery under [name]. */
expect fun PhoneContext.saveToGallery(picture: String, name: String): Boolean
