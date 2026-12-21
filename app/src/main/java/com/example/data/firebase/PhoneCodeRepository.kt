package com.example.data.firebase

import android.content.Context
import com.example.R
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.tasks.await

/** Phone confirmation by an SMS code. The server (functions/phonecode.js) sends and checks the code. */
class PhoneCodeRepository(private val context: Context) {
    private val functions get() = FirebaseFunctions.getInstance("asia-southeast1")

    /** True once the owner switched the confirmation on (config/phoneCode: on = true). */
    suspend fun isOn(): Boolean = runCatching {
        FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))
            .collection("config").document("phoneCode").get().await().getBoolean("on") == true
    }.getOrDefault(false)

    /** Null when done, otherwise the text to show. */
    suspend fun send(phone: String): String? = call("sendPhoneCode", mapOf("phone" to phone))

    suspend fun confirm(phone: String, code: String): String? = call("confirmPhoneCode", mapOf("phone" to phone, "code" to code))

    private suspend fun call(name: String, data: Map<String, String>): String? = try {
        functions.getHttpsCallable(name).call(data).await()
        null
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: FirebaseFunctionsException) {
        e.message ?: "Ошибка"
    } catch (e: Exception) {
        "Нет связи с сервером. Проверьте интернет."
    }
}
