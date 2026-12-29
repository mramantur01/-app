package com.example

import com.example.data.local.LocalProfileEntity
import com.example.data.local.SavedProfile
import com.example.data.local.isOwnName
import com.example.data.model.UserProfileDto
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class SavedProfileTest {
    private var kept: LocalProfileEntity? = null
    /** A slow phone: reading and writing take a while. */
    private val profile = SavedProfile(read = { val now = kept; delay(20); now }, write = { delay(20); kept = it })

    /** The sign-in used to put back the copy without the phone, and the app asked to sign in again. */
    @Test
    fun theNewPhoneSurvivesTheSignIn() {
        runBlocking {
            launch { profile.change { it.copy(email = "a@example.com") } }
            launch { profile.change { it.copy(phone = "+996555123456", displayName = "Тест") } }
            launch { profile.change { it.copy(bonusPoints = it.bonusPoints + 10) } }
        }
        val saved = checkNotNull(kept)
        assertEquals(listOf("+996555123456", "Тест", "a@example.com"), listOf(saved.phone, saved.displayName, saved.email))
        assertEquals(LocalProfileEntity().bonusPoints + 10, saved.bonusPoints)
    }

    /** Two sendings right after a registration: both found no profile in the database, one was refused with the name in it. */
    @Test
    fun theSendingsGoOneAfterAnotherWithTheNewestProfile() {
        val sent = mutableListOf<String>()
        var now = 0
        var most = 0
        suspend fun send(it: LocalProfileEntity) {
            most = maxOf(most, ++now); delay(50); sent += it.displayName; now--
        }
        runBlocking {
            launch { profile.change { it.copy(phone = "+996555123456") }; profile.send("a", { Result.success(null) }, ::send) }
            launch { delay(30); profile.change { it.copy(displayName = "Тест") }; profile.send("a", { Result.success(null) }, ::send) }
        }
        assertEquals(1, most)
        assertEquals("Тест", sent.last())
    }

    private val there = UserProfileDto(displayName = "Айбек", phone = "+996555112233", homeAddress = "Манаса 40", bonusPoints = 120)

    /** Signing in on a new phone used to send the empty copy and wipe the name, the number, the addresses and the points. */
    @Test
    fun aNewPhoneTakesTheProfileInsteadOfWipingIt() {
        val sent = mutableListOf<LocalProfileEntity>()
        runBlocking {
            profile.signedIn("a", another = false)
            launch { profile.change { it.copy(email = "aibek@example.com") }; profile.send("a", { delay(60); Result.success(there) }) { sent += it } }
            // Typed in the sign-in window while the database was still answering: it goes over the old one.
            launch { delay(30); profile.change { it.copy(phone = "+996700000000") }; profile.send("a", { error("asked twice") }) { sent += it } }
        }
        assertEquals(listOf("Айбек", "+996700000000", "Манаса 40", "aibek@example.com"), sent.last().run { listOf(displayName, phone, homeAddress, email) })
        assertEquals(listOf(120, 120), sent.map { it.bonusPoints })
        assertEquals(sent.last(), kept)
    }

    /** Nothing goes out until the database has answered; then what waited is sent. */
    @Test
    fun withoutAnAnswerNothingIsSent() {
        val sent = mutableListOf<LocalProfileEntity>()
        runBlocking {
            profile.signedIn("a", another = false)
            profile.change { it.copy(workAddress = "Чуй 1") }
            profile.send("a", { Result.failure(IllegalStateException("no connection")) }) { sent += it }
            assertEquals(emptyList<LocalProfileEntity>(), sent)
            assertEquals(false, profile.isJoined("a"))
            // An old answer from the phone's memory only says that it is time to try again.
            assertEquals(true, profile.fromDatabase("a", there))
            profile.send("a", { Result.success(there) }) { sent += it }
        }
        assertEquals(listOf("Айбек", "Чуй 1"), sent.single().run { listOf(displayName, workAddress) })
    }

    /** One person signed out, another signed in on the same phone: the number and the addresses do not go to their account. */
    @Test
    fun anotherPersonStartsWithTheirOwnProfile() {
        kept = LocalProfileEntity(displayName = "Айбек", phone = "+996555112233", homeAddress = "Манаса 40", bonusPoints = 120, language = "KG")
        val sent = mutableListOf<LocalProfileEntity>()
        runBlocking {
            profile.send("a", { Result.success(there) }) { }
            profile.signedOut()
            profile.change { it.copy(phone = "+996700000000", displayName = "Аида") }
            profile.signedIn("b", another = true)
            profile.send("b", { Result.success(null) }) { sent += it }
        }
        assertEquals(LocalProfileEntity(displayName = "Аида", phone = "+996700000000", language = "KG"), sent.single())
    }

    /** The phone went off right after another person signed in, and the copy of the first one came back. */
    @Test
    fun aCopyWithAnotherNumberFillsNothing() {
        kept = LocalProfileEntity(displayName = "Айбек", phone = "+996555112233", homeAddress = "Манаса 40", language = "KG")
        val sent = mutableListOf<LocalProfileEntity>()
        runBlocking {
            profile.signedIn("b", another = false)
            profile.send("b", { Result.success(UserProfileDto(displayName = "Аида", phone = "+996700000000")) }) { sent += it }
        }
        assertEquals(listOf("Аида", "+996700000000", "", "KG"), sent.single().run { listOf(displayName, phone, homeAddress, language) })
    }

    @Test
    fun onlyANameThePersonGaveIsTheirs() {
        assertEquals(listOf(true, false, false, false, false), listOf("Айгуль", "Пассажир", "Пользователь KG Taxi", " ", null).map(::isOwnName))
    }

    @Test
    fun madeUpValuesOfOldVersionsAreDropped() {
        kept = LocalProfileEntity().copy(phone = "+996 555 010 996", homeAddress = "Манаса 40")
        val saved = runBlocking { profile.change { it } }
        assertEquals(listOf("", "Манаса 40"), listOf(saved.phone, saved.homeAddress))
    }
}
