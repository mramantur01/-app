package com.example.util

import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitHour
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSDate
import platform.Foundation.NSRecursiveLock
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.timeIntervalSince1970
import platform.posix.arc4random_uniform

actual fun nowMillis(): Long = (NSDate().timeIntervalSince1970 * 1000).toLong()

actual fun currentYear(): Int = gregorian.component(NSCalendarUnitYear, fromDate = NSDate()).toInt()

actual fun dayKey(millis: Long): Int {
    val date = NSDate.dateWithTimeIntervalSince1970(millis / 1000.0)
    val cal = gregorian
    val year = cal.component(NSCalendarUnitYear, fromDate = date).toInt()
    val day = cal.ordinalityOfUnit(NSCalendarUnitDay, inUnit = NSCalendarUnitYear, forDate = date).toInt()
    return year * 1000 + day
}

actual fun hourOfDay(millis: Long): Int =
    gregorian.component(NSCalendarUnitHour, fromDate = NSDate.dateWithTimeIntervalSince1970(millis / 1000.0)).toInt()

actual fun <K : Any, V : Any> concurrentMap(): MutableMap<K, V> = LockedMap()

/** A plain map behind one lock, enough for small caches. */
private class LockedMap<K : Any, V : Any> : AbstractMutableMap<K, V>() {
    private val lock = NSRecursiveLock()
    private val inner = HashMap<K, V>()
    private inline fun <T> locked(block: () -> T): T { lock.lock(); try { return block() } finally { lock.unlock() } }
    override val entries: MutableSet<MutableMap.MutableEntry<K, V>> get() = locked { HashMap(inner).entries }
    override fun put(key: K, value: V): V? = locked { inner.put(key, value) }
    override fun get(key: K): V? = locked { inner[key] }
    override fun remove(key: K): V? = locked { inner.remove(key) }
    override val size: Int get() = locked { inner.size }
}

actual fun secureRandomInt(bound: Int): Int = arc4random_uniform(bound.toUInt()).toInt()

actual class OneAtATime {
    private val lock = NSRecursiveLock()
    actual fun <T> alone(block: () -> T): T { lock.lock(); try { return block() } finally { lock.unlock() } }
}
