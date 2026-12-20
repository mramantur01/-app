package com.example.util

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** An unfinished driver application, kept on the phone so the driver can go on later. */
object RegistrationDraft {
    /** GO was pressed by a driver who is not approved yet: explain first, then start the steps. */
    var askToRegister by androidx.compose.runtime.mutableStateOf(false)

    private fun prefs(context: Context) = context.getSharedPreferences("driver_reg_draft", Context.MODE_PRIVATE)

    private fun uid() = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid.orEmpty()

    /** The saved fields of the signed-in account, empty when there is nothing to go on with. */
    fun load(context: Context): Map<String, String> {
        val p = prefs(context)
        if (p.getString("uid", null) != uid()) return emptyMap()
        return p.all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()
    }

    fun save(context: Context, values: Map<String, String>) {
        val edit = prefs(context).edit().clear().putString("uid", uid())
        values.forEach { (k, v) -> edit.putString(k, v) }
        edit.apply()
    }

    fun clear(context: Context) = prefs(context).edit().clear().apply()
}
