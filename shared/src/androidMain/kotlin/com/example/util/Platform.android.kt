package com.example.util

import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

actual fun nowMillis(): Long = System.currentTimeMillis()

actual fun currentYear(): Int = Calendar.getInstance().get(Calendar.YEAR)

actual fun dayKey(millis: Long): Int {
    val c = Calendar.getInstance().apply { timeInMillis = millis }
    return c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR)
}

actual fun hourOfDay(millis: Long): Int = Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.HOUR_OF_DAY)

actual fun <K : Any, V : Any> concurrentMap(): MutableMap<K, V> = ConcurrentHashMap()

private val secure = java.security.SecureRandom()

actual fun secureRandomInt(bound: Int): Int = secure.nextInt(bound)

actual class OneAtATime {
    actual fun <T> alone(block: () -> T): T = synchronized(this) { block() }
}
