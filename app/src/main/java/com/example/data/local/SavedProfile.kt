package com.example.data.local

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The person's profile kept on the phone. Every change starts from what is saved at that moment, one change at a time:
 * right after a registration the sign-in and the new phone number are written together, and the older copy used to win.
 */
class SavedProfile(private val read: suspend () -> LocalProfileEntity?, private val write: suspend (LocalProfileEntity) -> Unit) {
    private val oneAtATime = Mutex()

    /** Returns what was saved. */
    suspend fun change(change: (LocalProfileEntity) -> LocalProfileEntity): LocalProfileEntity = oneAtATime.withLock {
        change((read() ?: LocalProfileEntity()).withoutMadeUpValues()).also { write(it) }
    }
}

/** Older versions filled the profile with made-up values (a fake phone went to drivers with every order). */
fun LocalProfileEntity.withoutMadeUpValues() = copy(
    phone = phone.takeUnless { it == "+996 555 010 996" }.orEmpty(),
    homeAddress = homeAddress.takeUnless { it == "пр. Чуй 155, Бишкек" }.orEmpty(),
    workAddress = workAddress.takeUnless { it == "ТРЦ Asia Mall, пр. Ч. Айтматова 3" }.orEmpty()
)
