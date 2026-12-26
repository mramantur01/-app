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

/** The upright picture with no side longer than [maxSide] pixels. */
internal fun UIImage.smaller(maxSide: Double): UIImage? {
    // The size in real pixels.
    val (width, height) = size.useContents { width * scale to height * scale }
    if (width <= 0 || height <= 0) return null
    val k = minOf(1.0, maxSide / maxOf(width, height))
    UIGraphicsBeginImageContextWithOptions(CGSizeMake(width * k, height * k), true, 1.0)
    drawInRect(CGRectMake(0.0, 0.0, width * k, height * k))
    val small = UIGraphicsGetImageFromCurrentImageContext()
    UIGraphicsEndImageContext()
    return small
}

actual suspend fun encodePhoto(context: PhoneContext, uri: PhotoRef): String? = withContext(Dispatchers.Default) {
    val photo = (uri as? PhotoFile)?.let { UIImage.imageWithContentsOfFile(it.path) } ?: return@withContext null
    val small = photo.smaller(1280.0)
    var quality = 0.6
    var data = UIImageJPEGRepresentation(small ?: return@withContext null, quality) ?: return@withContext null
    while (data.length > 450_000u && quality > 0.25) {
        quality -= 0.1
        data = UIImageJPEGRepresentation(small, quality) ?: return@withContext null
    }
    data.base64EncodedStringWithOptions(0u)
}
