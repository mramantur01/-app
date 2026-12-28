@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package com.example.ui

import com.example.data.db.OtherAccount
import com.example.i18n.t
import com.example.util.appWindow
import com.example.util.logProblem
import com.example.util.secureRandomInt
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.refTo
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AuthenticationServices.ASAuthorization
import platform.AuthenticationServices.ASAuthorizationAppleIDCredential
import platform.AuthenticationServices.ASAuthorizationAppleIDProvider
import platform.AuthenticationServices.ASAuthorizationController
import platform.AuthenticationServices.ASAuthorizationControllerDelegateProtocol
import platform.AuthenticationServices.ASAuthorizationControllerPresentationContextProvidingProtocol
import platform.AuthenticationServices.ASAuthorizationErrorCanceled
import platform.AuthenticationServices.ASAuthorizationErrorDomain
import platform.AuthenticationServices.ASAuthorizationScopeEmail
import platform.AuthenticationServices.ASAuthorizationScopeFullName
import platform.AuthenticationServices.ASPresentationAnchor
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.darwin.NSObject
import swiftPMImport.dev.gitlive.firebase.auth.FIRAuth
import swiftPMImport.dev.gitlive.firebase.auth.FIRAuthCredential
import swiftPMImport.dev.gitlive.firebase.auth.FIRAuthErrorCodeCredentialAlreadyInUse
import swiftPMImport.dev.gitlive.firebase.auth.FIRAuthErrorCodeEmailAlreadyInUse
import swiftPMImport.dev.gitlive.firebase.auth.FIRAuthErrorCodeWebContextCancelled
import swiftPMImport.dev.gitlive.firebase.auth.FIRAuthErrorDomain
import swiftPMImport.dev.gitlive.firebase.auth.FIRAuthErrorUserInfoUpdatedCredentialKey
import swiftPMImport.dev.gitlive.firebase.auth.FIROAuthProvider
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** The phone's own sign-in windows: Google and Apple. The app's sign-in listener picks the person up afterwards. */
internal object IosSignIn {
    private class Refused(val error: NSError) : Exception(error.localizedDescription)

    /** Null when it went well or the person closed the window, otherwise the text of the problem. */
    suspend fun google(stay: Boolean): String? = problemOf {
        val provider = FIROAuthProvider.providerWithProviderID("google.com", auth = FIRAuth.auth())
        provider.customParameters = mapOf<Any?, Any?>("prompt" to "select_account")
        // The provider forgets its own window unless somebody holds it.
        open = provider
        enter(suspendCancellableCoroutine { wait ->
            provider.getCredentialWithUIDelegate(null) { credential, error ->
                if (credential != null) wait.resume(credential) else wait.resumeWithException(refused(error))
            }
        }, stay)
    }

    /** The same for Apple. The name and the e-mail come only on the very first sign-in. */
    suspend fun apple(stay: Boolean): String? = problemOf {
        enter(askApple(listOf(ASAuthorizationScopeFullName, ASAuthorizationScopeEmail)).credential, stay)
    }

    /** How the signed-in person answered Apple's window for the second time. */
    sealed interface Again {
        /** [code]: with it Apple's sign-in can be taken back, within five minutes. */
        class Confirmed(val code: String) : Again
        data object Closed : Again
        data object Failed : Again
    }

    /** Opens Apple's window for somebody already signed in; another Apple account counts as a failure. */
    suspend fun appleAgain(): Again = try {
        val answer = askApple(emptyList<Any>())
        val person = checkNotNull(FIRAuth.auth().currentUser()) { "not signed in" }
        suspendCancellableCoroutine { wait ->
            person.reauthenticateWithCredential(answer.credential) { result, error ->
                // For another person's Apple account both come: the answer and the error.
                if (error == null && result != null) wait.resume(Unit) else wait.resumeWithException(refused(error))
            }
        }
        Again.Confirmed(checkNotNull(answer.code) { "no code from Apple" })
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (e is Refused && closedByPerson(e.error)) Again.Closed
        else Again.Failed.also { logProblem("Auth", "apple again: ${(e as? Refused)?.error?.run { "$domain $code" } ?: e::class.simpleName}") }
    } finally {
        open = null
    }

    private class FromApple(val credential: FIRAuthCredential, val code: String?)

    private suspend fun askApple(scopes: List<Any?>): FromApple {
        val secret = List(32) { LETTERS[secureRandomInt(LETTERS.length)] }.joinToString("")
        val request = ASAuthorizationAppleIDProvider().createRequest()
        request.requestedScopes = scopes
        request.nonce = sha256(secret)
        val answer = suspendCancellableCoroutine { wait ->
            val listener = AppleAnswer(
                done = { if (wait.isActive) wait.resume(it) },
                failed = { if (wait.isActive) wait.resumeWithException(Refused(it)) }
            )
            val window = ASAuthorizationController(authorizationRequests = listOf(request))
            window.delegate = listener
            window.presentationContextProvider = listener
            open = listOf(listener, window)
            window.performRequests()
        }
        val token = answer.identityToken?.text() ?: error("no token from Apple")
        return FromApple(FIROAuthProvider.appleCredentialWithIDToken(token, rawNonce = secret, fullName = answer.fullName), answer.authorizationCode?.text())
    }

