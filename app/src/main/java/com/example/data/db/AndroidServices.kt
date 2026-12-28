package com.example.data.db

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import java.util.concurrent.TimeUnit
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.auth
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.tasks.await

/** [Accounts] over Firebase Auth. */
object AndroidAccounts : Accounts {
    override val uid: String? get() = Firebase.auth.currentUser?.uid
    override val isAnonymous: Boolean get() = Firebase.auth.currentUser?.isAnonymous == true
    override val email: String? get() = Firebase.auth.currentUser?.email
    override val phone: String? get() = Firebase.auth.currentUser?.phoneNumber
    override suspend fun signInWithToken(token: String) { Firebase.auth.signInWithCustomToken(token).await() }
    override suspend fun signInAnonymously() { Firebase.auth.signInAnonymously().await() }
    override suspend fun createWithEmail(mail: String, password: String) {
        val guest = Firebase.auth.currentUser?.takeIf { it.isAnonymous }
        val res = (guest?.linkWithCredential(EmailAuthProvider.getCredential(mail, password))
            ?: Firebase.auth.createUserWithEmailAndPassword(mail, password)).await()
        runCatching { res.user?.sendEmailVerification()?.await() }
    }
    override suspend fun signInWithEmail(mail: String, password: String) { Firebase.auth.signInWithEmailAndPassword(mail, password).await() }
    override suspend fun addEmail(mail: String, password: String) {
        checkNotNull(Firebase.auth.currentUser) { "not signed in" }.linkWithCredential(EmailAuthProvider.getCredential(mail, password)).await()
    }
    override suspend fun sendPasswordLetter(mail: String) { Firebase.auth.sendPasswordResetEmail(mail).await() }

    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null

    override fun sendSms(
        context: PhoneContext, phone: String, again: Boolean,
        onSent: (id: String) -> Unit, onRead: (signIn: suspend () -> Unit) -> Unit, onFailed: (Throwable) -> Unit
    ): Boolean {
        val activity = context.findActivity() ?: return false
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) =
                onRead { Firebase.auth.signInWithCredential(credential).await() }

            override fun onVerificationFailed(e: FirebaseException) = onFailed(e)

            override fun onCodeSent(id: String, token: PhoneAuthProvider.ForceResendingToken) {
                resendToken = token
                onSent(id)
            }
        }
        val builder = PhoneAuthOptions.newBuilder(Firebase.auth)
            .setPhoneNumber(phone)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
        val token = resendToken
        if (again && token != null) builder.setForceResendingToken(token)
        Firebase.auth.setLanguageCode("ru")
        PhoneAuthProvider.verifyPhoneNumber(builder.build())
        return true
    }

    override suspend fun signInWithSms(id: String, code: String) {
        Firebase.auth.signInWithCredential(PhoneAuthProvider.getCredential(id, code)).await()
    }

    override fun problemOf(e: Throwable): SignInProblem? {
        val message = e.message.orEmpty()
        return when {
            e is FirebaseException && ("BILLING_NOT_ENABLED" in message || "OPERATION_NOT_ALLOWED" in message || "not allowed" in message) -> SignInProblem.SMS_OFF
            // A weak password is also "wrong data" for Firebase, so it goes first.
            e is FirebaseAuthWeakPasswordException -> SignInProblem.WEAK_PASSWORD
            e is FirebaseAuthUserCollisionException -> SignInProblem.MAIL_TAKEN
            e is FirebaseAuthInvalidUserException -> SignInProblem.NO_USER
            e is FirebaseAuthInvalidCredentialsException -> SignInProblem.WRONG_DATA
            e is FirebaseTooManyRequestsException -> SignInProblem.TOO_MANY
            else -> null
        }
    }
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

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
