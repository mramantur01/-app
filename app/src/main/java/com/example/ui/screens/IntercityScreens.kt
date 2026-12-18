package com.example.ui.screens

import com.example.i18n.t
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.firebase.IntercityRepository
import com.example.data.firebase.IntercityTrip
import com.example.data.firebase.SeatBooking
import com.example.data.firebase.TripRequest
import com.example.data.model.KgSettlements
import com.example.ui.KgTaxiUiState
import com.example.ui.KgTaxiViewModel
import com.example.ui.theme.KgTurquoise
import com.example.ui.theme.KgTurquoiseDark
import com.example.ui.components.DriverGreen
import com.example.ui.components.DriverGreenDark
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private fun tripTime(millis: Long): String {
    val now = Calendar.getInstance()
    val t = Calendar.getInstance().apply { timeInMillis = millis }
    val time = SimpleDateFormat("HH:mm", Locale.US).format(millis)
    val days = t.get(Calendar.DAY_OF_YEAR) - now.get(Calendar.DAY_OF_YEAR)
    return when {
        t.get(Calendar.YEAR) == now.get(Calendar.YEAR) && days == 0 -> t("сегодня $time", "бүгүн $time")
        t.get(Calendar.YEAR) == now.get(Calendar.YEAR) && days == 1 -> t("завтра $time", "эртең $time")
        else -> SimpleDateFormat("EE, d MMMM", com.example.i18n.dateLocale).format(millis) + " $time"
    }
}

/** True when the trip leaves at another time than the passenger first saw on this phone. */
private fun departureChanged(context: Context, trip: IntercityTrip): Boolean {
    val prefs = context.getSharedPreferences("intercity_seen", Context.MODE_PRIVATE)
    val seen = prefs.getLong(trip.id, 0L)
    if (seen == 0L) prefs.edit().putLong(trip.id, trip.departureMillis).apply()
    return seen != 0L && seen != trip.departureMillis
}

private fun shareTrip(context: Context, trip: IntercityTrip) {
    val text = listOf(
        "KG Taxi: ${trip.fromCity} → ${trip.toCity}",
        SimpleDateFormat("d MMMM HH:mm", com.example.i18n.dateLocale).format(trip.departureMillis),
        t("Свободных мест: ${trip.seatsLeft}, ${trip.pricePerSeat} сом за место", "Бош орун: ${trip.seatsLeft}, бир орун ${trip.pricePerSeat} сом"),
        trip.comment,
        "https://mramantur-site.vercel.app/"
    ).filter { it.isNotBlank() }.joinToString("\n")
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun dial(context: Context, phone: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** True when the page is a bottom tab: no own window and no back arrow. */
private val LocalAsTab = staticCompositionLocalOf { false }

/** Full-screen page with a title and a back arrow. */
@Composable
private fun FullPage(title: String, tag: String, onDismiss: () -> Unit, backArrow: Boolean = false, bottom: @Composable (ColumnScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val asTab = LocalAsTab.current
    val page: @Composable () -> Unit = {
        Surface(modifier = Modifier.fillMaxSize().testTag(tag), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().then(if (asTab) Modifier else Modifier.statusBarsPadding()).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (asTab && !backArrow) Spacer(Modifier.width(8.dp))
                    else IconButton(onClick = onDismiss) { Icon(Icons.Default.ArrowBack, contentDescription = t("Назад", "Артка")) }
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f).fillMaxWidth(), content = content)
                if (bottom != null) Surface(shadowElevation = 8.dp) {
                    Column(Modifier.fillMaxWidth().then(if (asTab) Modifier else Modifier.navigationBarsPadding()).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = if (asTab) 12.dp else 80.dp), content = bottom)
                }
            }
        }
    }
    if (asTab) page()
    else Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) { page() }
}

/** Button-like field that opens a searchable list of every city and settlement of Kyrgyzstan. */
@Composable
internal fun CityField(label: String, value: String, emptyText: String, tag: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().height(50.dp).testTag(tag)) {
        Text("$label: ${value.ifBlank { emptyText }}", modifier = Modifier.weight(1f), maxLines = 1)
        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
    }
    if (open) {
        var query by remember { mutableStateOf("") }
        val names = remember { KgSettlements.all.map { it.name }.distinct() }
        val shown = remember(query) { names.filter { it.contains(query.trim(), ignoreCase = true) } }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(label) },
            text = {
                Column {
                    OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true, placeholder = { Text(t("Поиск", "Издөө")) }, modifier = Modifier.fillMaxWidth().testTag("city_search"))
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        if (query.isBlank()) item {
                            Text(emptyText, modifier = Modifier.fillMaxWidth().clickable { onPick(""); open = false }.padding(vertical = 12.dp), color = KgTurquoiseDark)
                        }
                        items(shown) { name ->
                            Text(name, modifier = Modifier.fillMaxWidth().clickable { onPick(name); open = false }.padding(vertical = 12.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text(t("Закрыть", "Жабуу")) } }
        )
    }
}

@Composable
internal fun TripCard(trip: IntercityTrip, top: (@Composable ColumnScope.() -> Unit)? = null, extra: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().testTag("trip_card")) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            top?.invoke(this)
            Text("${trip.fromCity} → ${trip.toCity}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(t("${tripTime(trip.departureMillis)} • свободно ${trip.seatsLeft} из ${trip.seatsTotal}", "${tripTime(trip.departureMillis)} • бош орун ${trip.seatsLeft}/${trip.seatsTotal}"))
            Text(t("${trip.pricePerSeat} сом за место", "бир орун ${trip.pricePerSeat} сом"), fontWeight = FontWeight.Bold, color = KgTurquoiseDark)
            if (trip.comment.isNotBlank()) Text(trip.comment, style = MaterialTheme.typography.bodySmall)
            extra()
        }
    }
}

