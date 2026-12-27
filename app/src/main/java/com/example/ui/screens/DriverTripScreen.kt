package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.firebase.IntercityRepository
import com.example.data.firebase.IntercityTrip
import com.example.data.firebase.RideStatus
import com.example.data.firebase.SharedRide
import com.example.data.model.KgGeoCatalog
import com.example.data.model.SharedTrip
import com.example.i18n.t
import com.example.ui.components.swipeSideways
import com.example.ui.KgTaxiUiState
import kotlinx.coroutines.launch
import kotlin.math.abs

/** «Мой рейс»: all passengers of one intercity run, free seats and the orders that fit. */
@Composable
fun DriverTripScreen(
    state: KgTaxiUiState,
    anchor: SharedRide,
    onBook: (String) -> Unit,
    onRelease: (String) -> Unit,
    onStartSingle: (SharedRide) -> Unit,
    onStartTrip: (List<SharedRide>) -> Unit,
    onStep: (SharedRide) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val repo = remember { IntercityRepository(context) }
    val myTrips by remember { repo.uid?.let { repo.observeMyDriverTrips(it) } ?: kotlinx.coroutines.flow.flowOf(emptyList<IntercityTrip>()) }
        .collectAsState(initial = emptyList<IntercityTrip>())
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.swipeSideways(onRight = onDismiss), propagateMinConstraints = true) {
        DriverTripPage(
            state = state, anchor = anchor, myTrips = myTrips,
            onPublish = { toCity, seats, price ->
                repo.createTrip(
                    driverName = state.profile.displayName,
                    driverCar = state.driverCar,
                    driverPlate = state.driverPlate,
                    driverPhone = anchor.driverPayPhone.orEmpty().ifBlank { state.profile.phone },
                    fromCity = anchor.city,
                    toCity = toCity,
                    departureMillis = anchor.scheduledAtMillis ?: 0L,
                    seats = seats,
                    pricePerSeat = price,
                    comment = ""
                ).isSuccess
            },
            onBook = onBook, onRelease = onRelease, onStartSingle = onStartSingle,
            onStartTrip = onStartTrip, onStep = onStep, onDismiss = onDismiss
        )
        }
    }
}

