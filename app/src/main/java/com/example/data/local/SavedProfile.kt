package com.example.data.local

import com.example.data.model.UserProfileDto
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The person's profile kept on the phone. Every change starts from what is saved at that moment, one change at a time:
 * right after a registration the sign-in and the new phone number are written together, and the older copy used to win.
 *
 * After a sign-in the database comes first. On a new phone the copy here is empty, and sending it used to wipe the name,
 * the number, the addresses and the points kept there: nothing is sent until both copies are put together.
 */
class SavedProfile(private val read: suspend () -> LocalProfileEntity?, private val write: suspend (LocalProfileEntity) -> Unit) {
    private val oneAtATime = Mutex()
    private val sending = Mutex()
    /** The account whose profile in the database is already put together with the one here. */
    private var joined: String? = null
    /** What the person changed before that: it goes over what the database had. */
    private val early = mutableListOf<(LocalProfileEntity) -> LocalProfileEntity>()
    private var unsent = false

    private suspend fun saved() = (read() ?: LocalProfileEntity()).withoutMadeUpValues()
    private fun LocalProfileEntity.withEarly() = early.fold(this) { profile, change -> change(profile) }

    /** Returns what was saved. */
    suspend fun change(change: (LocalProfileEntity) -> LocalProfileEntity): LocalProfileEntity = oneAtATime.withLock {
        if (joined == null) early += change
        change(saved()).also { write(it) }
    }

    fun isJoined(account: String): Boolean = joined == account

    /** Somebody signed in. [another]: not the person who used this phone before, so nothing of theirs goes to this account. */
    suspend fun signedIn(account: String, another: Boolean) = oneAtATime.withLock {
        if (joined != null && joined != account) { joined = null; early.clear() }
        if (another) write(saved().withoutPerson().withEarly())
    }

    suspend fun signedOut() = oneAtATime.withLock { joined = null; early.clear(); unsent = false }

    /**
     * The database told about a change. Before both copies are put together it may be an old answer from the phone's memory,
     * so it is not used. True: there is a connection again and something changed here waits to be sent.
     */
    suspend fun fromDatabase(account: String, kept: UserProfileDto): Boolean = oneAtATime.withLock {
        if (joined == account) write(saved().with(kept))
        unsent.also { unsent = false }
    }

    private suspend fun join(account: String, kept: UserProfileDto?) = oneAtATime.withLock {
        if (kept != null) {
            val here = saved()
            // Two different numbers: the copy here is of another person, so nothing of it fills the gaps of this account.
            val theirs = here.phone.isBlank() || kept.phone.isBlank() || here.phone == kept.phone
            write((if (theirs) here else here.withoutPerson()).with(kept).withEarly())
        }
        early.clear()
        joined = account
    }

    /**
     * Sends what is saved at that moment to the database, one sending at a time. Right after a registration there are two:
     * both used to find no profile there and both created it, the second was refused, and the person's name was lost.
     * Without a connection the database keeps the change and sends it later, so the next one waits only a little.
     * [kept]: the profile of [account] in the database, null inside when there is none yet; asked once after a sign-in.
     */
    suspend fun send(account: String, kept: suspend () -> Result<UserProfileDto?>, to: suspend (LocalProfileEntity) -> Unit) = sending.withLock {
        if (joined != account) {
            val found = withTimeoutOrNull(15_000) { kept() }
            if (found == null || found.isFailure) { unsent = true; return@withLock }
            join(account, found.getOrNull())
        }
        val newest = oneAtATime.withLock { read() } ?: return@withLock
        withTimeoutOrNull(8000) { to(newest) }
        Unit
    }
}

/** Language, theme and sound stay as chosen in this app: the passenger and driver apps share one profile in the database. */
fun LocalProfileEntity.with(kept: UserProfileDto) = copy(
    displayName = kept.displayName.takeIf(::isOwnName) ?: displayName,
    phone = kept.phone.ifBlank { phone },
    email = kept.email.ifBlank { email },
    homeAddress = kept.homeAddress.ifBlank { homeAddress },
    workAddress = kept.workAddress.ifBlank { workAddress },
    paymentMethod = kept.paymentMethod,
    kgOneActive = kept.kgOneActive,
    businessProfileActive = kept.businessProfileActive,
    companyName = kept.companyName,
    companyEmail = kept.companyEmail,
    bonusPoints = kept.bonusPoints.toInt(),
    preferredCity = kept.preferredCity
)

/** Only how the app itself is set up. */
fun LocalProfileEntity.withoutPerson() = LocalProfileEntity(
    preferredCity = preferredCity, language = language, darkTheme = darkTheme, soundEnabled = soundEnabled, preferredTariffId = preferredTariffId
)

/** A name the person gave, not the word the app puts where there is none. */
fun isOwnName(name: String?): Boolean =
    !name.isNullOrBlank() && name.trim() !in setOf("Пассажир", "Гость", "Гость KG Taxi", "Пользователь KG Taxi")

/** Older versions filled the profile with made-up values (a fake phone went to drivers with every order). */
fun LocalProfileEntity.withoutMadeUpValues() = copy(
    phone = phone.takeUnless { it == "+996 555 010 996" }.orEmpty(),
    homeAddress = homeAddress.takeUnless { it == "пр. Чуй 155, Бишкек" }.orEmpty(),
    workAddress = workAddress.takeUnless { it == "ТРЦ Asia Mall, пр. Ч. Айтматова 3" }.orEmpty()
)
