package com.example.util

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.io.encoding.Base64

/** The picture from a JPEG or PNG file, made smaller so that no side is much longer than [maxSide]. */
internal expect fun decodeImage(bytes: ByteArray, maxSide: Int): ImageBitmap?

private val base64 = Base64.Mime.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL)

/**
 * Photos arrive as text. Decoding them whole on the main thread froze the screen ("not responding"),
 * so it happens in the background and the picture is made smaller to the size that is really shown.
 */
object PhotoDecode {
    fun sampled(data: String, maxSide: Int = 720): ImageBitmap? = runCatching { decodeImage(base64.decode(data), maxSide) }.getOrNull()

    suspend fun sampledAsync(data: String, maxSide: Int = 720): ImageBitmap? =
        withContext(Dispatchers.Default) { sampled(data, maxSide) }
}
