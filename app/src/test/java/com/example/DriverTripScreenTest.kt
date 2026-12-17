package com.example

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.example.data.firebase.RideStatus
import com.example.data.firebase.SharedRide
import com.example.ui.KgTaxiUiState
import com.example.ui.screens.DriverTripPage
import com.example.ui.theme.KgTaxiTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w400dp-h900dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DriverTripScreenTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val at = System.currentTimeMillis() + 20 * 60 * 60_000L

    private fun ride(id: String, name: String, status: String, seats: Int, price: Int, address: String) = SharedRide(
        id = id, passengerId = id, passengerName = name, passengerPhone = "+996700000000", status = status, driverId = "d",
        driverName = null, driverCar = null, driverPlate = null, driverPayPhone = null, serviceType = "INTERCITY", city = "Бишкек",
        pickupAddress = address, dropoffAddress = "Чолпон-Ата", pickupLat = 42.87, pickupLng = 74.6, dropoffLat = 42.65,
        dropoffLng = 77.08, priceSom = price, comment = null, driverLat = null, driverLng = null, scheduledAtMillis = at, seats = seats
    )

    @Test
    fun showsPassengersSeatsAndFittingOrders() {
        val first = ride("1", "Айгуль", RideStatus.BOOKED, 1, 900, "проспект Чуй, 203")
        val second = ride("2", "Бакыт", RideStatus.BOOKED, 2, 1500, "Киевская, 92")
        val state = KgTaxiUiState(
            driverHistory = listOf(first, second),
            driverOpenPreorders = listOf(ride("3", "Нурлан", RideStatus.SEARCHING, 2, 1500, "проспект Чуй, 150"))
        )
        var taken = ""
        var started = 0
        rule.setContent {
            KgTaxiTheme {
                DriverTripPage(state, first, emptyList(), { _, _, _ -> true }, { taken = it }, {}, {}, { started = it.size }, {}, {})
            }
        }
        rule.onNodeWithText("Занято 3 из 7", substring = true).assertExists()
        rule.runOnIdle {
            val view = rule.activity.window.decorView
            val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            java.io.File("build/trip.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        rule.onNodeWithTag("trip_take_3").performScrollTo().performClick()
        rule.onNodeWithTag("trip_start").performClick()
        assertEquals("3", taken)
        assertEquals(2, started)
    }
}
