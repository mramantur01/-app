package com.example.data.db

/** Who is signed in. Signing in with Google or Apple stays in each app's own screens; the rest is shared. */
interface Accounts {
    /** The signed-in user's id, or null. */
    val uid: String?
    val isAnonymous: Boolean
    /** Signs in with a token our server gave (the phone code sign-in). */
    suspend fun signInWithToken(token: String)
    fun signOut()
    /** Deletes the account itself; the user's data is removed before this. Fails when nobody is signed in. */
    suspend fun deleteUser()
    /** True when deleting was refused only because the user signed in too long ago. */
    fun needsFreshSignIn(e: Throwable): Boolean
}
