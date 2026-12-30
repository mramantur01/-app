package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.example.data.model.ActiveRideState
import com.example.data.model.GeoPoint
import com.example.data.model.KgGeoCatalog
import com.example.data.model.PaymentMethod
import com.example.data.model.ServiceType
import com.example.data.model.TripStatus
import com.example.i18n.AppLanguage
import com.example.i18n.stringsFor
import com.example.ui.components.InteractiveKgMap
import com.example.ui.components.TripMap
import com.example.ui.components.TripMapView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the passenger sees on the map of a running order: A and B, the way, and the car only when there is one. */
@RunWith(RobolectricTestRunner::class)
class TripMapTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val realMap = TripMap.google
    private lateinit var seen: TripMapView

    @Before fun ownMap() { TripMap.google = { seen = it; Box {} } }
    @After fun mapBack() { TripMap.google = realMap }

    private val from = GeoPoint(42.8752, 74.5706)
    private val to = GeoPoint(42.8655, 74.5868)
    private val car = GeoPoint(42.8800, 74.5800)

    private fun ride(status: TripStatus, car: GeoPoint?, minutes: Int = 0) = ActiveRideState(
        tripId = "1", serviceType = ServiceType.TAXI, tariffName = "Комфорт", city = "Бишкек", pickupAddress = "А", dropoffAddress = "Б",
        pickupPoint = from, dropoffPoint = to, distanceKm = 2.0, durationMin = 7, totalPriceSom = 138, paymentMethod = PaymentMethod.CASH,
        status = status, driverName = "Азамат", driverCar = "", driverRating = 5.0, driverEtaMin = minutes, safetyPin = "", progress = 0f, driverPoint = car
    )

    @Test
    fun theMapFollowsTheOrder() {
        var ride by mutableStateOf(ride(TripStatus.SEARCHING, null))
        rule.setContent {
            InteractiveKgMap(
                strings = stringsFor(AppLanguage.RU), city = KgGeoCatalog.cityByName("Бишкек"), pickupPoint = from, dropoffPoint = to,
                waypoints = emptyList(), routePolyline = emptyList(), routeFromOsrm = false, distanceKm = 2.0, durationMin = 7,
                nearbyDrivers = emptyList(), activeRide = ride, showSurgeHeatmap = false, showTrafficOverlay = false, mapPickModeIsDropoff = true,
                darkTheme = false, offlineMode = false, onSelectCity = {}, onTapMapPoint = {}, onTogglePickTarget = {}, onLocateGps = {},
                onToggleSurge = {}, onToggleTraffic = {}, onVoiceSearch = {}, onOpenAiAssistant = {}
            )
        }
        rule.waitForIdle()
        assertEquals("no car while a driver is looked for", listOf("A", "B"), seen.pins.map { it.label })
        assertEquals(listOf(from, to), seen.fitTo)
        assertEquals(listOf(from, to), seen.route)

        ride = ride(TripStatus.ASSIGNED, car, minutes = 4)
        rule.waitForIdle()
        assertEquals("the car and the passenger", listOf(car, from), seen.fitTo)
        val mark = seen.pins.single { it.point == car }
        assertTrue(mark.bubble.orEmpty(), mark.bubble.orEmpty().contains("4 мин"))

        ride = ride(TripStatus.IN_PROGRESS, car)
        rule.waitForIdle()
        assertEquals("the car and where it goes", listOf(car, to), seen.fitTo)
    }
}
