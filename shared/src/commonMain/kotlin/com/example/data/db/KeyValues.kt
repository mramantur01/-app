package com.example.data.db

/**
 * A small named store on the phone: settings and things the app remembers between starts.
 * The calls are the same as Android's SharedPreferences; on iPhone it is NSUserDefaults.
 */
interface KeyValues {
    fun getString(key: String, default: String?): String?
    fun getLong(key: String, default: Long): Long
    fun getInt(key: String, default: Int): Int
    fun getBoolean(key: String, default: Boolean): Boolean
    fun getFloat(key: String, default: Float): Float
    fun getStringSet(key: String, default: Set<String>?): Set<String>?
    fun contains(key: String): Boolean
    /** Everything kept in this store. */
    val all: Map<String, *>
    fun edit(): Editor

    interface Editor {
        fun putString(key: String, value: String?): Editor
        fun putLong(key: String, value: Long): Editor
        fun putInt(key: String, value: Int): Editor
        fun putBoolean(key: String, value: Boolean): Editor
        fun putFloat(key: String, value: Float): Editor
        fun putStringSet(key: String, value: Set<String>?): Editor
        fun remove(key: String): Editor
        fun clear(): Editor
        /** Saves in the background. */
        fun apply()
        /** Saves now; false if it could not be written. */
        fun commit(): Boolean
    }
}

/** `store.edit { putString("a", "b") }`, saved in the background (or now, with [commit]). */
inline fun KeyValues.edit(commit: Boolean = false, action: KeyValues.Editor.() -> Unit) {
    val e = edit()
    e.action()
    if (commit) e.commit() else e.apply()
}
