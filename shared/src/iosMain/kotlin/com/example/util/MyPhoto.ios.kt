@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.util

import com.example.data.db.PhoneContext
import com.example.data.firebase.PhotoFile
import com.example.data.firebase.PhotoRef
import com.example.data.firebase.smaller
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask
import platform.Foundation.writeToFile
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation

private val path: String get() = "${NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true).first()}/my_photo.jpg"

actual fun MyData.photo(c: PhoneContext): ByteArray? = fileBytes(path)

actual fun MyData.savePhoto(c: PhoneContext, uri: PhotoRef): Boolean {
    val photo = (uri as? PhotoFile)?.let { UIImage.imageWithContentsOfFile(it.path) }?.smaller(900.0) ?: return false
    return UIImageJPEGRepresentation(photo, 0.85)?.writeToFile(path, atomically = true) == true
}

actual fun MyData.deletePhoto(c: PhoneContext) { NSFileManager.defaultManager.removeItemAtPath(path, error = null) }
