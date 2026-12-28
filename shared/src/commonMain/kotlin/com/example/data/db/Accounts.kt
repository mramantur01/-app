package com.example.data.db

import com.example.i18n.t

/** Who is signed in. Signing in with Google or Apple stays in each app's own screens; the rest is shared. */
interface Accounts {
    /** The signed-in user's id, or null. */
    val uid: String?
    val isAnonymous: Boolean
    val email: String?
    val phone: String?
    /** Signs in with a token our server gave (the phone code sign-in). */
    suspend fun signInWithToken(token: String)
    suspend fun signInAnonymously()
    /**
     * New account with an e-mail; a letter to confirm the address goes there. Somebody here by phone number only keeps
     * the same account and gets the e-mail added to it, so the trips stay.
     */
    suspend fun createWithEmail(mail: String, password: String)
    suspend fun signInWithEmail(mail: String, password: String)
    /** Lets the signed-in user sign in by this e-mail too. */
    suspend fun addEmail(mail: String, password: String)
    /** Sends a letter with a link to choose a new password. */
    suspend fun sendPasswordLetter(mail: String)
    /**
     * Sends an SMS code to [phone]; [again]: the first one did not come. [onSent] gets the id for [signInWithSms].
     * [onRead]: the phone read the SMS by itself, no code is needed. False when the check cannot be opened.
     */
    fun sendSms(
        context: PhoneContext, phone: String, again: Boolean,
        onSent: (id: String) -> Unit, onRead: (signIn: suspend () -> Unit) -> Unit, onFailed: (Throwable) -> Unit
    ): Boolean
    suspend fun signInWithSms(id: String, code: String)
    /** Why signing in did not work, or null for anything else (no internet, for example). */
    fun problemOf(e: Throwable): SignInProblem?
    fun signOut()
    /**
     * Asks the person once more where the phone's maker wants it (an Apple account on iPhone), before anything is
     * deleted. Null: go on. Otherwise the words to show, and nothing may be deleted.
     */
    suspend fun confirmDeletion(): String? = null
    /** Deletes the account itself; the user's data is removed before this. Fails when nobody is signed in. */
    suspend fun deleteUser()
    /** True when deleting was refused only because the user signed in too long ago. */
    fun needsFreshSignIn(e: Throwable): Boolean
}

/**
 * The Google, Apple or e-mail belongs to another account. Thrown to somebody who is here by phone number only while their
 * ride is running: opening the other account would take the ride off the screen.
 */
class OtherAccount : Exception(t("Это уже другой аккаунт KG Taxi. Закончите поездку, потом войдите в него.", "Бул KG Taxi'деги башка аккаунт. Сапарды бүтүрүп, анан кириңиз."))

enum class SignInProblem { WEAK_PASSWORD, MAIL_TAKEN, NO_USER, WRONG_DATA, TOO_MANY, SMS_OFF }
