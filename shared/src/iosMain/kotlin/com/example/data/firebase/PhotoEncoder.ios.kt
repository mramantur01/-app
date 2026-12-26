@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.data.firebase

import com.example.data.db.PhoneContext
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.base64EncodedStringWithOptions
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation

actual abstract class PhotoRef {
    actual abstract override fun toString(): String
}

/** A photo saved as a file on the phone. */
class PhotoFile(val path: String) : PhotoRef() {
    override fun toString(): String = path
}

actual suspend fun encodePhoto(context: PhoneContext, uri: PhotoRef): String? = withContext(Dispatchers.Default) {
    val photo = (uri as? PhotoFile)?.let { UIImage.imageWithContentsOfFile(it.path) } ?: return@withContext null
    // The size in real pixels.
    val (width, height) = photo.size.useContents { width * photo.scale to height * photo.scale }
    if (width <= 0 || height <= 0) return@withContext null
    val scale = minOf(1.0, 1280.0 / maxOf(width, height))
    UIGraphicsBeginImageContextWithOptions(CGSizeMake(width * scale, height * scale), true, 1.0)
    photo.drawInRect(CGRectMake(0.0, 0.0, width * scale, height * scale))
    val small = UIGraphicsGetImageFromCurrentImageContext()
    UIGraphicsEndImageContext()
    var quality = 0.6
    var data = UIImageJPEGRepresentation(small ?: return@withContext null, quality) ?: return@withContext null
    while (data.length > 450_000u && quality > 0.25) {
        quality -= 0.1
        data = UIImageJPEGRepresentation(small, quality) ?: return@withContext null
    }
    data.base64EncodedStringWithOptions(0u)
}
