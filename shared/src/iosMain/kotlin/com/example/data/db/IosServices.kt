package com.example.data.db

import com.example.i18n.t
import com.example.ui.IosSignIn
import com.example.ui.SignedInUser
import com.example.util.AppKind
import com.example.util.RegistrationDraft
import com.example.util.logProblem
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlin.native.Platform
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.tasks.await
import platform.Foundation.NSBundle
import platform.Foundation.NSProcessInfo
import swiftPMImport.dev.gitlive.firebase.app.FIRApp
import swiftPMImport.dev.gitlive.firebase.auth.FIRAuth
import swiftPMImport.dev.gitlive.firebase.firestore.FIRFirestore
import swiftPMImport.dev.gitlive.firebase.firestore.FIRFirestoreSettings

/** Connects the iPhone app to the same database, accounts and server as the Android one. */
@OptIn(ExperimentalForeignApi::class, kotlin.experimental.ExperimentalNativeApi::class)
object IosCloud {
    private const val DATABASE = "ai-studio-android-kgtaxi-68b2dabe-46af-41b4-a972-626508d00f13"
    private val database by lazy { IosDb(store()) }

    /** Test builds only: the address of a practice server (folder iosApp/practice), so checks never touch the real database. */
    private val practice: String?
        get() = if (Platform.isDebugBinary) NSProcessInfo.processInfo.environment["PRACTICE_SERVER"] as? String else null

    private fun store(): FIRFirestore = FIRFirestore.firestoreForDatabase(DATABASE).also { store ->
        // Not useEmulatorWithHost: it keeps the encryption on, and the practice server does not know it.
        practice?.let { store.settings = FIRFirestoreSettings().apply { host = "$it:8085"; sslEnabled = false } }
    }

    /** Runs once when the app starts, before any screen. Firebase reads GoogleService-Info.plist of the app. */
    fun start(version: String) {
        if (FIRApp.defaultApp() == null) FIRApp.configure()
        practice?.let { FIRAuth.auth().useEmulatorWithHost(it, 9099) }
        AppKind.isDriver = NSBundle.mainBundle.bundleIdentifier == "com.kgtaxi.driver"
        AppKind.version = version
        RegistrationDraft.account = { IosAccounts.uid }
        Cloud.database = { database }
        Cloud.accounts = IosAccounts
        Cloud.server = IosServerCalls
    }
}

/** [Accounts] over Firebase Auth. */
object IosAccounts : Accounts {
    private val auth get() = FirebaseAuth.getInstance()
    private val user get() = checkNotNull(auth.currentUser) { "not signed in" }

    override val uid: String? get() = auth.currentUser?.uid
    override val isAnonymous: Boolean get() = auth.currentUser?.isAnonymous == true
    override val email: String? get() = auth.currentUser?.email
    override val phone: String? get() = auth.currentUser?.phoneNumber

    val now: SignedInUser? get() = auth.currentUser?.let(::IosPerson)

