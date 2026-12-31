package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.example.data.model.ActiveRideState
import com.example.data.model.DisplayCurrency
import com.example.data.model.GeoPoint
import com.example.data.model.ON_ITS_WAY
import com.example.data.model.PaymentMethod
import com.example.data.model.ServiceType
import com.example.data.model.TripStatus
import com.example.ui.components.ActiveTripCard
import com.example.ui.theme.KgTaxiTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Without a connection the page must not say that a driver is being looked for: nobody has the order yet. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h780dp-xxhdpi")
class OrderNotSentTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun card(id: String, waited: Long, food: Boolean = false) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            KgTaxiTheme {
                ActiveTripCard(
                    strings = com.example.i18n.stringsFor(com.example.i18n.AppLanguage.RU),
                    ride = ActiveRideState(
                        tripId = id, serviceType = if (food) ServiceType.FOOD else ServiceType.TAXI, tariffName = "Комфорт", city = "Бишкек",
                        pickupAddress = "Чуй 147", dropoffAddress = "Манаса 40", pickupPoint = GeoPoint(42.87, 74.57), dropoffPoint = GeoPoint(42.86, 74.59),
                        distanceKm = 2.0, durationMin = 5, totalPriceSom = 138, paymentMethod = PaymentMethod.CASH, status = TripStatus.SEARCHING,
                        driverName = "Ищем водителя…", driverCar = "", driverRating = 0.0, driverEtaMin = 0, safetyPin = "1234", progress = 0f
                    ),
                    displayCurrency = DisplayCurrency.KGS, unreadMessages = 0,
                    onOpenDriverChat = {}, onTriggerSos = {}, onTriggerRideCheck = {}, onDismissRideCheck = {}, onEditDestination = {}, onCompleteNow = {}, onCancelRide = {}
                )
            }
        }
        rule.mainClock.advanceTimeBy(waited)
    }

    private val notSent get() = rule.onNodeWithText("Нет связи: заказ ещё не отправлен")

    @Test fun silentServerIsTold() {
        card(ON_ITS_WAY + 1, waited = 9_000)
        notSent.assertIsDisplayed()
        rule.onNodeWithText("Отправим сами, когда появится интернет").assertIsDisplayed()
        rule.onNodeWithText("Ищем ближайшего водителя...").assertDoesNotExist()
        rule.onNodeWithText("Отменить заказ").assertExists()
    }

    @Test fun foodToo() { card(ON_ITS_WAY + 1, waited = 9_000, food = true); notSent.assertIsDisplayed() }

    @Test fun usualSendingScaresNobody() { card(ON_ITS_WAY + 1, waited = 3_000); notSent.assertDoesNotExist(); rule.onNodeWithText("Ищем ближайшего водителя...").assertIsDisplayed() }

    @Test fun acceptedOrderIsSearched() { card("AbC123", waited = 20_000); notSent.assertDoesNotExist(); rule.onNodeWithText("Ищем ближайшего водителя...").assertIsDisplayed() }
}
