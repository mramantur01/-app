package com.example

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firebase.IntercityTrip
import com.example.data.firebase.TripMessage
import com.example.data.firebase.TripRequest
import com.example.ui.components.DriverGreen
import com.example.ui.screens.*
import com.example.ui.theme.KgTaxiTheme
import com.example.ui.theme.KgTurquoise
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w380dp-h1700dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TripPagesShotTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val at = System.currentTimeMillis() + 36 * 3600_000L
    private val trip4 = IntercityTrip("t1", "d", "Азамат", "Toyota Camry", "01KG123ABC", "Бишкек", "Джалал-Абад", at, 4, 2, 2000, "Беру багаж. Не курить", "open", listOf("a", "b"), listOf(1, 3))
    private val trip7 = IntercityTrip("t2", "d2", "Бакыт", "Toyota Alphard", "02KG777AAA", "Бишкек", "Джалал-Абад", at + 3600_000L * 3, 7, 6, 2000, "", "open", listOf("c"), listOf(2))

    private fun shot(name: String, content: @Composable () -> Unit) {
        rule.setContent { KgTaxiTheme { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() } } }
        rule.waitForIdle()
        rule.runOnIdle {
            val view = rule.activity.window.decorView
            val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            // Cut the empty space under the content.
            val bg = bitmap.getPixel(2, bitmap.height - 2)
            var last = bitmap.height - 1
            val row = IntArray(bitmap.width)
            while (last > 0) {
                bitmap.getPixels(row, 0, bitmap.width, 0, last, bitmap.width, 1)
                if (row.any { it != bg }) break
                last--
            }
            val cropped = android.graphics.Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, minOf(bitmap.height, last + 48))
            java.io.File("build/$name.png").outputStream().use { cropped.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Composable
    private fun RoleBar(passenger: Boolean) {
        Surface(color = if (passenger) KgTurquoise else DriverGreen, contentColor = Color.White, modifier = Modifier.fillMaxWidth()) {
            Text(
                if (passenger) "ПРИЛОЖЕНИЕ ПАССАЖИРА  •  KG Taxi" else "ПРИЛОЖЕНИЕ ВОДИТЕЛЯ  •  KG Водитель",
                fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp).statusBarsPadding()
            )
        }
    }

    @Composable
    private fun Header(title: String) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp))
    }

    @Test fun passengerList() = shot("page_passenger_list") {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            RoleBar(true)
            Header("Межгород")
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField("Бишкек", {}, label = { Text("Откуда") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField("Джалал-Абад", {}, label = { Text("Куда") }, modifier = Modifier.fillMaxWidth())
                Text("Поездки водителей", fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth().height(392.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TripTile(trip4, { TripCarPhotoView(null) }, null, {}, Modifier.weight(1f).fillMaxHeight(), onChat = {})
                    TripTile(trip7, { TripCarPhotoView(null) }, "Ждём ответа водителя", {}, Modifier.weight(1f).fillMaxHeight(), onChat = {})
                }
                Row(Modifier.fillMaxWidth().height(392.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TripTile(trip4.copy(id = "t3", driverName = "Нурлан", driverCar = "Honda Odyssey"), { TripCarPhotoView(null) }, "Скидки нет", {}, Modifier.weight(1f).fillMaxHeight(), onChat = {})
                    TripTile(trip7.copy(id = "t4", driverName = "Эрлан", driverCar = "Mercedes Vito", seatsLeft = 3), { TripCarPhotoView(null) }, null, {}, Modifier.weight(1f).fillMaxHeight(), onChat = {})
                }
            }
        }
    }

    @Test fun passengerBooking() = shot("page_passenger_booking") {
        Column {
            RoleBar(true)
            Column(Modifier.padding(16.dp)) {
            Surface(shape = RoundedCornerShape(24.dp), tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Бишкек → Джалал-Абад", style = MaterialTheme.typography.titleLarge)
                    TripBookingContent(trip4, setOf(4), {}, "+996700123456", {}, true, {})
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        TextButton({}) { Text("Отмена") }
                        Button({}) { Text("Забронировать • 2000 сом") }
                    }
                }
            }
            }
        }
    }

    @Test fun driverPage() = shot("page_driver") {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            RoleBar(false)
            Header("Мои межгород поездки")
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TripCard(trip4) {
                    TripSeatMap(total = 4, taken = setOf(1, 3), names = mapOf(1 to "Айбек", 3 to "Нурлан"))
                    DiscountRequestCard(trip4, TripRequest("p", "Эрмек", "0700", listOf(4), TripRequest.PENDING, 0)) { }
                    Text("Айбек • Спереди • 2000 сом")
                    Text("Нурлан • Сзади в центре • 1800 сом")
                    DriverTripActions(true, {}, {}, {}, {}, {})
                }
                Button({}, colors = ButtonDefaults.buttonColors(containerColor = DriverGreen, contentColor = Color.White), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Новая поездка") }
            }
        }
    }

    @Test fun passengerChat() = shot("page_passenger_chat") {
        Column {
            RoleBar(true)
            Column(Modifier.padding(16.dp)) {
                Surface(shape = RoundedCornerShape(24.dp), tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Азамат • Toyota Camry", style = MaterialTheme.typography.titleLarge)
                        TripChatContent(
                            listOf(
                                TripMessage("1", false, "Здравствуйте! Можно с большим чемоданом?", 1),
                                TripMessage("2", true, "Да, багажник большой. Забираю у автовокзала.", 2),
                                TripMessage("3", false, "Хорошо. Дам вам знать, когда выберу место.", 3)
                            ), false, "", {}, {}, "Номер телефона писать нельзя. Он откроется после брони."
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextButton({}) { Text("Закрыть") } }
                    }
                }
            }
        }
    }
}