/** Passenger: trips published by drivers; book seats, call the driver, cancel. */
@Composable
fun IntercityTripsScreen(state: KgTaxiUiState, onDismiss: () -> Unit, onOrderCar: (com.example.data.model.IntercityRoute?) -> Unit) {
    val context = LocalContext.current
    val repo = remember { IntercityRepository(context) }
    val scope = rememberCoroutineScope()
    val me = state.signedInUid
    val open by remember { repo.observeOpenTrips() }.collectAsState(initial = null)
    val booked by remember(me) { me?.let { repo.observeMyBookedTrips(it) } ?: kotlinx.coroutines.flow.flowOf(emptyList()) }.collectAsState(initial = emptyList())
    var from by remember { mutableStateOf(state.selectedCity.name) }
    var to by remember { mutableStateOf("") }
    var booking by remember { mutableStateOf<IntercityTrip?>(null) }
    var chatTrip by remember { mutableStateOf<IntercityTrip?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    val list = open.orEmpty().filter {
        (from.isBlank() || it.fromCity == from) && (to.isBlank() || it.toCity == to) && it.seatsLeft > 0 && me !in it.bookedIds
    }

    FullPage(
        title = t("Межгород", "Шаар аралык"),
        tag = "intercity_screen",
        onDismiss = onDismiss,
        bottom = {
            // The order opens on the direction chosen here, not on the last one used.
            val chosen = com.example.data.model.KgGeoCatalog.intercityRoutes.firstOrNull { r ->
                from.isNotBlank() && to.isNotBlank() && ((r.fromCity == from && r.toCity == to) || (r.fromCity == to && r.toCity == from))
            }
            Button(onClick = { onOrderCar(chosen) }, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("intercity_order_car")) {
                Text(t("Заказать машину", "Унаа буйрутма кылуу"), fontWeight = FontWeight.Bold)
            }
        }
    ) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { CityField(t("Откуда", "Кайдан"), from, t("любой город", "каалаган шаар"), "trips_from") { from = it } }
            item { CityField(t("Куда", "Кайда"), to, t("все направления", "бардык багыттар"), "trips_to") { to = it } }
            message?.let { m -> item { Text(m, color = KgTurquoiseDark) } }
            // Seat prices by direction (the owner's prices), routes from the chosen city first.
            item {
                val here = state.selectedCity.name
                val all = com.example.data.model.KgGeoCatalog.intercityRoutes.map { state.pricedRoute(it) }
                val matched = all.filter { r ->
                    (from.isBlank() || r.fromCity == from || r.toCity == from) &&
                        (to.isBlank() || r.fromCity == to || r.toCity == to)
                }
                // No prices for this city (for example Кант): show the main directions instead of an empty card.
                val fallback = matched.isEmpty()
                val routes = (if (fallback) all else matched)
                    .sortedWith(compareByDescending<com.example.data.model.IntercityRoute> { it.fromCity == here || it.toCity == here }.thenBy { it.seatPriceSom })
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().testTag("intercity_price_list")
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(t("Цены за место", "Бир орундун баасы"), fontWeight = FontWeight.Bold)
                        if (fallback) {
                            Text(
                                t("Отдельных цен для этого направления нет. Цены по основным направлениям:", "Бул багытка өзүнчө баа жок. Негизги багыттардын баасы:"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        routes.forEach { r ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        // Tap: show drivers' trips for this direction.
                                        if (from == r.toCity) { to = r.fromCity } else { from = r.fromCity; to = r.toCity }
                                    }
                                    .padding(vertical = 8.dp)
                                    .testTag("intercity_price_${r.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("${r.fromCity} ↔ ${r.toCity}", fontWeight = FontWeight.SemiBold)
                                    val h = r.durationMin / 60
                                    val m = r.durationMin % 60
                                    Text(
                                        t("${r.distanceKm.toInt()} км • ~${h} ч${if (m > 0) t(" $m мин", " $m мүн") else ""} • впереди +${r.frontSeatExtraSom} сом",
                                            "${r.distanceKm.toInt()} км • ~${h} с${if (m > 0) " $m мүн" else ""} • алдыңкы орун +${r.frontSeatExtraSom} сом"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(t("${r.seatPriceSom} сом за место", "бир орун ${r.seatPriceSom} сом"), fontWeight = FontWeight.Bold, color = KgTurquoiseDark)
                            }
                        }
                    }
                }
            }
            if (booked.isNotEmpty()) {
                item { Text(t("Ваши брони", "Сиздин брондор"), fontWeight = FontWeight.Bold) }
                items(booked, key = { "b" + it.id }) { trip ->
                    var phone by remember(trip.id) { mutableStateOf<String?>(null) }
                    LaunchedEffect(trip.id) { phone = repo.driverPhone(trip.id) }
                    TripCard(trip) {
                        if (trip.status == IntercityTrip.CANCELLED) Text(t("Водитель отменил поездку", "Айдоочу сапарды жокко чыгарды"), color = Color(0xFFC62828), fontWeight = FontWeight.Bold)
                        if (departureChanged(context, trip)) Text(t("Водитель изменил время выезда", "Айдоочу жолго чыгуу убактысын өзгөрттү"), color = Color(0xFFC62828), fontWeight = FontWeight.Bold)
                        Text("${trip.driverName} • ${trip.driverCar} ${trip.driverPlate}".trim(), style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val p = phone
                            if (!p.isNullOrBlank()) Button(onClick = { dial(context, p) }, modifier = Modifier.testTag("trip_call_driver")) { Text(t("Позвонить водителю", "Айдоочуга чалуу")) }
                            if (trip.departureMillis > System.currentTimeMillis()) OutlinedButton(
                                onClick = { scope.launch { repo.cancelBooking(trip.id).onFailure { message = t("Не удалось отменить бронь: ${it.message}", "Бронду жокко чыгаруу ишке ашкан жок: ${it.message}") }.onSuccess { message = t("Бронь отменена", "Брон жокко чыгарылды") } } },
                                modifier = Modifier.testTag("trip_cancel_booking")
                            ) { Text(t("Отменить бронь", "Бронду жокко чыгаруу")) }
                        }
                    }
                }
            }
            item { Text(t("Поездки водителей", "Айдоочулардын сапарлары"), fontWeight = FontWeight.Bold) }
            when {
                open == null -> item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                list.isEmpty() && com.example.data.model.DemoExamples.ON -> items(com.example.data.model.DemoExamples.intercityTrips(from = from, to = to), key = { it.id }) { trip ->
                    TripCard(trip) {
                        Text("${trip.driverName} • ${trip.driverCar}", style = MaterialTheme.typography.bodySmall)
                        Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) { Text(t("Это пример", "Бул мисал")) }
                    }
                }
                list.isEmpty() -> item {
                    Text(t("По этому направлению поездок пока нет. Выберите другой город или закажите машину целиком.", "Бул багытта азырынча сапар жок. Башка шаар тандаңыз же унааны толук буйрутма кылыңыз."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // Two cars in a row, every tile the same size.
                else -> items(list.chunked(2), key = { row -> row.first().id }) { row ->
                    Row(Modifier.fillMaxWidth().height(392.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { trip ->
                            TripListTile(
                                trip, me, repo, state.profile.displayName, state.profile.phone,
                                onMessage = { message = it },
                                onChoose = { if (me == null) message = t("Войдите в аккаунт, чтобы забронировать", "Брондоо үчүн аккаунтка кириңиз") else booking = trip },
                                onChat = { if (me == null) message = t("Войдите в аккаунт, чтобы написать водителю", "Айдоочуга жазуу үчүн аккаунтка кириңиз") else chatTrip = trip },
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }

    chatTrip?.let { trip ->
        if (me != null) TripChatDialog(trip, me, state.profile.displayName, iAmDriver = false, repo = repo, onDismiss = { chatTrip = null })
    }
    booking?.let { trip ->
        var chosen by remember(trip.id) { mutableStateOf(setOf<Int>()) }
        var phone by remember(trip.id) { mutableStateOf(state.profile.phone) }
        var busy by remember(trip.id) { mutableStateOf(false) }
        val total = chosen.size * trip.pricePerSeat
        val phoneOk = phone.count { it.isDigit() } >= 9
        AlertDialog(
            onDismissRequest = { if (!busy) booking = null },
            title = { Text("${trip.fromCity} → ${trip.toCity}") },
            text = {
                TripBookingContent(
                    trip = trip, chosen = chosen, onToggle = { seat -> chosen = if (seat in chosen) chosen - seat else if (chosen.size < trip.seatsLeft) chosen + seat else chosen },
                    phone = phone, onPhone = { v -> phone = v.filter { it.isDigit() || it == '+' }.take(20) },
                    enabled = !busy && chosen.isNotEmpty(),
                    header = if (me == null) null else ({
                        val req by remember(trip.id, me) { repo.observeMyRequest(trip.id, me) }.collectAsState(initial = null)
                        req?.let { r -> TripRequestView(trip, r, onWithdraw = { scope.launch { repo.withdrawRequest(trip.id) } }, onChoose = { scope.launch { repo.withdrawRequest(trip.id) } }) }
                    }),
                    onAskDiscount = {
                        busy = true
                        scope.launch {
                            repo.requestDiscount(trip.id, chosen.sorted(), state.profile.displayName)
                                .onSuccess { message = t("Запрос скидки отправлен водителю. Ответ появится в этой поездке.", "Арзандатуу суроосу айдоочуга жөнөтүлдү. Жооп ушул сапарда чыгат.") }
                                .onFailure { message = t("Не удалось отправить запрос: ${it.message}", "Сурооо жөнөтүлгөн жок: ${it.message}") }
                            booking = null
                        }
                    }
                )
            },
            confirmButton = {
                Button(
                    enabled = !busy && chosen.isNotEmpty() && phoneOk,
                    onClick = {
                        busy = true
                        scope.launch {
                            repo.book(trip.id, chosen.sorted(), state.profile.displayName, phone)
                                .onSuccess { message = t("Места забронированы: ${tripSeatNames(chosen, trip.seatsTotal)}", "Орундар брондолду: ${tripSeatNames(chosen, trip.seatsTotal)}") }
                                .onFailure { message = t("Не удалось забронировать: ${it.message}", "Брондоо ишке ашкан жок: ${it.message}") }
                            booking = null
                        }
                    },
                    modifier = Modifier.testTag("trip_confirm")
                ) { Text(if (chosen.isEmpty()) t("Забронировать", "Брондоо") else t("Забронировать • $total сом", "Брондоо • $total сом")) }
            },
            dismissButton = { TextButton(onClick = { booking = null }, enabled = !busy) { Text(t("Отмена", "Жокко чыгаруу")) } }
        )
    }
}

/** The driver's car photo on top of a trip tile (a car icon until the driver adds one). */
@Composable
internal fun TripCarPhoto(trip: IntercityTrip, repo: IntercityRepository) {
    val photo by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, trip.driverId) {
        val data = repo.fetchCarPhoto(trip.driverId) ?: return@produceState
        value = runCatching {
            val bytes = android.util.Base64.decode(data, android.util.Base64.DEFAULT)
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
    TripCarPhotoView(photo)
}

@Composable
internal fun TripCarPhotoView(photo: androidx.compose.ui.graphics.ImageBitmap?, height: androidx.compose.ui.unit.Dp = 105.dp) {
    Box(
        Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)).testTag("trip_car_photo"),
        contentAlignment = Alignment.Center
    ) {
        if (photo != null) androidx.compose.foundation.Image(photo, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else Icon(Icons.Default.DirectionsCar, contentDescription = null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The booking window: the cabin map, the phone, the total and the discount request. */
@Composable
internal fun TripBookingContent(
    trip: IntercityTrip, chosen: Set<Int>, onToggle: (Int) -> Unit, phone: String, onPhone: (String) -> Unit,
    enabled: Boolean, onAskDiscount: () -> Unit, header: (@Composable () -> Unit)? = null
) {
    val total = chosen.size * trip.pricePerSeat
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        header?.invoke()
        Text("${tripTime(trip.departureMillis)} • ${trip.driverName} • ${trip.driverCar}".trim())
        Text(t("Выберите место. Серые заняты, свободно ${trip.seatsLeft} из ${trip.seatsTotal}.", "Орун тандаңыз. Боз түстөгүлөр ээленген, бош ${trip.seatsLeft}/${trip.seatsTotal}."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TripSeatMap(total = trip.seatsTotal, taken = trip.takenSeats.toSet(), selected = chosen, onToggle = onToggle)
        if (chosen.isNotEmpty()) Text(tripSeatNames(chosen, trip.seatsTotal), fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = phone, onValueChange = onPhone,
            label = { Text(t("Ваш телефон (водитель увидит после брони)", "Телефонуңуз (айдоочу брондогондон кийин көрөт)")) },
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.testTag("trip_phone")
        )
        Text(
            if (chosen.isEmpty()) t("Выберите хотя бы одно место", "Жок дегенде бир орун тандаңыз")
            else t("Итого: $total сом — водителю при посадке", "Жалпы: $total сом — отурганда айдоочуга"),
            fontWeight = FontWeight.Bold
        )
        OutlinedButton(enabled = enabled, onClick = onAskDiscount, modifier = Modifier.fillMaxWidth().testTag("trip_ask_discount")) {
            Text(t("Запросить скидку", "Арзандатууну суроо"))
        }
    }
}

/** One car in the list: photo, route, price and one button. A small chip tells what happened to a discount request. */
@Composable
private fun TripListTile(
    trip: IntercityTrip, me: String?, repo: IntercityRepository, name: String, phone: String,
    onMessage: (String) -> Unit, onChoose: () -> Unit, onChat: () -> Unit, modifier: Modifier = Modifier
) {
    val req by remember(trip.id, me) { if (me == null) kotlinx.coroutines.flow.flowOf(null) else repo.observeMyRequest(trip.id, me) }.collectAsState(initial = null)
    val r = req
    // The driver agreed: the seats are booked at once at the agreed price.
    LaunchedEffect(r?.status, r?.agreedSom) {
        if (me != null && r != null && r.status == TripRequest.ACCEPTED && r.agreedSom in 1..(r.seatIds.size * trip.pricePerSeat) && me !in trip.bookedIds) {
            repo.book(trip.id, r.seatIds, name, phone, r.agreedSom)
                .onSuccess { onMessage(t("Водитель дал цену ${r.agreedSom} сом. Места забронированы: ${tripSeatNames(r.seatIds, trip.seatsTotal)}", "Айдоочу ${r.agreedSom} сом баа берди. Орундар брондолду: ${tripSeatNames(r.seatIds, trip.seatsTotal)}")) }
                .onFailure { onMessage(t("Не удалось забронировать: ${it.message}", "Брондоо ишке ашкан жок: ${it.message}")) }
        }
    }
    val chip = when (r?.status) {
        TripRequest.PENDING -> t("Ждём ответа водителя", "Айдоочунун жообун күтөбүз")
        TripRequest.ACCEPTED -> t("Бронируем…", "Брондоп жатабыз…")
        TripRequest.DECLINED -> t("Скидки нет", "Арзандатуу жок")
        else -> null
    }
    TripTile(trip, photo = { TripCarPhoto(trip, repo) }, chip = chip, onChoose = onChoose, modifier = modifier, onChat = onChat)
}

/** The tile itself (no database): all tiles have the same parts, so the grid stays even. */
@Composable
internal fun TripTile(trip: IntercityTrip, photo: @Composable () -> Unit, chip: String?, onChoose: () -> Unit, modifier: Modifier = Modifier, onChat: (() -> Unit)? = null) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = modifier.testTag("trip_card")) {
        Column(Modifier.padding(10.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box {
                photo()
                // Write to the driver: texts only, phones stay hidden until the booking.
                if (onChat != null) FilledIconButton(
                    onClick = onChat, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(38.dp).testTag("trip_chat_open"),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White.copy(alpha = 0.92f), contentColor = KgTurquoiseDark)
                ) { Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = t("Написать водителю", "Айдоочуга жазуу"), modifier = Modifier.size(20.dp)) }
            }
            Text("${trip.fromCity} → ${trip.toCity}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, maxLines = 2, minLines = 2)
            Text(tripTime(trip.departureMillis), style = MaterialTheme.typography.bodySmall, maxLines = 2, minLines = 2)
            Text(t("${trip.pricePerSeat} сом за место", "бир орун ${trip.pricePerSeat} сом"), fontWeight = FontWeight.Bold, color = KgTurquoiseDark, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            Text(t("свободно ${trip.seatsLeft} из ${trip.seatsTotal}", "бош ${trip.seatsLeft}/${trip.seatsTotal}"), style = MaterialTheme.typography.bodySmall)
            Text("${trip.driverName} • ${trip.driverCar}".trim(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, minLines = 2)
            // The chip place is always there, so tiles with and without a request are equal.
            Box(Modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.Center) {
                if (chip != null) Surface(shape = RoundedCornerShape(8.dp), color = KgTurquoise.copy(alpha = 0.18f), modifier = Modifier.fillMaxSize()) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(chip, style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.padding(horizontal = 4.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = onChoose, shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 4.dp),
                colors = ButtonDefaults.buttonColors(containerColor = KgTurquoise, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().height(44.dp).testTag("trip_book")
            ) { Text(t("Выбрать машину", "Унаа тандоо"), maxLines = 1) }
        }
    }
}

/** The request state as the passenger sees it (no database here). */
@Composable
internal fun TripRequestView(trip: IntercityTrip, r: TripRequest, onWithdraw: () -> Unit, onChoose: () -> Unit) {
    val full = r.seatIds.size * trip.pricePerSeat
    Surface(shape = RoundedCornerShape(12.dp), color = KgTurquoise.copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth().testTag("trip_request_status")) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when (r.status) {
                TripRequest.PENDING -> {
                    Text(t("Вы просите скидку: ${tripSeatNames(r.seatIds, trip.seatsTotal)}. Ждём ответа водителя.", "Арзандатуу сурадыңыз: ${tripSeatNames(r.seatIds, trip.seatsTotal)}. Айдоочунун жообун күтөбүз."), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = onWithdraw) { Text(t("Отозвать запрос", "Сурооду кайтаруу")) }
                }
                TripRequest.ACCEPTED -> Text(t("Водитель дал цену ${r.agreedSom} сом. Бронируем…", "Айдоочу ${r.agreedSom} сом баа берди. Брондоп жатабыз…"), fontWeight = FontWeight.SemiBold)
                TripRequest.DECLINED -> {
                    Text(t("Водитель не дал скидку. Можно забронировать за ${full} сом.", "Айдоочу арзандатпады. $full сомго брондосоңуз болот."), style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onChoose, colors = ButtonDefaults.buttonColors(containerColor = KgTurquoise, contentColor = Color.White)) { Text(t("Забронировать", "Брондоо")) }
                        TextButton(onClick = onWithdraw) { Text(t("Закрыть", "Жабуу")) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Stepper(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, modifier = Modifier.weight(1f))
        OutlinedButton(onClick = { onChange((value - 1).coerceAtLeast(min)) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(44.dp)) { Text("−") }
        Text("$value", fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp))
        OutlinedButton(onClick = { onChange((value + 1).coerceAtMost(max)) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(44.dp).testTag("stepper_plus")) { Text("+") }
    }
}

/** Driver: a passenger asks for a discount; one tap gives −100 / −200 / −300, another price, or refuses. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DiscountRequestCard(trip: IntercityTrip, r: TripRequest, onAnswer: (Int?) -> Unit) {
    val full = r.seatIds.size * trip.pricePerSeat
    var own by remember(r.passengerId) { mutableStateOf(false) }
    var text by remember(r.passengerId) { mutableStateOf("") }
    fun answer(price: Int?) = onAnswer(price)
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, DriverGreen), modifier = Modifier.fillMaxWidth().testTag("trip_discount_request")) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("${r.name.ifBlank { "Пассажир" }} просит скидку", "${r.name.ifBlank { "Жүргүнчү" }} арзандатуу сурайт"), fontWeight = FontWeight.Bold)
            Text(t("${tripSeatNames(r.seatIds, trip.seatsTotal)} • цена $full сом", "${tripSeatNames(r.seatIds, trip.seatsTotal)} • баасы $full сом"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(100, 200, 300).forEach { d ->
                    if (full - d * 2 >= full / 2 || full - d >= full / 2) OutlinedButton(onClick = { answer((full - d).coerceAtLeast((full + 1) / 2)) }, shape = RoundedCornerShape(12.dp)) { Text("−$d") }
                }
                OutlinedButton(onClick = { own = !own }, shape = RoundedCornerShape(12.dp)) { Text(t("Другая цена", "Башка баа")) }
            }
            if (own) {
                val v = text.toIntOrNull()
                val ok = v != null && v in ((full + 1) / 2)..full
                OutlinedTextField(
                    value = text, onValueChange = { text = it.filter(Char::isDigit).take(6) }, singleLine = true,
                    label = { Text(t("Цена за все места, сом", "Бардык орундар үчүн баа, сом")) },
                    supportingText = { Text(t("От ${(full + 1) / 2} до $full сом", "${(full + 1) / 2}дөн $full сомго чейин")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth()
                )
                Button(enabled = ok, onClick = { answer(v) }, colors = ButtonDefaults.buttonColors(containerColor = DriverGreen, contentColor = Color.White)) { Text(t("Дать эту цену", "Ушул баа берүү")) }
            }
            TextButton(onClick = { answer(null) }, modifier = Modifier.fillMaxWidth()) { Text(t("Без скидки", "Арзандатуусуз"), color = MaterialTheme.colorScheme.error) }
        }
    }
}

/** Driver: own intercity trips with passengers, publish a new one, cancel. */
@Composable
fun DriverIntercityScreen(state: KgTaxiUiState, viewModel: KgTaxiViewModel, onDismiss: () -> Unit, asTab: Boolean = false) {
    com.example.ui.components.DriverPageTheme {
    CompositionLocalProvider(LocalAsTab provides asTab) {
    val context = LocalContext.current
    val repo = remember { IntercityRepository(context) }
    val scope = rememberCoroutineScope()
    val me = state.signedInUid
    val mine by remember(me) { me?.let { repo.observeMyDriverTrips(it) } ?: kotlinx.coroutines.flow.flowOf(emptyList()) }.collectAsState(initial = emptyList())
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<IntercityTrip?>(null) }
    var template by remember { mutableStateOf<TripDraft?>(null) }
    var cancelling by remember { mutableStateOf<IntercityTrip?>(null) }
    var chat by remember { mutableStateOf<Pair<IntercityTrip, com.example.data.firebase.TripChatThread>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var ordersOpen by remember { mutableStateOf(false) }

    chat?.let { (trip, th) -> TripChatDialog(trip, th.passengerId, th.name, iAmDriver = true, repo = repo, onDismiss = { chat = null }) }
    if (ordersOpen) {
        androidx.activity.compose.BackHandler(onBack = { ordersOpen = false })
        FullPage(title = t("Заказы пассажиров", "Жүргүнчүлөрдүн буйрутмалары"), tag = "driver_passenger_orders_page", onDismiss = { ordersOpen = false }) {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                message?.let { m -> item { Text(m, color = DriverGreenDark) } }
                item {
                    val allOrders by remember { com.example.data.firebase.RideRepository(context).observeOpenIntercityOrders() }.collectAsState(initial = emptyList())
                    DriverPassengerOrders(
                        orders = allOrders, myUid = me, myCar = state.driverCar, myPlate = state.driverPlate,
                        repo = repo, onOffer = { id, p -> viewModel.offerOnPreorder(id, p) }, onMessage = { message = it }
                    )
                }
            }
        }
    } else if (creating || editing != null || template != null) {
        val close = { creating = false; editing = null; template = null }
        // Back closes the form first, not the whole tab.
        androidx.activity.compose.BackHandler(onBack = close)
        NewTripScreen(state, viewModel, repo, editing, template, onDone = { close(); message = it }, onDismiss = close)
    } else {
    FullPage(
        title = t("Мои межгород поездки", "Менин шаар аралык сапарларым"),
        tag = "driver_intercity_screen",
        onDismiss = onDismiss,
        bottom = {
            Button(
                onClick = { creating = true },
                colors = ButtonDefaults.buttonColors(containerColor = DriverGreen, contentColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("driver_new_trip")
            ) { Text(t("Новая поездка", "Жаңы сапар"), fontWeight = FontWeight.Bold) }
        }
    ) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            message?.let { m -> item { Text(m, color = DriverGreenDark) } }
            item {
                val n by remember { com.example.data.firebase.RideRepository(context).observeOpenIntercityOrders() }.collectAsState(initial = emptyList<com.example.data.firebase.SharedRide>()).let { s -> derivedStateOf { s.value.size } }
                Surface(onClick = { ordersOpen = true }, shape = RoundedCornerShape(14.dp), color = DriverGreen, contentColor = Color.White, modifier = Modifier.fillMaxWidth().testTag("driver_open_orders")) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t("Заказы пассажиров", "Жүргүнчүлөрдүн буйрутмалары"), fontWeight = FontWeight.Bold)
                            Text(t("Выберите заказ и предложите свою цену", "Буйрутманы тандап, өз бааңызды сунуштаңыз"), style = MaterialTheme.typography.bodySmall)
                        }
                        Text("$n", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
            if (mine.isEmpty()) {
                item {
                    com.example.ui.components.DriverEmptyState(
                        Icons.Default.Route,
                        t("Опубликуйте поездку", "Сапар жарыялаңыз"),
                        t("Укажите маршрут, время и цену за место. Пассажиры бронируют места, а вы видите их имена и телефоны.", "Маршрутту, убакытты жана орундун баасын жазыңыз. Жүргүнчүлөр орун брондошот, сиз алардын атын жана телефонун көрөсүз.")
                    )
                }
                // Current seat prices, so the driver knows what to ask; routes from the driver's city first.
                item {
                    val here = state.selectedCity.name
                    val routes = com.example.data.model.KgGeoCatalog.intercityRoutes.map { state.pricedRoute(it) }
                        .sortedWith(compareByDescending<com.example.data.model.IntercityRoute> { it.fromCity == here || it.toCity == here }.thenBy { it.fromCity }.thenBy { it.seatPriceSom })
                    com.example.ui.components.DriverCard(
                        title = t("Цены за место сейчас", "Учурдагы орундун баасы"),
                        subtitle = t("Можно поставить свою цену", "Өз бааңызды коюуга болот"),
                        modifier = Modifier.testTag("driver_intercity_prices")
                    ) {
                        routes.forEachIndexed { i, r ->
                            if (i > 0) HorizontalDivider()
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("${r.fromCity} → ${r.toCity}", modifier = Modifier.weight(1f))
                                Text(t("${r.seatPriceSom} сом", "${r.seatPriceSom} сом"), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
            items(mine, key = { it.id }) { trip ->
                val bookings by remember(trip.id) { repo.observeBookings(trip.id) }.collectAsState(initial = emptyList<SeatBooking>())
                val requests by remember(trip.id) { repo.observeRequests(trip.id) }.collectAsState(initial = emptyList<TripRequest>())
                TripCard(trip) {
                    val names = bookings.flatMap { b -> b.seatIds.map { it to b.name.substringBefore(' ').ifBlank { b.name } } }.toMap()
                    TripSeatMap(total = trip.seatsTotal, taken = trip.takenSeats.toSet(), names = names)
                    val unplaced = (trip.seatsTotal - trip.seatsLeft) - trip.takenSeats.size
                    if (unplaced > 0) Text(t("Ещё $unplaced мест забронировано без выбора места", "Дагы $unplaced орун орун тандалбай брондолгон"), style = MaterialTheme.typography.bodySmall)
                    val threads by remember(trip.id) { repo.observeChatThreads(trip.id) }.collectAsState(initial = emptyList())
                    threads.forEach { th ->
                        OutlinedButton(onClick = { chat = trip to th }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().testTag("trip_chat_thread")) {
                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("${th.name.ifBlank { t("Пассажир", "Жүргүнчү") }}: ${th.lastText}", maxLines = 1, modifier = Modifier.weight(1f))
                        }
                    }
                    requests.forEach { r ->
                        DiscountRequestCard(trip, r) { price ->
                            scope.launch {
                                repo.answerRequest(trip.id, r.passengerId, price)
                                    .onSuccess { message = if (price == null) t("Скидка не дана", "Арзандатуу берилген жок") else t("Цена $price сом отправлена пассажиру", "$price сом баа жүргүнчүгө жөнөтүлдү") }
                                    .onFailure { message = t("Не удалось ответить: ${it.message}", "Жооп берилген жок: ${it.message}") }
                            }
                        }
                    }
                    bookings.forEach { b ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                t("${b.name} • ${if (b.seatIds.isEmpty()) "${b.seats} мест." else tripSeatNames(b.seatIds, trip.seatsTotal)}${if (b.priceSom > 0) " • ${b.priceSom} сом" else ""}",
                                    "${b.name} • ${if (b.seatIds.isEmpty()) "${b.seats} орун" else tripSeatNames(b.seatIds, trip.seatsTotal)}${if (b.priceSom > 0) " • ${b.priceSom} сом" else ""}"),
                                modifier = Modifier.weight(1f)
                            )
                            if (b.phone.isNotBlank()) TextButton(onClick = { dial(context, b.phone) }, modifier = Modifier.testTag("trip_call_passenger")) { Text(t("Позвонить", "Чалуу")) }
                        }
                    }
                    DriverTripActions(
                        upcoming = trip.departureMillis > System.currentTimeMillis(),
                        onEdit = { editing = trip },
                        onShare = { shareTrip(context, trip) },
                        onRepeat = { template = TripDraft.again(trip, back = false) },
                        onBack = { template = TripDraft.again(trip, back = true) },
                        onCancel = { cancelling = trip }
                    )
                }
            }
        }
    }
    cancelling?.let { trip ->
        AlertDialog(
            onDismissRequest = { cancelling = null },
            title = { Text(t("Отменить поездку?", "Сапарды жокко чыгарасызбы?")) },
            text = { Text(t("${trip.fromCity} → ${trip.toCity}, ${tripTime(trip.departureMillis)}. Позвоните пассажирам, если места уже забронированы.", "${trip.fromCity} → ${trip.toCity}, ${tripTime(trip.departureMillis)}. Орундар брондолгон болсо, жүргүнчүлөргө чалыңыз.")) },
            confirmButton = {
                TextButton(
                    onClick = {
                        cancelling = null
                        scope.launch { repo.cancelTrip(trip.id).onSuccess { message = t("Поездка отменена", "Сапар жокко чыгарылды") }.onFailure { message = t("Не удалось отменить: ${it.message}", "Жокко чыгаруу ишке ашкан жок: ${it.message}") } }
                    },
                    modifier = Modifier.testTag("driver_cancel_trip_confirm")
                ) { Text(t("Отменить поездку", "Сапарды жокко чыгаруу")) }
            },
            dismissButton = { TextButton(onClick = { cancelling = null }) { Text(t("Назад", "Артка")) } }
        )
    }
    }
    }
    }
}

/** What a repeated or return trip starts from. */
internal data class TripDraft(val from: String, val to: String, val departure: Long, val seats: Int, val price: Int, val comment: String) {
    companion object {
        /** The next day (or later) at the same hour; [back] swaps the two towns. */
        fun again(trip: IntercityTrip, back: Boolean, now: Long = System.currentTimeMillis()): TripDraft {
            var departure = trip.departureMillis
            do departure += 24 * 60 * 60_000L while (departure <= now)
            return TripDraft(
                from = if (back) trip.toCity else trip.fromCity,
                to = if (back) trip.fromCity else trip.toCity,
                departure = departure,
                seats = trip.seatsTotal,
                price = trip.pricePerSeat,
                comment = if (back) "" else trip.comment
            )
        }
    }
}

@Composable
internal fun DriverTripActions(upcoming: Boolean, onEdit: () -> Unit, onShare: () -> Unit, onRepeat: () -> Unit, onBack: () -> Unit, onCancel: () -> Unit) {
    @Composable
    fun RowScope.Action(label: String, tag: String, onClick: () -> Unit) {
        OutlinedButton(onClick = onClick, shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 6.dp), modifier = Modifier.weight(1f).testTag(tag)) {
            Text(label, maxLines = 1)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (upcoming) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Action(t("Изменить", "Өзгөртүү"), "driver_edit_trip", onEdit)
            Action(t("Поделиться", "Бөлүшүү"), "driver_share_trip", onShare)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Action(t("Повторить", "Кайталоо"), "driver_repeat_trip", onRepeat)
            Action(t("Обратный рейс", "Кайтуу рейси"), "driver_return_trip", onBack)
        }
        if (upcoming) TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().testTag("driver_cancel_trip")) {
            Text(t("Отменить поездку", "Сапарды жокко чыгаруу"), color = MaterialTheme.colorScheme.error)
        }
        else Text(t("Выезд прошёл — комиссия с занятых мест добавлена во вкладке «Деньги»", "Жолго чыгуу убактысы өттү — ээленген орундардын комиссиясы «Акча» бөлүмүнө кошулду"), style = MaterialTheme.typography.bodySmall)
    }
}

/** Ready-made conditions the driver can add to the comment with one tap. */
private fun tripConditions() = listOf(
    t("Забираю у автовокзала", "Автобекеттен алам"),
    t("Беру багаж", "Жүк алам"),
    t("Не курить", "Чылым чегүүгө болбойт"),
    t("Можно с животными", "Жаныбар менен болот")
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewTripScreen(
    state: KgTaxiUiState,
    viewModel: KgTaxiViewModel,
    repo: IntercityRepository,
    editing: IntercityTrip?,
    draft: TripDraft?,
    onDone: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val booked = editing?.let { it.seatsTotal - it.seatsLeft } ?: 0
    var from by remember { mutableStateOf(editing?.fromCity ?: draft?.from ?: state.selectedCity.name) }
    var to by remember { mutableStateOf(editing?.toCity ?: draft?.to ?: "") }
    var departure by remember {
        mutableStateOf(editing?.departureMillis ?: draft?.departure ?: Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1); set(Calendar.HOUR_OF_DAY, 8); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0) }.timeInMillis)
    }
    var seats by remember { mutableStateOf(editing?.seatsTotal ?: draft?.seats ?: 4) }
    var price by remember { mutableStateOf((editing?.pricePerSeat ?: draft?.price)?.toString().orEmpty()) }
    var comment by remember { mutableStateOf(editing?.comment ?: draft?.comment ?: "") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val now = System.currentTimeMillis()
    val priceSom = price.toIntOrNull() ?: 0
    val problem = when {
        editing == null && state.appConfig.prepaid && state.driverBalance.accountSom <= 0 -> t("На счету нет денег. Пополните счёт, чтобы опубликовать поездку.", "Эсепте акча жок. Сапар жарыялоо үчүн эсепти толуктаңыз.")
        from.isBlank() || to.isBlank() -> t("Выберите, откуда и куда едете", "Кайдан жана кайда барарыңызды тандаңыз")
        from == to -> t("Города должны быть разными", "Шаарлар ар башка болушу керек")
        departure <= now -> t("Время выезда уже прошло", "Жолго чыгуу убактысы өтүп кеткен")
        departure > now + 30L * 24 * 60 * 60 * 1000 -> t("Можно не дальше чем на 30 дней вперёд", "30 күндөн ары эмес убакытты тандаңыз")
        priceSom !in 50..20000 -> t("Укажите цену за место: от 50 до 20000 сом", "Бир орундун баасын жазыңыз: 50дөн 20000 сомго чейин")
        else -> null
    }

    fun pickDate() {
        val c = Calendar.getInstance().apply { timeInMillis = departure }
        DatePickerDialog(context, { _, y, m, d -> departure = (c.clone() as Calendar).apply { set(y, m, d) }.timeInMillis }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
    }
    fun pickTime() {
        val c = Calendar.getInstance().apply { timeInMillis = departure }
        TimePickerDialog(context, { _, h, min -> departure = (c.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, min) }.timeInMillis }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true).show()
    }

    FullPage(
        title = if (editing != null) t("Изменить поездку", "Сапарды өзгөртүү") else t("Новая поездка", "Жаңы сапар"),
        tag = "new_trip_screen",
        backArrow = true,
        onDismiss = onDismiss,
        bottom = {
            val text = error ?: problem
            if (text != null) Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
            Button(
                enabled = problem == null && !busy,
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        val d = viewModel.driverTripIdentity()
                        val res = if (editing != null) repo.updateTrip(editing.id, departure, seats, priceSom, comment)
                        else repo.createTrip(d.name, d.car, d.plate, d.phone, from, to, departure, seats, priceSom, comment)
                        res.onSuccess { onDone(if (editing != null) t("Изменения сохранены", "Өзгөртүүлөр сакталды") else t("Поездка опубликована", "Сапар жарыяланды")) }
                            .onFailure { error = t("Не удалось сохранить: ${it.message}", "Сактоо ишке ашкан жок: ${it.message}"); busy = false }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = DriverGreen, contentColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("trip_publish")
            ) { Text(if (editing != null) t("Сохранить", "Сактоо") else t("Опубликовать", "Жарыялоо"), fontWeight = FontWeight.Bold) }
        }
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (editing != null) Text("$from → $to", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            else {
                CityField(t("Откуда", "Кайдан"), from, t("не выбрано", "тандала элек"), "new_trip_from") { from = it }
                CityField(t("Куда", "Кайда"), to, t("не выбрано", "тандала элек"), "new_trip_to") { to = it }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = ::pickDate, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).height(50.dp).testTag("trip_date")) {
                    Text(SimpleDateFormat("EE, d MMM", com.example.i18n.dateLocale).format(departure))
                }
                OutlinedButton(onClick = ::pickTime, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).height(50.dp).testTag("trip_time")) {
                    Text(SimpleDateFormat("HH:mm", Locale.US).format(departure))
                }
            }
            Stepper(if (booked > 0) t("Всего мест (занято $booked)", "Бардык орун (ээленгени $booked)") else t("Свободных мест", "Бош орундар"), seats, maxOf(1, booked), 8) { seats = it }
            OutlinedTextField(
                value = price,
                onValueChange = { v -> price = v.filter { it.isDigit() }.take(5) },
                enabled = booked == 0,
                label = { Text(t("Цена за одно место, сом", "Бир орундун баасы, сом")) },
                supportingText = { Text(if (booked > 0) t("Места уже забронированы: цену менять нельзя", "Орундар брондолгон: бааны өзгөртүүгө болбойт") else t("Комиссия сервиса ${state.ownerBankConfig.commissionPercent}% с занятых мест — после выезда", "Кызмат комиссиясы ээленген орундардан ${state.ownerBankConfig.commissionPercent}% — жолго чыккандан кийин")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("trip_price")
            )
            OutlinedTextField(
                value = comment,
                onValueChange = { comment = it.take(120) },
                label = { Text(t("Комментарий (необязательно)", "Комментарий (милдеттүү эмес)")) },
                placeholder = { Text(t("Выезжаю от автовокзала, беру багаж", "Автобекеттен чыгам, жүк алам")) },
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tripConditions().forEach { c ->
                    val on = c in comment
                    FilterChip(
                        selected = on,
                        onClick = {
                            comment = if (on) comment.split(". ").filter { it != c }.joinToString(". ")
                            else listOf(comment, c).filter { it.isNotBlank() }.joinToString(". ").take(120)
                        },
                        label = { Text(c) }
                    )
                }
            }
        }
    }
}
