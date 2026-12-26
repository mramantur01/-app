package com.example.data.db

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

actual typealias PhoneContext = Context

@Composable
actual fun phoneContext(): PhoneContext = LocalContext.current

/** [KeyValues] over SharedPreferences: the same files the app always used. */
class AndroidKeyValues(val prefs: SharedPreferences) : KeyValues {
    override fun getString(key: String, default: String?): String? = prefs.getString(key, default)
    override fun getLong(key: String, default: Long): Long = prefs.getLong(key, default)
    override fun getInt(key: String, default: Int): Int = prefs.getInt(key, default)
    override fun getBoolean(key: String, default: Boolean): Boolean = prefs.getBoolean(key, default)
    override fun getFloat(key: String, default: Float): Float = prefs.getFloat(key, default)
    override fun getStringSet(key: String, default: Set<String>?): Set<String>? = prefs.getStringSet(key, default)
    override fun contains(key: String): Boolean = prefs.contains(key)
    override val all: Map<String, *> get() = prefs.all
    override fun edit(): KeyValues.Editor = Changes(prefs.edit())

    private class Changes(private val e: SharedPreferences.Editor) : KeyValues.Editor {
        override fun putString(key: String, value: String?) = apply { e.putString(key, value) }
        override fun putLong(key: String, value: Long) = apply { e.putLong(key, value) }
        override fun putInt(key: String, value: Int) = apply { e.putInt(key, value) }
        override fun putBoolean(key: String, value: Boolean) = apply { e.putBoolean(key, value) }
        override fun putFloat(key: String, value: Float) = apply { e.putFloat(key, value) }
        override fun putStringSet(key: String, value: Set<String>?) = apply { e.putStringSet(key, value) }
        override fun remove(key: String) = apply { e.remove(key) }
        override fun clear() = apply { e.clear() }
        override fun apply() = e.apply()
        override fun commit(): Boolean = e.commit()
    }
}

/** The app's store [name] (a SharedPreferences file). */
actual fun PhoneContext.keyValues(name: String): KeyValues = AndroidKeyValues(applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE))
