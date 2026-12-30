package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.example.data.db.Accounts
import com.example.data.db.Cloud
import com.example.data.db.Db
import com.example.data.model.DriverIncomingOrder
import com.example.data.model.DriverOrderStage
import com.example.data.model.GeoPoint
import com.example.data.model.ServiceType
import com.example.i18n.AppLanguage
import com.example.i18n.stringsFor
import com.example.ui.KgTaxiUiState
import com.example.ui.components.DriverLineMapCockpit
import com.example.ui.components.DriverMap
import com.example.ui.components.DriverMapView
import com.example.ui.theme.KgTaxiTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the driver's map shows: an offered order whole, the driver on the way, and the driver again when there is no order. */
@RunWith(RobolectricTestRunner::class)
class DriverMapViewTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val realMap = DriverMap.google
    private lateinit var seen: DriverMapView

    @Before fun ownMap() {
        Cloud.accounts = Offline.of(Accounts::class.java) as Accounts
        Cloud.database = { Offline.of(Db::class.java) as Db }
        DriverMap.google = { seen = it; Box(it.modifier) {} }
    }

    @After fun mapBack() { DriverMap.google = realMap }

    private val me = GeoPoint(42.8746, 74.5698)
    private val from = GeoPoint(42.8752, 74.5706)
    private val to = GeoPoint(42.8655, 74.5868)
    private val order = DriverIncomingOrder(
        id = "1", passengerName = "Айгуль", passengerRating = 4.9, serviceType = ServiceType.TAXI,
        tariffName = "Такси", pickupAddress = "А", dropoffAddress = "Б", distanceKm = 2.3, durationMin = 5, grossFareSom = 180,
        upfrontNetEarningsSom = 155, paymentMethodLabel = "Наличные", passengerTrips = 12, passengerPhone = "+996700000000",
        pickupPoint = from, dropoffPoint = to
    )

    private var state by mutableStateOf(KgTaxiUiState(driverOnline = true, driverGpsPoint = me))
    private var skipped = 0

    private fun open() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            KgTaxiTheme {
                DriverLineMapCockpit(
                    strings = stringsFor(AppLanguage.RU), state = state,
                    onToggleOnline = {}, onAcceptOrder = {}, onSkipOrder = { skipped++ }, onAdvanceStage = {}, onCancelAcceptedOrder = {}, onToggleSurgeMap = {},
                    onToggleAutoAccept = {}, onToggleHomeFilter = {}, onToggleCoffeeBreak = {}, onAcceptBackToBack = {}, onDeclineBackToBack = {},
                    onOpenDriverPassengerChat = {}, onSelectCity = {}, onOpenEarningsTab = {}, onOpenProTab = {}, onOpenVoiceControl = {},
                    onOpenElqrDialog = {}, onOpenMeetGreetPlacard = {}, onTriggerSos = {}
                )
            }
        }
        pass(1500)
    }

    private fun pass(millis: Long) {
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(millis)
        rule.waitForIdle()
    }

    @Test
    fun theOrderWholeThenTheDriver() {
        open()
        val before = seen.locateTick
        assertTrue(seen.fitTo.isEmpty())

        state = state.copy(driverIncomingOrders = listOf(order))
        pass(1500)
        assertEquals("the whole order", listOf(from, to), seen.fitTo)
        assertEquals(listOf("A", "B", ""), seen.pins.map { it.label })
        assertTrue("the card covers the map from below: ${seen.coveredBottom}", seen.coveredBottom.value > 100f)
        val offered = seen.locateTick
        state = state.copy(driverLocateTick = 5)
        pass(1500)
        assertEquals("the offered order stays on the map", offered, seen.locateTick)

        state = state.copy(driverIncomingOrders = emptyList())
        pass(1500)
        assertTrue(seen.fitTo.isEmpty())
        assertTrue("the map comes back to the driver", seen.locateTick > before)

        state = state.copy(driverAcceptedOrder = order, driverOrderStage = DriverOrderStage.EN_ROUTE_TO_PICKUP, driverPosition = me)
        pass(1500)
        assertEquals("on the way the map stays on the driver", me, seen.follow)
        val moved = GeoPoint(42.8720, 74.5760)
        state = state.copy(driverGpsPoint = moved)
        pass(1500)
        assertEquals("the newest place", moved, seen.follow)

        state = state.copy(driverAcceptedOrder = null)
        pass(1500)
        assertNull(seen.follow)
    }

    @Test
    fun theOfferWaitsForTheMark() {
        state = state.copy(driverIncomingOrders = listOf(order), driverPendingPassengerRating = order)
        open()
        pass(15_000)
        assertEquals("an offer under the window of the last trip is not lost", 0, skipped)
        state = state.copy(driverPendingPassengerRating = null)
        pass(5_000)
        assertEquals("the ten seconds start when the window is closed", 0, skipped)
        pass(9_000)
        assertEquals(1, skipped)
    }
}
