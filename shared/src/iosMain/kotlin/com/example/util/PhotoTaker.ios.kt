@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.example.data.db.PhoneContext
import com.example.data.firebase.PhotoFile
import com.example.data.firebase.PhotoRef
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSDataBase64DecodingIgnoreUnknownCharacters
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UIImageWriteToSavedPhotosAlbum
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.darwin.NSObject
import platform.posix.memcpy

/** Gets the photo from the phone's camera or gallery window and keeps it as a file. */
private class OnePhoto(private val name: String, private val onTaken: (PhotoRef) -> Unit) :
    NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {

    fun open(from: UIImagePickerControllerSourceType) {
        if (!UIImagePickerController.isSourceTypeAvailable(from)) return
        val window = UIImagePickerController()
        window.sourceType = from
        window.delegate = this
        frontScreen()?.presentViewController(window, animated = true, completion = null)
    }

    override fun imagePickerController(picker: UIImagePickerController, didFinishPickingMediaWithInfo: Map<Any?, *>) {
        picker.dismissViewControllerAnimated(true, completion = null)
        val photo = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage ?: return
        val path = NSTemporaryDirectory() + "${name}_${nowMillis()}.jpg"
        if (UIImageJPEGRepresentation(photo, 0.9)?.writeToFile(path, atomically = true) == true) onTaken(PhotoFile(path))
    }

    override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
        picker.dismissViewControllerAnimated(true, completion = null)
    }
}

@Composable
actual fun rememberPhotoTaker(name: String, onTaken: (PhotoRef) -> Unit): PhotoTaker {
    val done = rememberUpdatedState(onTaken)
    val one = remember(name) { OnePhoto(name) { done.value(it) } }
    return remember(one) {
        PhotoTaker(
            camera = { one.open(UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera) },
            gallery = { one.open(UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypePhotoLibrary) }
        )
    }
}

actual fun PhoneContext.photoAt(address: String): PhotoRef? =
    if (NSFileManager.defaultManager.fileExistsAtPath(address)) PhotoFile(address) else null

actual suspend fun PhoneContext.readPhoto(address: String): ByteArray? = withContext(Dispatchers.Default) {
    fileBytes(address)
}

/** The whole file, or null when there is none. */
internal fun fileBytes(path: String): ByteArray? {
    val data = NSData.dataWithContentsOfFile(path) ?: return null
    return ByteArray(data.length.toInt()).also { all -> if (all.isNotEmpty()) all.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) } }
}

actual fun PhoneContext.saveToGallery(picture: String, name: String): Boolean {
    val data = NSData.create(base64EncodedString = picture, options = NSDataBase64DecodingIgnoreUnknownCharacters) ?: return false
    UIImageWriteToSavedPhotosAlbum(UIImage.imageWithData(data) ?: return false, null, null, null)
    return true
}
