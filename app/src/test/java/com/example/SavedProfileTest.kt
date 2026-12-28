package com.example

import com.example.data.local.LocalProfileEntity
import com.example.data.local.SavedProfile
import com.example.data.local.isOwnName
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
            launch { profile.change { it.copy(phone = "+996555123456") }; profile.send(::send) }
            launch { delay(30); profile.change { it.copy(displayName = "Тест") }; profile.send(::send) }
        }
        assertEquals(1, most)
        assertEquals("Тест", sent.last())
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
