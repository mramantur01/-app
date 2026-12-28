package com.example.data.local

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The person's profile kept on the phone. Every change starts from what is saved at that moment, one change at a time:
 * right after a registration the sign-in and the new phone number are written together, and the older copy used to win.
 */
class SavedProfile(private val read: suspend () -> LocalProfileEntity?, private val write: suspend (LocalProfileEntity) -> Unit) {
    private val oneAtATime = Mutex()
    private val sending = Mutex()

    /** Returns what was saved. */
    suspend fun change(change: (LocalProfileEntity) -> LocalProfileEntity): LocalProfileEntity = oneAtATime.withLock {
        change((read() ?: LocalProfileEntity()).withoutMadeUpValues()).also { write(it) }
    }

    /**
     * Sends what is saved at that moment to the database, one sending at a time. Right after a registration there are two:
     * both used to find no profile there and both created it, the second was refused, and the person's name was lost.
     * Without a connection the database keeps the change and sends it later, so the next one waits only a little.
     */
    suspend fun send(to: suspend (LocalProfileEntity) -> Unit) = sending.withLock {
        val newest = oneAtATime.withLock { read() } ?: return@withLock
        withTimeoutOrNull(8000) { to(newest) }
        Unit
    }
}

/** A name the person gave, not the word the app puts where there is none. */
fun isOwnName(name: String?): Boolean =
    !name.isNullOrBlank() && name.trim() !in setOf("Пассажир", "Гость", "Гость KG Taxi", "Пользователь KG Taxi")

/** Older versions filled the profile with made-up values (a fake phone went to drivers with every order). */
fun LocalProfileEntity.withoutMadeUpValues() = copy(
    phone = phone.takeUnless { it == "+996 555 010 996" }.orEmpty(),
    homeAddress = homeAddress.takeUnless { it == "пр. Чуй 155, Бишкек" }.orEmpty(),
    workAddress = workAddress.takeUnless { it == "ТРЦ Asia Mall, пр. Ч. Айтматова 3" }.orEmpty()
)
