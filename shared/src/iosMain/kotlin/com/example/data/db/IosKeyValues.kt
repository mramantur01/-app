package com.example.data.db

import platform.Foundation.NSNumber
import platform.Foundation.NSUserDefaults

/** [KeyValues] on iPhone: one NSUserDefaults suite per store name. */
class IosKeyValues(private val name: String) : KeyValues {
    private val d = NSUserDefaults(suiteName = name)

    private fun number(key: String): NSNumber? = d.objectForKey(key) as? NSNumber

    override fun getString(key: String, default: String?): String? = d.stringForKey(key) ?: default
    override fun getLong(key: String, default: Long): Long = number(key)?.longLongValue ?: default
    override fun getInt(key: String, default: Int): Int = number(key)?.intValue ?: default
    override fun getBoolean(key: String, default: Boolean): Boolean = number(key)?.boolValue ?: default
    override fun getFloat(key: String, default: Float): Float = number(key)?.floatValue ?: default
    override fun getStringSet(key: String, default: Set<String>?): Set<String>? =
        d.arrayForKey(key)?.filterIsInstance<String>()?.toSet() ?: default
    override fun contains(key: String): Boolean = d.objectForKey(key) != null
    override val all: Map<String, *>
        get() = d.persistentDomainForName(name).orEmpty().entries.mapNotNull { (k, v) -> (k as? String)?.let { it to v } }.toMap()

    override fun edit(): KeyValues.Editor = Changes()

    private inner class Changes : KeyValues.Editor {
        private val steps = mutableListOf<() -> Unit>()
        private fun step(s: () -> Unit) = apply { steps += s }
        override fun putString(key: String, value: String?) = step { if (value == null) d.removeObjectForKey(key) else d.setObject(value, key) }
        override fun putLong(key: String, value: Long) = step { d.setObject(NSNumber(longLong = value), key) }
        override fun putInt(key: String, value: Int) = step { d.setObject(NSNumber(int = value), key) }
        override fun putBoolean(key: String, value: Boolean) = step { d.setBool(value, key) }
        override fun putFloat(key: String, value: Float) = step { d.setFloat(value, key) }
        override fun putStringSet(key: String, value: Set<String>?) =
            step { if (value == null) d.removeObjectForKey(key) else d.setObject(value.toList(), key) }
        override fun remove(key: String) = step { d.removeObjectForKey(key) }
        override fun clear() = step { d.removePersistentDomainForName(name) }
        override fun apply() { steps.forEach { it() }; steps.clear() }
        override fun commit(): Boolean { apply(); return true }
    }
}
