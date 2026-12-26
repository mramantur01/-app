package com.example.util

import com.example.data.db.PhoneContext
import com.example.data.db.keyValues

/** A courier works without a car: the app hides "Межгород" and "Авто" for them. */
object CourierMode {
    /**
     * @param tariffs the driver's allowed tariffs (known once the application exists)
     * @param approved true when the account is an approved driver or courier
     * @param chosenRole the role chosen at the start ("driver" or "courier"), kept on the phone
     */
    fun isCourierOnly(tariffs: Set<String>, approved: Boolean, chosenRole: String?): Boolean =
        if (tariffs.isNotEmpty()) tariffs == setOf("courier") else !approved && chosenRole == "courier"

    private fun prefs(context: PhoneContext) = context.keyValues("driver_reg_role")
    fun saveRole(context: PhoneContext, role: String) = prefs(context).edit().putString("role", role).apply()
    fun savedRole(context: PhoneContext): String? = prefs(context).getString("role", null)
}
