package com.example.util

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import org.jetbrains.skia.SamplingMode
import kotlin.math.max

internal actual fun decodeImage(bytes: ByteArray, maxSide: Int): ImageBitmap? {
    val image = Image.makeFromEncoded(bytes)
    val longest = max(image.width, image.height)
    if (longest <= maxSide) return image.toComposeImageBitmap()
    val small = Bitmap()
    small.allocN32Pixels(max(1, image.width * maxSide / longest), max(1, image.height * maxSide / longest))
    val pixels = small.peekPixels() ?: return image.toComposeImageBitmap()
    image.scalePixels(pixels, SamplingMode.LINEAR, false)
    return Image.makeFromBitmap(small).toComposeImageBitmap()
}
