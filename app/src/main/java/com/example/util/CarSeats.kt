package com.example.util

import android.content.Context

/** How many passengers the driver's car takes (the front seat included). 7 until the driver says otherwise. */
object CarSeats {
    const val DEFAULT = 7
    val CHOICES = listOf(4, 5, 6, 7)
    private fun prefs(context: Context) = context.getSharedPreferences("kgtaxi_car", Context.MODE_PRIVATE)
    fun isSet(context: Context): Boolean = prefs(context).getInt("seats", 0) in CHOICES
    fun get(context: Context): Int = prefs(context).getInt("seats", 0).takeIf { it in CHOICES } ?: DEFAULT
    fun set(context: Context, seats: Int) { if (seats in CHOICES) prefs(context).edit().putInt("seats", seats).apply() }
}
