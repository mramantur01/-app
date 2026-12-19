package com.example.util

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Photos arrive as text. Decoding them whole on the main thread froze the screen ("not responding"),
 * so it happens in the background and the picture is made smaller to the size that is really shown.
 */
object PhotoDecode {
    fun sampled(data: String, maxSide: Int = 720): ImageBitmap? = runCatching {
        val bytes = Base64.decode(data, Base64.DEFAULT)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxSide || bounds.outHeight / (sample * 2) >= maxSide) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
    }.getOrNull()

    suspend fun sampledAsync(data: String, maxSide: Int = 720): ImageBitmap? =
        withContext(Dispatchers.Default) { sampled(data, maxSide) }
}
