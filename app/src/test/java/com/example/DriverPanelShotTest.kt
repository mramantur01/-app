package com.example

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DriverIncomingOrder
import com.example.data.model.DriverOrderStage
import com.example.ui.components.DriverActiveOrderExecutionSheet
import com.example.ui.components.DriverGreen
import com.example.ui.components.DriverNavBannerAuto
import com.example.ui.theme.KgTaxiTheme
import com.example.util.NavGuidance
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w380dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DriverPanelShotTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val order = DriverIncomingOrder(
        id = "1", passengerName = "Amantur Bapanov", passengerRating = 4.8, serviceType = com.example.data.model.ServiceType.TAXI,
        tariffName = "Межгород", pickupAddress = "Кольбаева, 12, Бишкек", dropoffAddress = "Джалал-Абад", distanceKm = 9.1, durationMin = 27,
        grossFareSom = 2000, upfrontNetEarningsSom = 2000, paymentMethodLabel = "Наличные или QR", passengerTrips = 20, passengerPhone = "+996700000000"
    )

    private fun snap(name: String) = rule.runOnIdle {
        val view = rule.activity.window.decorView
        val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bitmap))
        java.io.File("build/$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun panel() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            KgTaxiTheme {
                Box(Modifier.fillMaxSize().background(Color(0xFFD9E4DD))) {
                    Column(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(12.dp)) {
                        Surface(color = DriverGreen, contentColor = Color.White, shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Text("ПРИЛОЖЕНИЕ ВОДИТЕЛЯ  •  заказ принят, вы на месте", fontWeight = FontWeight.Bold, modifier = Modifier.padding(12.dp))
                        }
                        Spacer(Modifier.height(10.dp))
                        DriverNavBannerAuto(NavGuidance("Вы на месте", "", 0, "", "arrive", 0.0, 0, true), DriverOrderStage.EN_ROUTE_TO_PICKUP)
                    }
                    Box(Modifier.align(Alignment.BottomCenter)) {
                        DriverActiveOrderExecutionSheet(
                            order = order, stage = DriverOrderStage.EN_ROUTE_TO_PICKUP, waitingSeconds = 0, unreadMessages = 0, sentPhrases = emptySet(),
                            onQuickMessage = {}, onAdvanceStage = {}, onCancelOrder = {}, onOpenChat = {}, onOpenElqr = {}, onOpenMeetGreet = {}, onHeight = {}
                        )
                    }
                }
            }
        }
        rule.mainClock.advanceTimeBy(300)
        snap("driver_panel_1_start")
        rule.mainClock.advanceTimeBy(2500)
        snap("driver_panel_2_after_2s")
        rule.mainClock.advanceTimeBy(4500)
        snap("driver_panel_3_after_6s")
    }
}
