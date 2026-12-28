package com.example

import com.example.data.local.LocalProfileEntity
import com.example.data.local.SavedProfile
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

    @Test
    fun madeUpValuesOfOldVersionsAreDropped() {
        kept = LocalProfileEntity().copy(phone = "+996 555 010 996", homeAddress = "Манаса 40")
        val saved = runBlocking { profile.change { it } }
        assertEquals(listOf("", "Манаса 40"), listOf(saved.phone, saved.homeAddress))
    }
}
