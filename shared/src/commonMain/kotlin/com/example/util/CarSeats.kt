package com.example.util

import com.example.data.db.PhoneContext
import com.example.data.db.keyValues

/** How many passengers the driver's car takes (the front seat included). 7 until the driver says otherwise. */
object CarSeats {
    const val DEFAULT = 7
    val CHOICES = listOf(4, 5, 6, 7)
    private fun prefs(context: PhoneContext) = context.keyValues("kgtaxi_car")
    fun isSet(context: PhoneContext): Boolean = prefs(context).getInt("seats", 0) in CHOICES
    fun get(context: PhoneContext): Int = prefs(context).getInt("seats", 0).takeIf { it in CHOICES } ?: DEFAULT
    fun set(context: PhoneContext, seats: Int) { if (seats in CHOICES) prefs(context).edit().putInt("seats", seats).apply() }
}
