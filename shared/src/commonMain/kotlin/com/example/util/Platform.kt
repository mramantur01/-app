package com.example.util

import kotlin.math.abs
import kotlin.math.roundToLong

/** Milliseconds since 1970, on any phone. */
expect fun nowMillis(): Long

/** This year on the phone's calendar. */
expect fun currentYear(): Int

/** year * 1000 + day of the year, in the phone's time zone: one number per calendar day. */
expect fun dayKey(millis: Long): Int

/** 0..23, in the phone's time zone. */
expect fun hourOfDay(millis: Long): Int

/** A random number in 0 until [bound] that cannot be guessed (for share links). */
expect fun secureRandomInt(bound: Int): Int

/** A map that several threads may read and fill at once. */
expect fun <K : Any, V : Any> concurrentMap(): MutableMap<K, V>

/** A lock: what runs under the same one never runs twice at once. */
expect class OneAtATime() {
    fun <T> alone(block: () -> T): T
}

/** 12.5 -> "12.50" for decimals = 2. Always a dot, like Locale.US. */
fun Double.fixed(decimals: Int): String {
    var factor = 1L
    repeat(decimals) { factor *= 10 }
    val scaled = (abs(this) * factor).roundToLong()
    val whole = scaled / factor
    val sign = if (this < 0 && scaled != 0L) "-" else ""
    if (decimals == 0) return "$sign$whole"
    val frac = (scaled % factor).toString().padStart(decimals, '0')
    return "$sign$whole.$frac"
}

/** 7 -> "07". */
fun Int.pad2(): String = toString().padStart(2, '0')