    /** Who is signed in, now and after every change. */
    fun person(): Flow<SignedInUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.let(::IosPerson)) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.conflate()

    override suspend fun signInWithToken(token: String) { auth.signInWithCustomToken(token).await() }
    override suspend fun signInAnonymously() { auth.signInAnonymously().await() }
    override suspend fun createWithEmail(mail: String, password: String) {
        val guest = auth.currentUser?.takeIf { it.isAnonymous }
        val res = (guest?.linkWithCredential(EmailAuthProvider.getCredential(mail, password))
            ?: auth.createUserWithEmailAndPassword(mail, password)).await()
        runCatching { res.user?.sendEmailVerification()?.await() }
    }
    override suspend fun signInWithEmail(mail: String, password: String) { auth.signInWithEmailAndPassword(mail, password).await() }
    override suspend fun addEmail(mail: String, password: String) {
        user.linkWithCredential(EmailAuthProvider.getCredential(mail, password)).await()
    }
    override suspend fun sendPasswordLetter(mail: String) { auth.sendPasswordResetEmail(mail).await() }

    /** An iPhone never reads the SMS by itself: its keyboard offers the code, so [onRead] is not used. */
    override fun sendSms(
        context: PhoneContext, phone: String, again: Boolean,
        onSent: (id: String) -> Unit, onRead: (signIn: suspend () -> Unit) -> Unit, onFailed: (Throwable) -> Unit
    ): Boolean {
        auth.setLanguageCode("ru")
        PhoneAuthProvider.verifyPhoneNumber(
            PhoneAuthOptions.newBuilder(auth).setPhoneNumber(phone).setCallbacks(object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                override fun onVerificationCompleted(credential: PhoneAuthCredential) = Unit
                override fun onVerificationFailed(exception: FirebaseException) = onFailed(exception)
                override fun onCodeSent(verificationId: String, token: PhoneAuthProvider.ForceResendingToken) = onSent(verificationId)
            }).build()
        )
        return true
    }

    override suspend fun signInWithSms(id: String, code: String) {
        auth.signInWithCredential(PhoneAuthProvider.getCredential(id, code)).await()
    }

    override fun problemOf(e: Throwable): SignInProblem? {
        val message = e.message.orEmpty()
        return when {
            (e as? FirebaseAuthException)?.errorCode == "ERROR_OPERATION_NOT_ALLOWED" -> SignInProblem.SMS_OFF
            e is FirebaseException && ("BILLING_NOT_ENABLED" in message || "OPERATION_NOT_ALLOWED" in message) -> SignInProblem.SMS_OFF
            // A weak password is also "wrong data" for Firebase, so it goes first.
            e is FirebaseAuthWeakPasswordException -> SignInProblem.WEAK_PASSWORD
            e is FirebaseAuthUserCollisionException -> SignInProblem.MAIL_TAKEN
            e is FirebaseAuthInvalidUserException -> SignInProblem.NO_USER
            e is FirebaseAuthInvalidCredentialsException -> SignInProblem.WRONG_DATA
            e is FirebaseTooManyRequestsException -> SignInProblem.TOO_MANY
            else -> null
        }
    }

    /** Android never fails here; the iPhone may, when its key storage is locked. */
    override fun signOut() { runCatching { auth.signOut() }.onFailure { logProblem("Auth", "sign out: ${it::class.simpleName}") } }
    /** Apple wants its sign-in taken back together with the account, and that needs a fresh answer from its window. */
    override suspend fun confirmDeletion(): String? {
        if (user.providerData.none { it.providerId == "apple.com" }) return null
        val code = when (val answer = IosSignIn.appleAgain()) {
            is IosSignIn.Again.Confirmed -> answer.code
            IosSignIn.Again.Closed -> return t("Аккаунт не удалён: вы не подтвердили вход через Apple.", "Аккаунт өчүрүлгөн жок: Apple аркылуу кирүүнү ырастаган жоксуз.")
            IosSignIn.Again.Failed -> return t(
                "Аккаунт не удалён: Apple не подтвердил вход. Проверьте интернет и что на телефоне тот же Apple ID.",
                "Аккаунт өчүрүлгөн жок: Apple кирүүнү ырастаган жок. Интернетти жана телефондо ошол эле Apple ID экенин текшериңиз."
            )
        }
        // The person asked to be deleted: a problem between the servers must not keep the account alive.
        try {
            auth.revokeAccessToken(code).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logProblem("Auth", "apple sign-in not taken back: ${e::class.simpleName}")
        }
        return null
    }
    override suspend fun deleteUser() { user.delete().await() }
    override fun needsFreshSignIn(e: Throwable): Boolean = e is FirebaseAuthRecentLoginRequiredException
}

private class IosPerson(private val user: FirebaseUser) : SignedInUser {
    override val uid: String get() = user.uid
    override val isAnonymous: Boolean get() = user.isAnonymous
    override val displayName: String? get() = user.displayName
    override val email: String? get() = user.email
    override val phoneNumber: String? get() = user.phoneNumber
}

/** [ServerCalls] over Firebase Functions in the server's region. */
object IosServerCalls : ServerCalls {
    private val functions by lazy { FirebaseFunctions.getInstance("asia-southeast1") }
    override suspend fun call(name: String, data: Map<String, Any?>?): Any? = functions.getHttpsCallable(name).call(data).await().data

    /** Without network the iPhone gives a code the server never sends: "unknown". */
    override fun errorOf(e: Throwable): DbError? = (e as? FirebaseFunctionsException)?.code
        ?.takeIf { it != FirebaseFunctionsException.Code.UNKNOWN }
        ?.let { code -> DbError.entries.firstOrNull { it.name == code.name } }
}
