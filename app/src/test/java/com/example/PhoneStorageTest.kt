package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.firebase.Doc
import com.example.data.local.KgTaxiDatabase
import com.example.data.local.LocalSavedPlaceEntity
import com.example.data.local.getInstance
import com.example.data.model.SavedPlaceDto
import com.example.data.model.TripRecordDto
import com.example.data.model.UserProfileDto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The phone's own database and the cloud records that fill it, now in the code shared with the iPhone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PhoneStorageTest {
    private class FakeDoc(override val id: String, private val data: Map<String, Any?>) : Doc {
        override fun exists() = true
        override fun getString(field: String) = data[field] as String?
        override fun getLong(field: String) = (data[field] as Number?)?.toLong()
        override fun getDouble(field: String) = (data[field] as Number?)?.toDouble()
        override fun getBoolean(field: String) = data[field] as Boolean?
        override fun get(field: String) = data[field]
        override fun getMillis(field: String, estimate: Boolean) = data[field] as Long?
    }

    @Test
    fun savedPlaceIsKeptAndRemoved() = runBlocking {
        val dao = KgTaxiDatabase.getInstance(ApplicationProvider.getApplicationContext<Context>()).dao()
        val home = LocalSavedPlaceEntity("home", "Дом", "Киевская, 1", "Бишкек", 42.87, 74.59, "HOME", 5.0)
        dao.upsertSavedPlace(home)
        assertEquals(home, dao.observeSavedPlaces().first().single { it.id == "home" })
        dao.deleteSavedPlace("home")
        assertNull(dao.observeSavedPlaces().first().firstOrNull { it.id == "home" })
    }

    @Test
    fun missingFieldsKeepTheirDefaults() {
        assertEquals(UserProfileDto(id = "u1"), UserProfileDto.from(FakeDoc("u1", emptyMap())))
        assertEquals(TripRecordDto(id = "t1"), TripRecordDto.from(FakeDoc("t1", emptyMap())))
        assertEquals(SavedPlaceDto(id = "p1"), SavedPlaceDto.from(FakeDoc("p1", emptyMap())))
    }

    @Test
    fun tripIsReadFromTheCloud() {
        // The database gives whole numbers for prices and may give a whole number for a distance.
        val doc = FakeDoc("t2", mapOf("pickupAddress" to "Чуй, 203", "distanceKm" to 7L, "totalPriceSom" to 348L, "businessTrip" to true, "createdAt" to 1_766_700_000_123L))
        val trip = TripRecordDto.from(doc)
        assertEquals("Чуй, 203", trip.pickupAddress)
        assertEquals(7.0, trip.distanceKm, 0.0)
        assertEquals(348L, trip.totalPriceSom)
        assertEquals(true, trip.businessTrip)
        assertEquals(1_766_700_000_123L, trip.createdAtMillis)
    }

    /** iPhone: a notice a week and a day before each date of the car, once; the look on opening the page keeps quiet then. */
    @Test
    fun carDatesHaveTheirAlarms() {
        val c = ApplicationProvider.getApplicationContext<Context>()
        val now = com.example.util.millisOf(2026, 12, 1, 12)
        val due = com.example.util.millisOf(2026, 12, 5)
        com.example.ui.components.DriverNotes.setReminder(c, "oil", due)
        val alarms = com.example.util.DriverReminders.carAlarms(c, now)
        // A week before has already passed: only the day before is left.
        assertEquals(listOf(com.example.util.millisOf(2026, 12, 4, 10)), alarms.map { it.at })
        assertEquals(alarms, com.example.util.DriverReminders.carAlarms(c, now))
        com.example.ui.components.DriverNotes.setReminder(c, "oil", 0L)
        assertEquals(emptyList<Any>(), com.example.util.DriverReminders.carAlarms(c, now))
    }
}
