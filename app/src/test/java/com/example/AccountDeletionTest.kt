package com.example

import com.example.data.db.Accounts
import com.example.data.db.Db
import com.example.data.firebase.AccountDeletionRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

/** What happens, and in which order, when a person deletes the account. */
class AccountDeletionTest {
    private val steps = mutableListOf<String>()

    private fun repo(uid: String?, refusal: String?): AccountDeletionRepository {
        val accounts = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Accounts::class.java)) { _, m, _ ->
            when (m.name) {
                "getUid" -> uid
                "confirmDeletion" -> refusal.also { steps += "confirm" }
                "deleteUser" -> Unit.also { steps += "account" }
                "needsFreshSignIn" -> false
                else -> error(m.name)
            }
        } as Accounts
        return AccountDeletionRepository(noDatabase, accounts)
    }

    /** Every request fails, as without the internet; only the fact of asking is written down. */
    private val noDatabase = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Db::class.java)) { _, m, args ->
        if (m.returnType.isInterface) { steps += "data"; below(m.returnType) } else error("${m.name} ${args?.size}")
    } as Db

    private fun below(c: Class<*>): Any = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(c)) { _, m, _ ->
        if (m.returnType.isInterface) below(m.returnType) else error("no internet")
    }

    @Test fun nothingIsDeletedWhenThePersonDidNotConfirm() = runBlocking {
        val res = repo("u1", refusal = "not confirmed").deleteEverything { steps += "card"; null }
        assertEquals("not confirmed", res.exceptionOrNull()?.message)
        assertEquals(listOf("confirm"), steps)
    }

    @Test fun nothingIsDeletedWhileTheCardIsStillBound() = runBlocking {
        val res = repo("u1", refusal = null).deleteEverything { steps += "card"; "card is bound" }
        assertEquals("card is bound", res.exceptionOrNull()?.message)
        assertEquals(listOf("confirm", "card"), steps)
    }

    @Test fun theAccountGoesLast() = runBlocking {
        val res = repo("u1", refusal = null).deleteEverything { steps += "card"; null }
        assertTrue(res.isSuccess)
        assertEquals(listOf("confirm", "card", "data"), steps.take(3))
        assertEquals("account", steps.last())
        assertEquals(1, steps.count { it == "account" })
    }

    @Test fun nobodySignedIn() = runBlocking {
        assertTrue(repo(null, refusal = null).deleteEverything { steps += "card"; null }.isFailure)
        assertEquals(emptyList<String>(), steps)
    }
}
