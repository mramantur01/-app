package com.example.util

import com.example.data.firebase.PhotoRef
import com.example.data.db.PhoneContext
import android.content.Context
import java.io.File

private fun file(c: Context): File = File(c.filesDir, "my_photo.jpg")

actual fun MyData.photo(c: PhoneContext): ByteArray? = file(c).takeIf { it.exists() }?.readBytes()

actual fun MyData.deletePhoto(c: PhoneContext) { file(c).delete() }

actual fun MyData.savePhoto(c: PhoneContext, uri: PhotoRef): Boolean = runCatching {
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    c.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 900) sample *= 2
    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = c.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts) } ?: return false
    val turn = c.contentResolver.openInputStream(uri)?.use {
        when (android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    } ?: 0f
    val upright = if (turn == 0f) bitmap else android.graphics.Bitmap.createBitmap(
        bitmap, 0, 0, bitmap.width, bitmap.height, android.graphics.Matrix().apply { postRotate(turn) }, true
    )
    file(c).outputStream().use { upright.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }
}.getOrDefault(false)