@Composable
internal fun DriverTripPage(
    state: KgTaxiUiState,
    anchor: SharedRide,
    myTrips: List<IntercityTrip>,
    onPublish: suspend (toCity: String, seats: Int, price: Int) -> Boolean,
    onBook: (String) -> Unit,
    onRelease: (String) -> Unit,
    onStartSingle: (SharedRide) -> Unit,
    onStartTrip: (List<SharedRide>) -> Unit,
    onStep: (SharedRide) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val members = SharedTrip.members(state.driverHistory, anchor)
    val route = KgGeoCatalog.intercityRoutes
        .firstOrNull { it.fromCity == anchor.city && anchor.dropoffAddress.contains(it.toCity) }
        ?.let { state.pricedRoute(it) }
    val toCity = route?.toCity ?: anchor.dropoffAddress.take(50)
    val departure = anchor.scheduledAtMillis ?: 0L
    val published = myTrips.firstOrNull { it.fromCity == anchor.city && it.toCity == toCity && abs(it.departureMillis - departure) <= 60 * 60_000L }
    val inApp = published?.let { it.seatsTotal - it.seatsLeft } ?: 0
    val carSeats = com.example.util.CarSeats.get(androidx.compose.ui.platform.LocalContext.current)
    val free = SharedTrip.freeSeats(members, inApp, carSeats)
    val started = members.any { it.status != RideStatus.BOOKED }
    val fitting = SharedTrip.suggestions(state.driverOpenPreorders, anchor, free)

    var finishing by remember { mutableStateOf<SharedRide?>(null) }
    var priceText by remember { mutableStateOf("") }
    var askPrice by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }

    run {
        Surface(Modifier.fillMaxSize().testTag("driver_trip_screen"), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().padding(bottom = com.example.ui.components.dialogHiddenBottom())) {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.ArrowBack, contentDescription = t("Назад", "Артка")) }
                    Text(t("Мой рейс", "Менин рейсим"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("${anchor.city} → $toCity", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        com.example.util.formatDeparture(departure) + " · " +
                            t("Занято ${carSeats - free} из $carSeats", "$carSeats орундун ${carSeats - free} ээленген"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                        (1..carSeats).forEach { seat ->
                            val taken = seat <= carSeats - free
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (taken) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.weight(1f).height(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("$seat", color = if (taken) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    Text(t("Пассажиры по порядку", "Жүргүнчүлөр кезеги менен"), fontWeight = FontWeight.Bold)
                    members.forEachIndexed { i, r ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${i + 1}. ${r.passengerName} · " + t("${r.seats ?: 1} мест.", "${r.seats ?: 1} орун") + " · " + t("${r.priceSom} сом", "${r.priceSom} сом"), fontWeight = FontWeight.SemiBold)
                                Text(r.pickupAddress, style = MaterialTheme.typography.bodyMedium)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (r.status == RideStatus.COMPLETED) {
                                        Text(t("Довезли", "Жеткирилди"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    } else {
                                        if (started) Button(
                                            onClick = { if (r.status == RideStatus.IN_PROGRESS) finishing = r else onStep(r) },
                                            enabled = "preorder:${r.id}" !in com.example.util.Busy,
                                            modifier = Modifier.weight(1f).testTag("trip_step_${r.id}")
                                        ) {
                                            Text(
                                                when (r.status) {
                                                    RideStatus.ASSIGNED -> t("Я на месте", "Мен келдим")
                                                    RideStatus.ARRIVED -> t("Пассажир сел", "Жүргүнчү отурду")
                                                    RideStatus.IN_PROGRESS -> t("Довёз", "Жеткирдим")
                                                    else -> t("Еду за ним", "Алганы баратам")
                                                }
                                            )
                                        } else Spacer(Modifier.weight(1f))
                                        IconButton(onClick = {
                                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${r.pickupLat},${r.pickupLng}?q=${r.pickupLat},${r.pickupLng}"))) }
                                        }) { Icon(Icons.Default.Navigation, contentDescription = t("Навигатор", "Навигатор")) }
                                        if (r.passengerPhone.isNotBlank()) IconButton(onClick = {
                                            runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${r.passengerPhone}"))) }
                                        }) { Icon(Icons.Default.Call, contentDescription = t("Позвонить пассажиру", "Жүргүнчүгө чалуу")) }
                                        if (r.status == RideStatus.BOOKED && !started) TextButton(onClick = {
                                            onRelease(r.id)
                                            if (r.id == anchor.id) onDismiss()
                                        }) { Text(t("Отказаться", "Баш тартуу"), color = MaterialTheme.colorScheme.error) }
                                    }
                                }
                            }
                        }
                    }
                    if (inApp > 0) Text(t("Забронировали в приложении: $inApp мест. Имена и телефоны — в разделе «Межгород».", "Колдонмодон $inApp орун брондолду. Аты-жөнү жана телефону «Шаар аралык» бөлүмүндө."))

                    Text(t("Подходят к этому рейсу", "Бул рейске туура келгендер"), fontWeight = FontWeight.Bold)
                    if (free == 0) Text(t("Свободных мест нет.", "Бош орун жок."))
                    else if (fitting.isEmpty()) Text(t("Пока нет подходящих заказов.", "Азырынча туура келген буйрутма жок."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    fitting.forEach { r ->
                        Card(Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${r.passengerName} · " + t("${r.seats ?: 1} мест.", "${r.seats ?: 1} орун") + " · " + t("${r.priceSom} сом", "${r.priceSom} сом"), fontWeight = FontWeight.SemiBold)
                                    Text(com.example.util.formatDeparture(r.scheduledAtMillis ?: 0L) + " · " + r.pickupAddress, style = MaterialTheme.typography.bodySmall)
                                }
                                Button(
                                    onClick = { onBook(r.id) },
                                    enabled = "preorder:${r.id}" !in com.example.util.Busy,
                                    modifier = Modifier.testTag("trip_take_${r.id}")
                                ) { Text(t("Взять", "Алуу")) }
                            }
                        }
                    }

                    if (published != null) {
                        Text(t("Свободные места видны пассажирам: ${published.pricePerSeat} сом за место.", "Бош орундар жүргүнчүлөргө көрүнүп турат: орду ${published.pricePerSeat} сом."))
                    } else if (free > 0 && departure > System.currentTimeMillis()) {
                        OutlinedButton(
                            onClick = {
                                priceText = (route?.seatPriceSom ?: (anchor.priceSom / (anchor.seats ?: 1))).toString()
                                askPrice = true
                            },
                            modifier = Modifier.fillMaxWidth().testTag("trip_publish")
                        ) { Text(t("Показать свободные места пассажирам", "Бош орундарды жүргүнчүлөргө көрсөтүү")) }
                    }
                    note?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Spacer(Modifier.height(8.dp))
                }
                if (!started) Button(
                    onClick = {
                        if (members.size == 1) onStartSingle(members.first()) else onStartTrip(members)
                    },
                    enabled = members.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp).testTag("trip_start")
                ) { Text(t("Начать рейс", "Рейсти баштоо"), fontWeight = FontWeight.Bold) }
            }
        }
    }

    finishing?.let { r ->
        AlertDialog(
            onDismissRequest = { finishing = null },
            title = { Text(t("Пассажир доехал?", "Жүргүнчү жеттиби?")) },
            text = { Text("${r.passengerName} · " + t("${r.priceSom} сом", "${r.priceSom} сом")) },
            confirmButton = { TextButton(onClick = { onStep(r); finishing = null }) { Text(t("Да, довёз", "Ооба, жеткирдим")) } },
            dismissButton = { TextButton(onClick = { finishing = null }) { Text(t("Отмена", "Жокко чыгаруу")) } }
        )
    }

    if (askPrice) {
        val price = priceText.toIntOrNull() ?: 0
        AlertDialog(
            onDismissRequest = { askPrice = false },
            title = { Text(t("Цена за место", "Бир орундун баасы")) },
            text = {
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it.filter(Char::isDigit).take(5) },
                    suffix = { Text(t("сом", "сом")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.testTag("trip_price")
                )
            },
            confirmButton = {
                TextButton(
                    enabled = price in 50..20000,
                    onClick = {
                        askPrice = false
                        scope.launch {
                            val ok = onPublish(toCity, free, price)
                            note = if (ok) null else t("Не удалось. Проверьте интернет.", "Ишке ашкан жок. Интернетти текшериңиз.")
                        }
                    }
                ) { Text(t("Показать", "Көрсөтүү")) }
            },
            dismissButton = { TextButton(onClick = { askPrice = false }) { Text(t("Отмена", "Жокко чыгаруу")) } }
        )
    }
}