    private fun NSData.text(): String? = NSString.create(this, NSUTF8StringEncoding)?.toString()

    private const val LETTERS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
    /** Held while a sign-in window is open. */
    private var open: Any? = null

    /**
     * Signs in. Somebody here by phone number only keeps the same account and gets this Google or Apple added to it, so
     * the trips stay. One that already has an account of its own opens that one, but not while a ride is running ([stay]).
     */
    private suspend fun enter(credential: FIRAuthCredential, stay: Boolean) {
        val guest = FIRAuth.auth().currentUser()?.takeIf { it.isAnonymous() } ?: return open(credential)
        try {
            suspendCancellableCoroutine { wait ->
                guest.linkWithCredential(credential) { result, error ->
                    if (error == null && result != null) wait.resume(Unit) else wait.resumeWithException(refused(error))
                }
            }
        } catch (e: Refused) {
            val taken = e.error.domain == FIRAuthErrorDomain &&
                (e.error.code == FIRAuthErrorCodeCredentialAlreadyInUse || e.error.code == FIRAuthErrorCodeEmailAlreadyInUse)
            if (!taken) throw e
            if (stay) throw OtherAccount()
            // The answer of the window works only once: Firebase gives a new one together with the refusal.
            open(e.error.userInfo[FIRAuthErrorUserInfoUpdatedCredentialKey] as? FIRAuthCredential ?: credential)
        }
    }

    private suspend fun open(credential: FIRAuthCredential) = suspendCancellableCoroutine { wait ->
        FIRAuth.auth().signInWithCredential(credential) { result, error ->
            if (result != null) wait.resume(Unit) else wait.resumeWithException(refused(error))
        }
    }

    private fun refused(error: NSError?): Exception = error?.let(::Refused) ?: IllegalStateException("no answer")

    private suspend fun problemOf(signIn: suspend () -> Unit): String? = try {
        signIn()
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: OtherAccount) {
        e.message
    } catch (e: Refused) {
        if (closedByPerson(e.error)) null else say(e, "${e.error.domain} ${e.error.code}")
    } catch (e: Exception) {
        say(e, e::class.simpleName.orEmpty())
    } finally {
        open = null
    }

    private fun closedByPerson(e: NSError): Boolean =
        (e.domain == FIRAuthErrorDomain && e.code == FIRAuthErrorCodeWebContextCancelled) ||
            (e.domain == ASAuthorizationErrorDomain && e.code == ASAuthorizationErrorCanceled)

    /** The log gets only the kind of the problem: its text may hold an e-mail. */
    private fun say(e: Exception, kind: String): String {
        logProblem("Auth", "sign in: $kind")
        // Mostly a phone without an Apple account: the iPhone's own words are only a number.
        if (e is Refused && e.error.domain == ASAuthorizationErrorDomain) return t(
            "Не удалось войти через Apple. Проверьте в Настройках телефона, что вы вошли в Аккаунт Apple.",
            "Apple аркылуу кирүү мүмкүн болгон жок. Телефондун Жөндөөлөрүнөн Apple аккаунтуна киргениңизди текшериңиз."
        )
        return t("Не удалось войти: ${e.message}", "Кирүү мүмкүн болгон жок: ${e.message}")
    }

    private fun sha256(text: String): String {
        val from = text.encodeToByteArray()
        val to = UByteArray(CC_SHA256_DIGEST_LENGTH)
        from.usePinned { CC_SHA256(it.addressOf(0), from.size.toUInt(), to.refTo(0)) }
        return to.joinToString("") { it.toString(16).padStart(2, '0') }
    }

    private class AppleAnswer(val done: (ASAuthorizationAppleIDCredential) -> Unit, val failed: (NSError) -> Unit) :
        NSObject(), ASAuthorizationControllerDelegateProtocol, ASAuthorizationControllerPresentationContextProvidingProtocol {
        override fun authorizationController(controller: ASAuthorizationController, didCompleteWithAuthorization: ASAuthorization) {
            (didCompleteWithAuthorization.credential as? ASAuthorizationAppleIDCredential)?.let(done)
        }
        override fun authorizationController(controller: ASAuthorizationController, didCompleteWithError: NSError) = failed(didCompleteWithError)
        override fun presentationAnchorForAuthorizationController(controller: ASAuthorizationController): ASPresentationAnchor = appWindow()
    }
}
