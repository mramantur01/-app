package com.example

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.example.data.firebase.IntercityTrip
import com.example.data.firebase.TripRequest
import com.example.ui.screens.DiscountRequestCard
import com.example.ui.screens.TripSeatMap
import com.example.ui.theme.KgTaxiTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w400dp-h1700dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TripSeatsShotTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val trip = IntercityTrip("t1", "d", "Азамат", "Toyota Camry", "01KG123ABC", "Бишкек", "Джалал-Абад", 0L, 4, 2, 2000, "", "open", listOf("a", "b"), listOf(1, 3))

    @Test
    fun readyScreens() {
        rule.setContent {
            KgTaxiTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Пассажир выбирает место (серые заняты)", style = MaterialTheme.typography.titleSmall)
                        TripSeatMap(total = 4, taken = setOf(1, 3), selected = setOf(4), onToggle = {})
                        Text("Водитель видит занятые места", style = MaterialTheme.typography.titleSmall)
                        TripSeatMap(total = 4, taken = setOf(1, 3), names = mapOf(1 to "Айбек", 3 to "Нурлан"))
                        Text("Водитель: запрос скидки", style = MaterialTheme.typography.titleSmall)
                        DiscountRequestCard(trip, TripRequest("p", "Айбек", "0700", listOf(4), TripRequest.PENDING, 0)) { }
                        Text("7 мест", style = MaterialTheme.typography.titleSmall)
                        TripSeatMap(total = 7, taken = setOf(2, 5), selected = setOf(3), onToggle = {})
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.runOnIdle {
            val view = rule.activity.window.decorView
            val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            java.io.File("build/tripseats.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
