package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.ui.components.normalizeKgPhone
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/**
 * Phone confirmation by an SMS code. Our server sends the SMS (Nikita) and checks the code.
 * Signed out, the confirmed phone is the sign-in itself (the server returns a sign-in token, the account is "ph_<digits>").
 * Signed in (Google), the number is just remembered for that account.
 */
class PhoneCodeRepository(private val context: Context) {
    private val auth get() = FirebaseAuth.getInstance()
    private val functions get() = FirebaseFunctions.getInstance("asia-southeast1")
    private val prefs get() = context.applicationContext.getSharedPreferences("phone_confirmed", Context.MODE_PRIVATE)

    /** Digits of the number confirmed in this account, e.g. "996555123456"; null if none. */
    fun confirmedDigits(): String? {
        val uid = auth.currentUser?.uid ?: return null
        if (uid.startsWith("ph_")) return uid.removePrefix("ph_").takeIf { it.isNotEmpty() }
        return prefs.getString("uid_$uid", null)?.takeIf { it.isNotEmpty() }
    }

    /** True once the owner switched the confirmation on (config/phoneCode: on = true). */
    suspend fun isOn(): Boolean = runCatching {
        FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))
            .collection("config").document("phoneCode").get().await().getBoolean("on") == true
    }.getOrDefault(false)

    private fun explain(e: Exception): String = when {
        e is FirebaseFunctionsException -> when (e.code) {
            FirebaseFunctionsException.Code.NOT_FOUND -> "Подтверждение по SMS пока не включено."
            FirebaseFunctionsException.Code.INTERNAL -> "Не удалось связаться с сервером. Попробуйте позже."
            else -> e.message?.takeIf { it.isNotBlank() && it != e.code.name } ?: "Не удалось связаться с сервером"
        }
        else -> "Нет связи. Проверьте интернет."
    }

    /** Sends the code. Returns null when done (the code was sent, or the number is already confirmed), else the text to show. */
    suspend fun send(phone: String): String? {
        val e164 = normalizeKgPhone(phone) ?: return "Введите номер: 0555 123 456"
        if (confirmedDigits() == e164.filter { it.isDigit() }) return null
        return try {
            functions.getHttpsCallable("sendPhoneCode").call(mapOf("phone" to e164)).await()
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
            val answer = functions.getHttpsCallable("confirmPhoneCode")
                .call(mapOf("phone" to e164, "code" to code.trim())).await()
            val token = (answer.data as? Map<*, *>)?.get("token") as? String
            if (token != null) {
                beforeSignIn()
                auth.signInWithCustomToken(token).await()
            } else {
                auth.currentUser?.let { u -> prefs.edit().putString("uid_${u.uid}", e164.filter { it.isDigit() }).apply() }
            }
            null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            explain(e)
        }
    }
}
