package com.example.data.firebase

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import com.example.R
import com.example.ui.components.normalizeKgPhone
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Phone confirmation by an SMS code with Firebase Phone Auth: the confirmed number is linked to the signed-in account
 * (so the account's token carries "phone_number"). The first SMS of the day are free; more need the Blaze plan.
 */
class PhoneCodeRepository(private val context: Context) {
    private val auth get() = FirebaseAuth.getInstance()
    private var verificationId: String? = null
    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null
    private var pendingPhone: String? = null

    /** Digits of the number confirmed in this account, e.g. "996555123456"; null if none. */
    fun confirmedDigits(): String? = auth.currentUser?.phoneNumber?.filter { it.isDigit() }?.takeIf { it.isNotEmpty() }

    /** True once the owner switched the confirmation on (config/phoneCode: on = true). */
    suspend fun isOn(): Boolean = runCatching {
        FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))
            .collection("config").document("phoneCode").get().await().getBoolean("on") == true
    }.getOrDefault(false)

    private fun activity(): Activity? {
        var c: Context? = context
        while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
        return null
    }

    /** Sends the code. Returns null when done (the code was sent, or the number is already confirmed), else the text to show. */
    suspend fun send(phone: String): String? {
        val e164 = normalizeKgPhone(phone) ?: return "Введите номер: 0555 123 456"
        if (confirmedDigits() == e164.filter { it.isDigit() }) return null
        val act = activity() ?: return "Не удалось открыть проверку номера"
        val again = pendingPhone == e164
        pendingPhone = e164
        return suspendCancellableCoroutine { cont ->
            fun done(msg: String?) { if (cont.isActive) cont.resume(msg) }
            val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                    // Android read the SMS by itself: confirm right away.
                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch { done(link(credential)) }
                }
                override fun onVerificationFailed(e: FirebaseException) {
                    done(when (e) {
                        is FirebaseTooManyRequestsException -> "Слишком много попыток. Попробуйте позже."
                        is FirebaseAuthInvalidCredentialsException -> "Неверный номер телефона."
                        else -> if (e.message?.let { "BILLING_NOT_ENABLED" in it || "OPERATION_NOT_ALLOWED" in it } == true)
                            "Подтверждение по SMS пока не включено." else "Не удалось отправить SMS: ${e.message ?: "ошибка"}"
                    })
                }
                override fun onCodeSent(id: String, token: PhoneAuthProvider.ForceResendingToken) {
                    verificationId = id; resendToken = token; done(null)
                }
            }
            val builder = PhoneAuthOptions.newBuilder(auth).setPhoneNumber(e164).setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(act).setCallbacks(callbacks)
            resendToken?.takeIf { again }?.let { builder.setForceResendingToken(it) }
            auth.setLanguageCode("ru")
            PhoneAuthProvider.verifyPhoneNumber(builder.build())
        }
    }

    /** Checks the code and links the number to the account. Null when confirmed, else the text to show. */
    suspend fun confirm(phone: String, code: String): String? {
        val id = verificationId ?: return "Сначала получите код."
        return link(PhoneAuthProvider.getCredential(id, code.trim()))
    }

    internal suspend fun link(credential: PhoneAuthCredential): String? = try {
        val user = auth.currentUser
        if (user == null) {
            // Nobody is signed in: the confirmed phone is the sign-in itself.
            auth.signInWithCredential(credential).await()
            return null
        }
        if (user.phoneNumber != null) user.updatePhoneNumber(credential).await() else user.linkWithCredential(credential).await()
        auth.currentUser?.getIdToken(true)?.await()
        null
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: FirebaseAuthInvalidCredentialsException) {
        "Неверный код. Проверьте SMS и попробуйте ещё раз."
    } catch (e: FirebaseAuthUserCollisionException) {
        "Этот номер уже подтверждён в другом аккаунте."
    } catch (e: Exception) {
        "Не удалось подтвердить: ${e.message ?: "нет связи"}"
    }
}
