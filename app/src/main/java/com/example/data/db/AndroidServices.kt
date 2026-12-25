package com.example.data.db

import android.content.Context
import android.content.SharedPreferences
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.auth
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.tasks.await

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
fun Context.keyValues(name: String): KeyValues = AndroidKeyValues(applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE))

/** [Accounts] over Firebase Auth. */
object AndroidAccounts : Accounts {
    override val uid: String? get() = Firebase.auth.currentUser?.uid
    override val isAnonymous: Boolean get() = Firebase.auth.currentUser?.isAnonymous == true
    override suspend fun signInWithToken(token: String) { Firebase.auth.signInWithCustomToken(token).await() }
    override fun signOut() = Firebase.auth.signOut()
    override suspend fun deleteUser() { checkNotNull(Firebase.auth.currentUser) { "not signed in" }.delete().await() }
    override fun needsFreshSignIn(e: Throwable): Boolean = e is FirebaseAuthRecentLoginRequiredException
}

/** [ServerCalls] over Firebase Functions in the server's region. */
object AndroidServerCalls : ServerCalls {
    private val functions get() = FirebaseFunctions.getInstance("asia-southeast1")
    override suspend fun call(name: String, data: Map<String, Any?>?): Any? =
        functions.getHttpsCallable(name).call(data).await().getData()
    override fun errorOf(e: Throwable): DbError? =
        (e as? FirebaseFunctionsException)?.code?.let { code -> DbError.entries.firstOrNull { it.name == code.name } }
}
