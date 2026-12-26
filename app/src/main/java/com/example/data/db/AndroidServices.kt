package com.example.data.db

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
    override suspend fun signInWithToken(token: String) { Firebase.auth.signInWithCustomToken(token).await() }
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
