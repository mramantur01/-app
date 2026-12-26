package com.example.util

import com.example.data.db.PhoneContext
import com.example.data.db.keyValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** An unfinished driver application, kept on the phone so the driver can go on later. */
object RegistrationDraft {
    /** GO was pressed by a driver who is not approved yet: explain first, then start the steps. */
    var askToRegister by androidx.compose.runtime.mutableStateOf(false)

    private fun prefs(context: PhoneContext) = context.keyValues("driver_reg_draft")

    /** The signed-in account; set by the app when it starts. */
    var account: () -> String? = { null }
    private fun uid() = account().orEmpty()

    /** The saved fields of the signed-in account, empty when there is nothing to go on with. */
    fun load(context: PhoneContext): Map<String, String> {
        val p = prefs(context)
        if (p.getString("uid", null) != uid()) return emptyMap()
        return p.all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()
    }

    fun save(context: PhoneContext, values: Map<String, String>) {
        val edit = prefs(context).edit().clear().putString("uid", uid())
        values.forEach { (k, v) -> edit.putString(k, v) }
        edit.apply()
    }

    fun clear(context: PhoneContext) = prefs(context).edit().clear().apply()
}
