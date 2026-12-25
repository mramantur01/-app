package com.example.data.firebase

import com.example.data.db.Accounts
import com.example.data.db.Db
import com.example.data.db.DbError
import com.example.data.db.KeyValues
import com.example.data.db.ServerCalls
import com.example.ui.components.normalizeKgPhone

/**
 * Phone confirmation by an SMS code. Our server sends the SMS (Nikita) and checks the code.
 * Signed out, the confirmed phone is the sign-in itself (the server returns a sign-in token, the account is "ph_<digits>").
 * Signed in (Google), the number is just remembered for that account ([prefs]).
 */
class PhoneCodeRepository(
    private val db: Db,
    private val accounts: Accounts,
    private val calls: ServerCalls,
    private val prefs: KeyValues
) {
    /** Digits of the number confirmed in this account, e.g. "996555123456"; null if none. */
    fun confirmedDigits(): String? {
        val uid = accounts.uid ?: return null
        if (uid.startsWith("ph_")) return uid.removePrefix("ph_").takeIf { it.isNotEmpty() }
        return prefs.getString("uid_$uid", null)?.takeIf { it.isNotEmpty() }
    }

    /** True once the owner switched the confirmation on (config/phoneCode: on = true). */
    suspend fun isOn(): Boolean = runCatching {
        db.document("config/phoneCode").get().getBoolean("on") == true
    }.getOrDefault(false)

    private fun explain(e: Exception): String {
        val code = calls.errorOf(e) ?: return "Нет связи. Проверьте интернет."
        return when (code) {
            DbError.NOT_FOUND -> "Подтверждение по SMS пока не включено."
            DbError.INTERNAL -> "Не удалось связаться с сервером. Попробуйте позже."
            else -> e.message?.takeIf { it.isNotBlank() && it != code.name } ?: "Не удалось связаться с сервером"
        }
    }

    /** Sends the code. Returns null when done (the code was sent, or the number is already confirmed), else the text to show. */
    suspend fun send(phone: String): String? {
        val e164 = normalizeKgPhone(phone) ?: return "Введите номер: 0555 123 456"
        if (confirmedDigits() == e164.filter { it.isDigit() }) return null
        return try {
            calls.call("sendPhoneCode", mapOf("phone" to e164))
            null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            explain(e)
        }
    }

    /** Checks the code. Null when confirmed (and signed in, if nobody was), else the text to show. */
    suspend fun confirm(phone: String, code: String, beforeSignIn: () -> Unit = {}): String? {
        val e164 = normalizeKgPhone(phone) ?: return "Введите номер: 0555 123 456"
        return try {
            val answer = calls.call("confirmPhoneCode", mapOf("phone" to e164, "code" to code.trim()))
            val token = (answer as? Map<*, *>)?.get("token") as? String
            if (token != null) {
                beforeSignIn()
                accounts.signInWithToken(token)
            } else {
                accounts.uid?.let { uid -> prefs.edit().putString("uid_$uid", e164.filter { it.isDigit() }).apply() }
            }
            null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            explain(e)
        }
    }
}
