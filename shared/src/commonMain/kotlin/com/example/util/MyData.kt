package com.example.util

import com.example.data.db.PhoneContext
import com.example.data.db.keyValues

import com.example.data.model.GeoPoint
import com.example.data.model.RidePreferences

/** The passenger's extra details. They stay on the phone; wishes and the second number go with an order. */
object MyData {
    private fun p(c: PhoneContext) = c.keyValues("my_data")

    fun text(c: PhoneContext, key: String): String = p(c).getString(key, "").orEmpty()
    fun setText(c: PhoneContext, key: String, value: String) = p(c).edit().putString(key, value.trim().take(60)).apply()

    /** Where "Home" or "Work" is on the map; it holds only for this very [address]. */
    fun placeOf(c: PhoneContext, home: Boolean, address: String): GeoPoint? =
        readPlace(p(c).getString(if (home) "place_home" else "place_work", "").orEmpty(), address)
    fun keepPlace(c: PhoneContext, home: Boolean, address: String, point: GeoPoint) =
        p(c).edit().putString(if (home) "place_home" else "place_work", placeLine(address, point)).apply()

    fun placeLine(address: String, point: GeoPoint): String = "${point.lat};${point.lng};$address"
    fun readPlace(line: String, address: String): GeoPoint? {
        val parts = line.split(";", limit = 3)
        if (parts.size < 3 || address.isBlank() || parts[2] != address) return null
        return GeoPoint(parts[0].toDoubleOrNull() ?: return null, parts[1].toDoubleOrNull() ?: return null)
    }

    /** The first order explains once how to put the pin on the map. */
    fun knowsPin(c: PhoneContext): Boolean = p(c).getBoolean("knows_pin", false)
    fun setKnowsPin(c: PhoneContext) = p(c).edit().putBoolean("knows_pin", true).apply()

    fun payByCard(c: PhoneContext): Boolean = p(c).getBoolean("pay_card", false)
    fun setPayByCard(c: PhoneContext, on: Boolean) = p(c).edit().putBoolean("pay_card", on).apply()

    fun preferences(c: PhoneContext): RidePreferences {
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

    fun savePreferences(c: PhoneContext, v: RidePreferences) = p(c).edit()
        .putBoolean("quiet", v.quietRide).putBoolean("ac", v.climateAc)
        .putBoolean("luggage", v.luggageHelp).putBoolean("pet", v.petFriendly)
        .putBoolean("no_smoking", v.noSmoking).putBoolean("child_seat", v.childSeat)
        .putBoolean("no_call", v.noCall).putBoolean("female_driver", v.femaleDriver)
        .putBoolean("stroller", v.stroller).putString("second_phone", v.secondPhone)
        .apply()
}
