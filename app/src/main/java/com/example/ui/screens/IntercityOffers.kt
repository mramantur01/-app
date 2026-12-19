package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.firebase.IntercityRepository
import com.example.data.firebase.RideOffer
import com.example.data.firebase.SharedRide
import com.example.i18n.t
import com.example.ui.components.DriverGreen
import com.example.ui.components.DriverGreenDark
import kotlinx.coroutines.launch

/** Driver: passengers' open intercity orders, filtered by the direction the driver drives (default: any). */
@Composable
internal fun DriverPassengerOrders(
    orders: List<SharedRide>, myUid: String?, myCar: String, myPlate: String,
    repo: IntercityRepository, onOffer: (String, Int) -> Unit, onMessage: (String) -> Unit,
    /** Orders where a passenger already took my offer: the trip is mine now. */
    booked: List<SharedRide> = emptyList(), onStart: (SharedRide) -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var route by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val all = orders.filter { it.serviceType == "INTERCITY" }
    val routes = all.map { "${it.city} → ${it.dropoffAddress}" }.distinct().sorted()
    val shown = all.filter { route.isBlank() || "${it.city} → ${it.dropoffAddress}" == route }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().testTag("driver_passenger_orders")) {
        val mine = booked.filter { it.serviceType == "INTERCITY" }
        if (mine.isNotEmpty()) {
            Text(t("Ваши заказы: пассажир выбрал вас", "Сиздин буйрутмаларыңыз: жүргүнчү сизди тандады"), fontWeight = FontWeight.Bold, color = DriverGreenDark)
            mine.forEach { r ->
                Surface(shape = RoundedCornerShape(14.dp), color = DriverGreen.copy(alpha = 0.14f), modifier = Modifier.fillMaxWidth().testTag("driver_booked_order")) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${r.city} → ${r.dropoffAddress}", fontWeight = FontWeight.Bold)
                        Text(
                            listOfNotNull(r.scheduledAtMillis?.let { com.example.util.formatDeparture(it) }, t("${r.seats ?: 1} мест.", "${r.seats ?: 1} орун"), "${r.priceSom} сом").joinToString(" • "),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(r.pickupAddress, style = MaterialTheme.typography.bodySmall)
                        Text(r.passengerName.ifBlank { t("Пассажир", "Жүргүнчү") }, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            if (r.passengerPhone.isNotBlank()) OutlinedButton(
                                onClick = { runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:${r.passengerPhone}"))) } },
                                modifier = Modifier.weight(1f)
                            ) { Text(t("Позвонить", "Чалуу")) }
                            Button(
                                onClick = { onStart(r) },
                                colors = ButtonDefaults.buttonColors(containerColor = DriverGreen, contentColor = Color.White),
                                modifier = Modifier.weight(1f).testTag("driver_booked_start")
                            ) { Text(t("Начать поездку", "Сапарды баштоо")) }
                        }
                    }
                }
            }
        }
        Box {
            OutlinedButton(onClick = { menu = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().height(50.dp).testTag("orders_route")) {
                Text(t("Направление: ", "Багыт: ") + route.ifBlank { t("любое", "каалаган") }, modifier = Modifier.weight(1f), maxLines = 1)
                Icon(androidx.compose.material.icons.Icons.Default.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(t("Любое направление", "Каалаган багыт")) }, onClick = { route = ""; menu = false })
                routes.forEach { r -> DropdownMenuItem(text = { Text(r) }, onClick = { route = r; menu = false }) }
            }
        }
        if (shown.isEmpty()) {
            Text(t("Пока нет заказов пассажиров", "Азырынча жүргүнчүлөрдүн буйрутмалары жок"), style = MaterialTheme.typography.bodyMedium)
        }
        shown.forEach { r ->
            val my by remember(r.id, myUid) { myUid?.let { repo.observeMyOffer(r.id, it) } ?: kotlinx.coroutines.flow.flowOf(null) }.collectAsState(initial = null)
            var dialog by remember { mutableStateOf(false) }
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, DriverGreen.copy(alpha = 0.5f)), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${r.city} → ${r.dropoffAddress}", fontWeight = FontWeight.Bold)
                    Text(
                        listOfNotNull(r.scheduledAtMillis?.let { com.example.util.formatDeparture(it) }, t("${r.seats ?: 1} мест.", "${r.seats ?: 1} орун"), r.passengerName.substringBefore(' ').takeIf { it.isNotBlank() }).joinToString(" • "),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(t("Пассажир даёт ${r.priceSom} сом", "Жүргүнчү ${r.priceSom} сом берет"), color = DriverGreenDark, fontWeight = FontWeight.SemiBold)
                    val o = my
                    if (o != null && o.status == RideOffer.PENDING) {
                        Text(t("Ваше предложение: ${o.priceSom} сом. Ждём ответа пассажира.", "Сиздин сунушуңуз: ${o.priceSom} сом. Жүргүнчүнүн жообун күтөбүз."), style = MaterialTheme.typography.bodyMedium)
                        if (o.askDiscount) {
                            Text(t("Пассажир просит скидку. Дайте цену ниже:", "Жүргүнчү арзандатуу сурап жатат. Төмөнкү баа бериңиз:"), color = Color(0xFFB3261E), style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(100, 200, 300).map { o.priceSom - it }.filter { it >= 50 }.forEach { p ->
                                    OutlinedButton(onClick = { scope.launch { repo.lowerOffer(r.id, p).onFailure { onMessage(it.message.orEmpty()) } } }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("$p") }
                                }
                            }
                        }
                        TextButton(onClick = { scope.launch { repo.withdrawOffer(r.id) } }) { Text(t("Отозвать предложение", "Сунушту кайтарып алуу")) }
                    } else if (o != null) {
                        Text(t("Пассажир отказал", "Жүргүнчү баш тартты"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Button(onClick = { dialog = true }, colors = ButtonDefaults.buttonColors(containerColor = DriverGreen, contentColor = Color.White), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().testTag("order_offer")) {
                            Text(t("Предложить", "Сунуштоо"))
                        }
                    }
                }
            }
            if (dialog) {
                var price by remember { mutableStateOf(r.priceSom.toString()) }
                val value = price.toIntOrNull()
                val ok = value != null && value >= 50 && value <= r.priceSom * 3
                AlertDialog(
                    onDismissRequest = { dialog = false },
                    title = { Text(t("Предложить пассажиру", "Жүргүнчүгө сунуштоо")) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${r.city} → ${r.dropoffAddress}", fontWeight = FontWeight.SemiBold)
                            Text(t("Ваша машина: ${listOf(myCar, myPlate).filter { it.isNotBlank() }.joinToString(" · ")}", "Сиздин унаа: ${listOf(myCar, myPlate).filter { it.isNotBlank() }.joinToString(" · ")}"))
                            OutlinedTextField(
                                value = price, onValueChange = { price = it.filter(Char::isDigit).take(6) },
                                label = { Text(t("Цена за весь заказ, сом", "Бүт буйрутма үчүн баа, сом")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, isError = !ok,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(t("Телефоны откроются после того, как пассажир выберет вас.", "Телефондор жүргүнчү сизди тандагандан кийин ачылат."), style = MaterialTheme.typography.bodySmall)
                        }
                    },
                    confirmButton = { TextButton(enabled = ok, onClick = { onOffer(r.id, value!!); dialog = false }) { Text(t("Отправить предложение", "Сунушту жөнөтүү")) } },
                    dismissButton = { TextButton(onClick = { dialog = false }) { Text(t("Закрыть", "Жабуу")) } }
                )
            }
        }
    }
}

/** Passenger: drivers' offers for my pre-order, shown inside the teal card (white text). */
@Composable
internal fun PreorderOffersView(ride: SharedRide, onMessage: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val repo = remember { IntercityRepository(context) }
    val scope = rememberCoroutineScope()
    val offers by remember(ride.id) { repo.observeOffers(ride.id) }.collectAsState(initial = emptyList())
    if (offers.isEmpty()) return
    Text(t("Предложения водителей: ${offers.size}", "Айдоочулардын сунуштары: ${offers.size}"), fontWeight = FontWeight.Bold, color = Color.White)
    offers.forEach { o ->
        Surface(shape = RoundedCornerShape(12.dp), color = Color.White, contentColor = Color(0xFF1B1B1B), modifier = Modifier.fillMaxWidth().testTag("preorder_offer")) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(o.name, fontWeight = FontWeight.Bold)
                Text(listOf(o.car, o.plate).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
                Text(
                    listOfNotNull(if (o.ratingAvg > 0) "★ ${"%.1f".format(o.ratingAvg)}" else null, if (o.trips > 0) t("${o.trips} поездок", "${o.trips} сапар") else null).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(t("${o.priceSom} сом за весь заказ", "${o.priceSom} сом бүт буйрутма үчүн"), color = Color(0xFF00838F), fontWeight = FontWeight.Bold)
                if (o.askDiscount) Text(t("Скидка запрошена, ждём водителя", "Арзандатуу суралды, айдоочуну күтөбүз"), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = { scope.launch { repo.acceptOffer(ride.id, o).onFailure { onMessage(it.message.orEmpty()) } } }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text(t("Беру", "Алам")) }
                    OutlinedButton(enabled = !o.askDiscount, onClick = { scope.launch { repo.askOfferDiscount(ride.id, o.driverId).onFailure { onMessage(it.message.orEmpty()) } } }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text(t("Скидка", "Арзандатуу")) }
                    OutlinedButton(onClick = { scope.launch { repo.declineOffer(ride.id, o.driverId) } }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text(t("Нет", "Жок")) }
                }
            }
        }
    }
}
