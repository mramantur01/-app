package com.example.util

import android.content.Context
import android.net.Uri
import com.example.data.model.GeoPoint
import com.example.data.model.RidePreferences
import java.io.File

/** The passenger's extra details. They stay on the phone; wishes and the second number go with an order. */
object MyData {
    private fun p(c: Context) = c.getSharedPreferences("my_data", Context.MODE_PRIVATE)

    fun text(c: Context, key: String): String = p(c).getString(key, "").orEmpty()
    fun setText(c: Context, key: String, value: String) = p(c).edit().putString(key, value.trim().take(60)).apply()

    /** Where "Home" or "Work" is on the map; it holds only for this very [address]. */
    fun placeOf(c: Context, home: Boolean, address: String): GeoPoint? =
        readPlace(p(c).getString(if (home) "place_home" else "place_work", "").orEmpty(), address)
    fun keepPlace(c: Context, home: Boolean, address: String, point: GeoPoint) =
        p(c).edit().putString(if (home) "place_home" else "place_work", placeLine(address, point)).apply()

    fun placeLine(address: String, point: GeoPoint): String = "${point.lat};${point.lng};$address"
    fun readPlace(line: String, address: String): GeoPoint? {
        val parts = line.split(";", limit = 3)
        if (parts.size < 3 || address.isBlank() || parts[2] != address) return null
        return GeoPoint(parts[0].toDoubleOrNull() ?: return null, parts[1].toDoubleOrNull() ?: return null)
    }

    /** The first order explains once how to put the pin on the map. */
    fun knowsPin(c: Context): Boolean = p(c).getBoolean("knows_pin", false)
    fun setKnowsPin(c: Context) = p(c).edit().putBoolean("knows_pin", true).apply()

    fun payByCard(c: Context): Boolean = p(c).getBoolean("pay_card", false)
    fun setPayByCard(c: Context, on: Boolean) = p(c).edit().putBoolean("pay_card", on).apply()

    fun preferences(c: Context): RidePreferences {
        val s = p(c)
        val d = RidePreferences()
        return RidePreferences(
            quietRide = s.getBoolean("quiet", d.quietRide), climateAc = s.getBoolean("ac", d.climateAc),
            luggageHelp = s.getBoolean("luggage", d.luggageHelp), petFriendly = s.getBoolean("pet", d.petFriendly),
            noSmoking = s.getBoolean("no_smoking", false), childSeat = s.getBoolean("child_seat", false),
            noCall = s.getBoolean("no_call", false), femaleDriver = s.getBoolean("female_driver", false),
            stroller = s.getBoolean("stroller", false), secondPhone = text(c, "second_phone")
        )
    }

    fun savePreferences(c: Context, v: RidePreferences) = p(c).edit()
        .putBoolean("quiet", v.quietRide).putBoolean("ac", v.climateAc)
        .putBoolean("luggage", v.luggageHelp).putBoolean("pet", v.petFriendly)
        .putBoolean("no_smoking", v.noSmoking).putBoolean("child_seat", v.childSeat)
        .putBoolean("no_call", v.noCall).putBoolean("female_driver", v.femaleDriver)
        .putBoolean("stroller", v.stroller).putString("second_phone", v.secondPhone)
        .apply()

    fun photo(c: Context): File = File(c.filesDir, "my_photo.jpg")

    /** Copies a camera or gallery photo, made smaller. False when it cannot be read. */
    fun savePhoto(c: Context, uri: Uri): Boolean = runCatching {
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
        photo(c).outputStream().use { upright.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }
    }.getOrDefault(false)
}
