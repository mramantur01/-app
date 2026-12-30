package com.example

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.example.data.db.Accounts
import com.example.data.db.Cloud
import com.example.data.db.Db
import com.example.data.model.DriverIncomingOrder
import com.example.data.model.DriverOrderStage
import com.example.i18n.AppLanguage
import com.example.i18n.stringsFor
import com.example.ui.KgTaxiUiState
import com.example.ui.components.DriverLineMapCockpit
import com.example.ui.components.DriverMap
import com.example.ui.theme.KgTaxiTheme
import com.example.util.NavGuidance
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Nothing over the driver's map covers anything else, on an order and without one: the turn, the round buttons, SOS, the card, GO. On every size of phone. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DriverMapRoomTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val realMap = DriverMap.google

    @Before fun noFirebase() {
        Cloud.accounts = Offline.of(Accounts::class.java) as Accounts
        Cloud.database = { Offline.of(Db::class.java) as Db }
        DriverMap.google = { view -> Box(view.modifier.background(Color(0xFFD9E4DD))) }
    }

    @After fun mapBack() { DriverMap.google = realMap }

    private val order = DriverIncomingOrder(
        id = "1", passengerName = "Айгуль", passengerRating = 4.9, serviceType = com.example.data.model.ServiceType.TAXI,
        tariffName = "Такси", pickupAddress = "Проспект Чуй, 147", dropoffAddress = "Проспект Манаса, 40", distanceKm = 2.3, durationMin = 5,
        grossFareSom = 180, upfrontNetEarningsSom = 155, paymentMethodLabel = "Наличные или QR", passengerTrips = 12, passengerPhone = "+996700000000"
    )

    private fun place(tag: String): Rect = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    private fun check(name: String, stage: DriverOrderStage) {
        val height = show(
            name, bottom = 0,
            KgTaxiUiState(
                driverOnline = true, driverAcceptedOrder = order, driverOrderStage = stage,
                driverNav = NavGuidance("Поверните налево", "Бейшеналиева көчөсү", 100, "left", "turn", 0.2, 1, false)
            )
        )
        apart(
            name, "driver_line_settings_button", "driver_nav_banner", "driver_last_order", "driver_order_go_home", "driver_order_heading",
            "driver_sos_102_button", "driver_active_execution_card"
        )
        val slide = place("driver_complete_order_button")
        assertTrue("$name: the slide is off the screen", slide.bottom <= height && slide.height > 0)
    }

    /** No order: the bottom tabs take their part of the screen too. */
    private fun idle(name: String, online: Boolean) {
        show(name, bottom = TABS, KgTaxiUiState(driverOnline = online))
        apart(
            name, "driver_line_settings_button", "driver_sos_idle_button", "driver_preorders_button", "driver_demand_button", "hud_area", "hud_go_home",
            "driver_locate_me", "hud_heading", if (online) "driver_waiting_card" else "driver_online_toggle_button"
        )
    }

    private fun show(name: String, bottom: Int, state: KgTaxiUiState): Int {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            KgTaxiTheme {
                Box(Modifier.fillMaxSize().padding(top = HEADER.dp, bottom = bottom.dp)) {
                    DriverLineMapCockpit(
                        strings = stringsFor(AppLanguage.RU),
                        state = state,
                        onToggleOnline = {}, onAcceptOrder = {}, onSkipOrder = {}, onAdvanceStage = {}, onCancelAcceptedOrder = {}, onToggleSurgeMap = {},
                        onToggleAutoAccept = {}, onToggleHomeFilter = {}, onToggleCoffeeBreak = {}, onAcceptBackToBack = {}, onDeclineBackToBack = {},
                        onOpenDriverPassengerChat = {}, onSelectCity = {}, onOpenEarningsTab = {}, onOpenProTab = {}, onOpenVoiceControl = {},
                        onOpenElqrDialog = {}, onOpenMeetGreetPlacard = {}, onTriggerSos = {}
                    )
                }
            }
        }
        rule.mainClock.advanceTimeBy(2500)
        val view = rule.activity.window.decorView
        val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(android.graphics.Canvas(bitmap)) }
        java.io.File("build/driver_room_$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        return view.height
    }

    private fun apart(name: String, vararg tags: String) {
        val places = tags.associateWith(::place)
        for ((a, first) in places) for ((b, second) in places) if (a < b) {
            val over = first.intersect(second)
            assertTrue("$name: $a $first and $b $second cover each other", over.width <= 1f || over.height <= 1f)
        }
    }

    @Config(sdk = [36], qualifiers = "w360dp-h640dp-xhdpi") @Test fun smallPhoneNoOrder() = idle("small_off", online = false)
    @Config(sdk = [36], qualifiers = "w360dp-h640dp-xhdpi") @Test fun smallPhoneOnTheLine() = idle("small_line", online = true)
    @Config(sdk = [36], qualifiers = "w360dp-h720dp-xhdpi") @Test fun shortPhoneOnTheLine() = idle("short_line", online = true)
    @Config(sdk = [36], qualifiers = "w360dp-h780dp-xhdpi") @Test fun commonPhoneNoOrder() = idle("common_off", online = false)
    @Config(sdk = [36], qualifiers = "w360dp-h780dp-xhdpi") @Test fun commonPhoneOnTheLine() = idle("common_line", online = true)
    @Config(sdk = [36], qualifiers = "w402dp-h874dp-xhdpi") @Test fun iphoneOnTheLine() = idle("iphone_line", online = true)
    @Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi") @Test fun tallPhoneNoOrder() = idle("tall_off", online = false)
    @Config(sdk = [36], qualifiers = "w360dp-h640dp-xhdpi") @Test fun smallPhone() = check("small", DriverOrderStage.EN_ROUTE_TO_PICKUP)
    @Config(sdk = [36], qualifiers = "w360dp-h640dp-xhdpi") @Test fun smallPhoneInTrip() = check("small_trip", DriverOrderStage.IN_TRIP)
    @Config(sdk = [36], qualifiers = "w360dp-h780dp-xhdpi") @Test fun commonPhone() = check("common", DriverOrderStage.EN_ROUTE_TO_PICKUP)
    @Config(sdk = [36], qualifiers = "w360dp-h780dp-xhdpi") @Test fun commonPhoneWaiting() = check("common_wait", DriverOrderStage.WAITING_AT_PICKUP)
    @Config(sdk = [36], qualifiers = "w402dp-h874dp-xhdpi") @Test fun iphone() = check("iphone", DriverOrderStage.EN_ROUTE_TO_PICKUP)
    @Config(sdk = [36], qualifiers = "w402dp-h874dp-xhdpi") @Test fun iphoneInTrip() = check("iphone_trip", DriverOrderStage.IN_TRIP)
    @Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi") @Test fun tallPhone() = check("tall", DriverOrderStage.EN_ROUTE_TO_PICKUP)

    private companion object { const val HEADER = 120; const val TABS = 104 }
}
