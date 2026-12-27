package com.example.ui.screens

import com.example.ui.components.inkTurquoise
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import com.example.i18n.t
import com.example.ui.components.swipeSideways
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
import com.example.data.firebase.IntercityRepository
import com.example.data.firebase.IntercityTrip
import com.example.data.firebase.canStart
import com.example.data.firebase.isLate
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
        val tabs = remember { com.example.ui.components.SwipeTabs() }
        Surface(modifier = Modifier.fillMaxSize().testTag(tag).swipeSideways(onRight = if (asTab) null else onDismiss), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().then(if (asTab) Modifier else Modifier.imePadding())) {
                Row(Modifier.fillMaxWidth().then(if (asTab) Modifier else Modifier.statusBarsPadding()).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (asTab && !backArrow) Spacer(Modifier.width(8.dp))
                    else IconButton(onClick = onDismiss) { Icon(Icons.Default.ArrowBack, contentDescription = t("Назад", "Артка")) }
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                CompositionLocalProvider(com.example.ui.components.LocalSwipeTabs provides tabs) {
                    Column(Modifier.weight(1f).fillMaxWidth().swipeSideways(tabs.right, tabs.left), content = content)
                }
                if (bottom != null) Surface(shadowElevation = 8.dp) {
                    Column(Modifier.fillMaxWidth().then(if (asTab) Modifier else Modifier.navigationBarsPadding()).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp), content = bottom)
                }
            }
        }
    }
    if (asTab) page()
    else Dialog(onDismissRequest = onDismiss, properties = com.example.ui.components.wholeScreenDialog()) {
        com.example.ui.components.WholeScreenBars(dark = com.example.ui.theme.isAppDark())
        page()
    }
}

/**
 * Button-like field that opens a searchable list of every city, district centre and settlement of Kyrgyzstan.
 * [regions]: a whole region can be chosen too (for filtering).
 */
@Composable
internal fun CityField(label: String, value: String, emptyText: String, tag: String, regions: Boolean = false, filled: Boolean = false, card: Boolean = false, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    // The same look as the pickup card above it.
    if (card) Surface(onClick = { open = true }, shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().testTag(tag)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.TripOrigin, contentDescription = null, tint = inkTurquoise(), modifier = Modifier.size(16.dp))
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(com.example.i18n.regionShown(value.ifBlank { emptyText }), maxLines = 1)
            }
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
    } else OutlinedButton(onClick = { open = true }, shape = RoundedCornerShape(12.dp), colors = if (filled) filledField() else ButtonDefaults.outlinedButtonColors(), modifier = Modifier.fillMaxWidth().height(50.dp).testTag(tag)) {
        Text("$label: ${value.ifBlank { emptyText }.let { com.example.i18n.regionShown(it) }}", modifier = Modifier.weight(1f), maxLines = 1)
        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
    }
    if (open) {
        var query by remember { mutableStateOf("") }
        // Bishkek and Osh first, then A to Я.
        val places = remember { KgSettlements.all.distinctBy { it.name }.sortedWith(compareBy({ it.name != "Бишкек" }, { it.name != "Ош" }, { it.name })) }
        val areas = remember { if (regions) KgSettlements.regions.map { it.name }.filter { !it.startsWith("город ") } else emptyList() }
        val q = query.trim()
        val shownAreas = areas.filter { it.contains(q, ignoreCase = true) || com.example.i18n.regionShown(it).contains(q, ignoreCase = true) }
        val shown = remember(q) { places.filter { it.name.contains(q, ignoreCase = true) || it.district.contains(q, ignoreCase = true) || it.region.contains(q, ignoreCase = true) } }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(label) },
            text = {
                Column {
                    OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true, placeholder = { Text(t("Поиск", "Издөө")) }, modifier = Modifier.fillMaxWidth().testTag("city_search"))
                    LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        if (q.isEmpty()) item {
                            Text(emptyText, modifier = Modifier.fillMaxWidth().clickable { onPick(""); open = false }.padding(vertical = 12.dp), color = inkTurquoise())
                        }
                        items(shownAreas) { area ->
                            Text(com.example.i18n.regionShown(area), fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().clickable { onPick(area); open = false }.padding(vertical = 12.dp))
                        }
                        items(shown) { place ->
                            Column(Modifier.fillMaxWidth().clickable { onPick(place.name); open = false }.padding(vertical = 8.dp)) {
                                Text(place.name)
                                val type = if (place.districtCenter && place.type != com.example.data.model.SettlementType.DISTRICT_CENTER)
                                    t("${com.example.i18n.settlementTypeShown(place.type.label)}, районный центр", "${com.example.i18n.settlementTypeShown(place.type.label)}, район борбору")
                                else com.example.i18n.settlementTypeShown(place.type.label)
                                Text("$type • ${com.example.i18n.regionShown(place.region)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text(t("Закрыть", "Жабуу")) } }
        )
    }
}

@Composable
internal fun TripCard(
    trip: IntercityTrip, top: (@Composable ColumnScope.() -> Unit)? = null,
    /** Driver's list: null = always open; otherwise the card folds and a tap on the header toggles it. */
    open: Boolean? = null, onToggle: () -> Unit = {}, badge: String? = null,
    /** Marks of new events, seen even while the card is folded. */
    news: List<String> = emptyList(),
    extra: @Composable ColumnScope.() -> Unit
) {
    // Something new that was not looked at yet: the whole card changes colour until it is opened.
    val fresh = news.isNotEmpty()
    Surface(
        shape = RoundedCornerShape(16.dp), color = if (fresh) NewsCardColor else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (fresh) NewsTextColor else MaterialTheme.colorScheme.onSurfaceVariant,
        border = if (fresh) androidx.compose.foundation.BorderStroke(2.dp, NewsBorderColor) else null,
        modifier = Modifier.fillMaxWidth().testTag("trip_card")
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            top?.invoke(this)
            Column(if (open == null) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().clickable(onClick = onToggle).testTag("trip_fold_header"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${trip.fromCity} → ${trip.toCity}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (badge != null) Text(badge, color = inkTurquoise(), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                    if (open != null) Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
                }
                Text(t("${tripTime(trip.departureMillis)} • свободно ${trip.seatsLeft} из ${trip.seatsTotal}", "${tripTime(trip.departureMillis)} • бош орун ${trip.seatsLeft}/${trip.seatsTotal}"))
                NewsChips(news)
            }
            if (open != false) {
                Text(t("${trip.pricePerSeat} сом за место", "бир орун ${trip.pricePerSeat} сом"), fontWeight = FontWeight.Bold, color = inkTurquoise())
                if (trip.comment.isNotBlank()) Text(trip.comment, style = MaterialTheme.typography.bodySmall)
                extra()
            }
        }
    }
}

/** Passenger: trips published by drivers; book seats, call the driver, cancel. */
@Composable
fun IntercityTripsScreen(
    state: KgTaxiUiState, onDismiss: () -> Unit, onOrderCar: (com.example.data.model.IntercityRoute?) -> Unit,
    onCancelOrder: (String) -> Unit = {},
    onEditOrder: (com.example.data.firebase.SharedRide, PreorderChange) -> Unit = { _, _ -> },
    /** 0 = drivers' trips, 1 = my orders. */
    startTab: Int = 0
) {
    val context = LocalContext.current
    val repo = remember { IntercityRepository(context) }
    val scope = rememberCoroutineScope()
    val me = state.signedInUid
    val open by remember { repo.observeOpenTrips() }.collectAsState(initial = null)
    val booked by remember(me) { me?.let { repo.observeMyBookedTrips(it) } ?: kotlinx.coroutines.flow.flowOf(emptyList()) }.collectAsState(initial = emptyList())
    // Every trip the drivers published is listed; the passenger narrows it by city if needed.
    var to by remember { mutableStateOf("") }
    var booking by remember { mutableStateOf<IntercityTrip?>(null) }
    var chatTrip by remember { mutableStateOf<IntercityTrip?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    val list = open.orEmpty().filter {
        com.example.data.model.KgGeoCatalog.placeMatches(to, it.toCity) && it.seatsLeft > 0 && me !in it.bookedIds
    }

    FullPage(
        title = t("Межгород", "Шаар аралык"),
        tag = "intercity_screen",
        onDismiss = onDismiss,
        bottom = {
            // The order opens on the direction chosen here, not on the last one used.
            // A whole region is only a filter: the order needs a place.
            val places = com.example.data.model.KgSettlements
            val start = state.selectedCity.name
            val end = to.takeIf { places.byName(it) != null && it != start } ?: if (start == "Бишкек") "Чолпон-Ата" else "Бишкек"
            val chosen = com.example.data.model.KgGeoCatalog.routeFor(start, end)
            Button(onClick = { onOrderCar(chosen) }, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("intercity_order_car")) {
                Text(t("Заказать машину", "Унаа буйрутма кылуу"), fontWeight = FontWeight.Bold)
            }
        }
    ) {
        var tab by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(startTab) }
        // My orders of a whole car (with the drivers' offers) and the seats I booked.
        val myCarOrders = state.passengerPreorders.filter { it.serviceType == "INTERCITY" }
        Column(Modifier.fillMaxSize()) {
        TwoTabs(
            t("Поездки водителей", "Айдоочулардын сапарлары"),
            t("Мои заказы", "Менин буйрутмаларым") + " · ${booked.size + myCarOrders.size}",
            tab, KgTurquoiseDark
        ) { tab = it }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (tab == 0) {
            // One field, as for the driver: where to.
            item { CityField(t("Направление", "Багыт"), to, t("любое", "каалаган"), "trips_to", regions = true) { to = it } }
            }
            message?.let { m -> item { Text(m, color = inkTurquoise()) } }
            if (tab == 1) {
                if (myCarOrders.isNotEmpty()) item { PassengerPreordersCard(myCarOrders, onCancel = onCancelOrder, onEdit = onEditOrder) }
                if (booked.isEmpty() && myCarOrders.isEmpty()) item { Text(t("У вас пока нет заказов на межгород.", "Азырынча шаар аралык буйрутмаңыз жок."), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (tab == 1 && booked.isNotEmpty()) {
                item { Text(t("Ваши брони", "Сиздин брондор"), fontWeight = FontWeight.Bold) }
                items(booked, key = { "b" + it.id }) { trip ->
                    var phone by remember(trip.id) { mutableStateOf<String?>(null) }
                    LaunchedEffect(trip.id) { phone = repo.driverPhone(trip.id) }
                    TripCard(trip) {
                        if (trip.status == IntercityTrip.CANCELLED) Text(t("Водитель отменил поездку", "Айдоочу сапарды жокко чыгарды"), color = Color(0xFFC62828), fontWeight = FontWeight.Bold)
                        if (departureChanged(context, trip)) Text(t("Водитель изменил время выезда", "Айдоочу жолго чыгуу убактысын өзгөрттү"), color = Color(0xFFC62828), fontWeight = FontWeight.Bold)
                        Text("${trip.driverName} • ${trip.driverCar} ${trip.driverPlate}".trim(), style = MaterialTheme.typography.bodySmall)
                        if (trip.status == IntercityTrip.COMPLETED && me != null) {
                            val mine by remember(trip.id, me) { repo.observeMyRating(trip.id, me) }.collectAsState(initial = null)
                            if (mine != null) Text(t("Ваша оценка водителю: ${"★".repeat(mine!!)}", "Айдоочуга берген баа: ${"★".repeat(mine!!)}"), fontWeight = FontWeight.SemiBold)
                            else Column {
                                Text(t("Рейс завершён. Оцените водителя:", "Рейс аяктады. Айдоочуга баа бериңиз:"), fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    (1..5).forEach { n ->
                                        TextButton(onClick = { scope.launch { repo.rateTrip(trip.id, n).onSuccess { message = t("Спасибо за оценку!", "Баа бергениңизге рахмат!") }.onFailure { message = t("Не удалось отправить оценку: ${it.message}", "Баа жөнөтүлгөн жок: ${it.message}") } } }, contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.testTag("trip_rate_$n")) { Text("★$n") }
                                    }
                                }
                            }
                        } else if (trip.status == IntercityTrip.STARTED) Text(
                            t("Водитель выехал. Хорошей дороги! Спасибо, что ездите с KG Taxi.", "Айдоочу жолго чыкты. Жолуңуз шыдыр болсун! KG Taxi менен жүргөнүңүзгө рахмат."),
                            color = inkTurquoise(), fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("trip_started_note")
                        ) else if (trip.status == IntercityTrip.OPEN && trip.departureMillis < System.currentTimeMillis()) Text(
                            t("Время выезда прошло. Если машины ещё нет, позвоните водителю.", "Жолго чыгуу убактысы өттү. Унаа жок болсо, айдоочуга чалыңыз."),
                            color = inkTurquoise(), fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("trip_left_note")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val p = phone
                            if (!p.isNullOrBlank()) Button(onClick = { dial(context, p) }, modifier = Modifier.testTag("trip_call_driver")) { Text(t("Позвонить водителю", "Айдоочуга чалуу")) }
                            if (trip.status == IntercityTrip.OPEN && trip.departureMillis > System.currentTimeMillis()) OutlinedButton(
                                onClick = { scope.launch { repo.cancelBooking(trip.id).onFailure { message = t("Не удалось отменить бронь: ${it.message}", "Бронду жокко чыгаруу ишке ашкан жок: ${it.message}") }.onSuccess { message = t("Бронь отменена", "Брон жокко чыгарылды") } } },
                                modifier = Modifier.testTag("trip_cancel_booking")
                            ) { Text(t("Отменить бронь", "Бронду жокко чыгаруу")) }
                        }
                    }
                }
            }
            if (tab == 0) when {
                open == null -> item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                list.isEmpty() && com.example.data.model.DemoExamples.ON -> items(com.example.data.model.DemoExamples.intercityTrips(from = state.selectedCity.name, to = to), key = { it.id }) { trip ->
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
                        req?.let { r -> TripRequestView(trip, r, onWithdraw = { scope.launch { repo.withdrawRequest(trip.id) } }, onChoose = { scope.launch { repo.withdrawRequest(trip.id) } }, onBook = {
                            busy = true
                            scope.launch {
                                repo.book(trip.id, r.seatIds, state.profile.displayName, phone, r.agreedSom)
                                    .onSuccess { message = t("Места забронированы: ${tripSeatNames(r.seatIds, trip.seatsTotal)}", "Орундар брондолду: ${tripSeatNames(r.seatIds, trip.seatsTotal)}") }
                                    .onFailure { message = bookingError(it) }
                                busy = false
                                booking = null
                            }
                        }) }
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
                                .onFailure { message = bookingError(it) }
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
        value = com.example.util.PhotoDecode.sampledAsync(data, 640)
    }
    var gallery by remember { mutableStateOf(false) }
    if (gallery) CarGalleryDialog(trip.driverId, onDismiss = { gallery = false })
    Box(Modifier.clickable { gallery = true }) { TripCarPhotoView(photo) }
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
    // The driver agreed: nothing is booked until the passenger says so.
    val scope = rememberCoroutineScope()
    var later by androidx.compose.runtime.saveable.rememberSaveable(trip.id, r?.agreedSom) { mutableStateOf(false) }
    if (me != null && r != null && !later && r.status == TripRequest.ACCEPTED && r.agreedSom in 1..(r.seatIds.size * trip.pricePerSeat) && me !in trip.bookedIds) {
        AlertDialog(
            onDismissRequest = { later = true },
            title = { Text(t("Забронировать?", "Брондойсузбу?")) },
            text = { Text(t("${trip.fromCity} → ${trip.toCity}. Водитель дал цену ${r.agreedSom} сом: ${tripSeatNames(r.seatIds, trip.seatsTotal)}.", "${trip.fromCity} → ${trip.toCity}. Айдоочу ${r.agreedSom} сом баа берди: ${tripSeatNames(r.seatIds, trip.seatsTotal)}.")) },
            confirmButton = {
                Button(
                    onClick = {
                        later = true
                        scope.launch {
                            repo.book(trip.id, r.seatIds, name, phone, r.agreedSom)
                                .onSuccess { onMessage(t("Места забронированы: ${tripSeatNames(r.seatIds, trip.seatsTotal)}", "Орундар брондолду: ${tripSeatNames(r.seatIds, trip.seatsTotal)}")) }
                                .onFailure { onMessage(bookingError(it)) }
                        }
                    },
                    modifier = Modifier.testTag("discount_book")
                ) { Text(t("Забронировать", "Брондоо")) }
            },
            dismissButton = {
                TextButton(onClick = { later = true; scope.launch { repo.withdrawRequest(trip.id) } }, modifier = Modifier.testTag("discount_refuse")) { Text(t("Не бронировать", "Брондобоо")) }
            }
        )
    }
    val chip = when (r?.status) {
        TripRequest.PENDING -> t("Ждём ответа водителя", "Айдоочунун жообун күтөбүз")
        TripRequest.ACCEPTED -> t("Цена ${r.agreedSom} сом: подтвердите", "${r.agreedSom} сом: ырастаңыз")
        TripRequest.DECLINED -> t("Скидки нет", "Арзандатуу жок")
        else -> null
    }
    TripTile(trip, photo = { TripCarPhoto(trip, repo) }, chip = chip, onChoose = onChoose, modifier = modifier, onChat = onChat)
}

/** Why the booking did not go through, in plain words. */
private fun bookingError(e: Throwable): String {
    val refused = e.message.orEmpty().contains("PERMISSION_DENIED")
    return if (refused) t("Не удалось забронировать: машина уже уехала или места заняты.", "Брондолгон жок: унаа кетип калды же орундар бош эмес.")
    else t("Не удалось забронировать: ${e.message}", "Брондоо ишке ашкан жок: ${e.message}")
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
            Text(t("${trip.pricePerSeat} сом за место", "бир орун ${trip.pricePerSeat} сом"), fontWeight = FontWeight.Bold, color = inkTurquoise(), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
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
internal fun TripRequestView(trip: IntercityTrip, r: TripRequest, onWithdraw: () -> Unit, onChoose: () -> Unit, onBook: () -> Unit = {}) {
    val full = r.seatIds.size * trip.pricePerSeat
    Surface(shape = RoundedCornerShape(12.dp), color = KgTurquoise.copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth().testTag("trip_request_status")) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when (r.status) {
                TripRequest.PENDING -> {
                    Text(t("Вы просите скидку: ${tripSeatNames(r.seatIds, trip.seatsTotal)}. Ждём ответа водителя.", "Арзандатуу сурадыңыз: ${tripSeatNames(r.seatIds, trip.seatsTotal)}. Айдоочунун жообун күтөбүз."), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = onWithdraw) { Text(t("Отозвать запрос", "Сурооду кайтаруу")) }
                }
                TripRequest.ACCEPTED -> {
                    Text(t("Водитель дал цену ${r.agreedSom} сом. Забронировать?", "Айдоочу ${r.agreedSom} сом баа берди. Брондойсузбу?"), fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onBook, colors = ButtonDefaults.buttonColors(containerColor = KgTurquoise, contentColor = Color.White)) { Text(t("Забронировать", "Брондоо")) }
                        TextButton(onClick = onWithdraw) { Text(t("Не бронировать", "Брондобоо")) }
                    }
                }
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
    com.example.ui.components.DriverPageTheme(darkCards = true) {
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
    var starting by remember { mutableStateOf<IntercityTrip?>(null) }
    var chat by remember { mutableStateOf<Pair<IntercityTrip, com.example.data.firebase.TripChatThread>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    chat?.let { (trip, th) -> TripChatDialog(trip, th.passengerId, th.name, iAmDriver = true, repo = repo, onDismiss = { chat = null }) }
    if (creating || editing != null || template != null) {
        val close = { creating = false; editing = null; template = null }
        // Back closes the form first, not the whole tab.
        androidx.activity.compose.BackHandler(onBack = close)
        NewTripScreen(state, viewModel, repo, editing, template, onDone = { close(); message = it }, onDismiss = close)
    } else {
    FullPage(
        title = t("Межгород", "Шаар аралык"),
        tag = "driver_intercity_screen",
        onDismiss = onDismiss,
        bottom = {
            Button(
                onClick = {
                    // Only an approved driver may offer a trip.
                    if (com.example.util.AppKind.isDriver && com.example.data.model.AppRole.DRIVER !in state.allowedRoles) viewModel.offerDriverRegistration()
                    else creating = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = com.example.ui.components.DriverPageGreen),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("driver_new_trip")
            ) { Text(t("Новая поездка", "Жаңы сапар"), fontWeight = FontWeight.Bold) }
        }
    ) {
        val allOrders by remember { com.example.data.firebase.RideRepository(context).observeOpenIntercityOrders() }.collectAsState(initial = emptyList<com.example.data.firebase.SharedRide>())
        val myOffers = rememberMyOffers(allOrders, me, repo)
        val booked = state.driverBookedPreorders.filter { it.serviceType == "INTERCITY" }
        val offered = allOrders.count { myOffers[it.id] != null }
        var tab by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
        // Opened from the pre-order list or a notification: show that order with all its details.
        var openId by remember { mutableStateOf<String?>(null) }
        var presetTo by remember { mutableStateOf<String?>(null) }
        androidx.compose.runtime.LaunchedEffect(com.example.util.DriverNav.intercityOrderId) {
            com.example.util.DriverNav.intercityOrderId?.let { id ->
                openId = id
                tab = if (booked.any { it.id == id }) 1 else 0
                com.example.util.DriverNav.intercityOrderId = null
            }
        }
        // What is new since the driver last looked: seats taken, messages, a passenger's choice.
        val seen = remember { SeenNews(context) }
        var looked by remember { androidx.compose.runtime.mutableIntStateOf(0) }
        val chats = remember { androidx.compose.runtime.mutableStateMapOf<String, List<com.example.data.firebase.TripChatThread>>() }
        mine.forEach { trip ->
            androidx.compose.runtime.key(trip.id) {
                val threads by remember { repo.observeChatThreads(trip.id) }.collectAsState(initial = emptyList())
                androidx.compose.runtime.SideEffect { chats[trip.id] = threads }
            }
        }
        fun newSeats(trip: IntercityTrip) = looked.let { maxOf(0, trip.seatsTotal - trip.seatsLeft - seen.seats(trip.id)) }
        fun newMessages(trip: IntercityTrip) = looked.let { chats[trip.id].orEmpty().count { !it.lastFromDriver && it.lastAt > seen.chatAt(trip.id) } }
        val news = mine.sumOf { newSeats(it) + newMessages(it) + if (it.isLate()) 1 else 0 } + looked.let { booked.count { !seen.order(it.id) } }
        androidx.compose.runtime.LaunchedEffect(com.example.util.DriverNav.myTrips) {
            if (com.example.util.DriverNav.myTrips) { tab = 1; com.example.util.DriverNav.myTrips = false }
        }
        Column(Modifier.fillMaxSize()) {
        TwoTabs(
            t("Заказы пассажиров", "Жүргүнчү буйрутмалары") + " · ${allOrders.size}",
            t("Мои заказы", "Менин буйрутмаларым") + " · ${booked.size + offered + mine.size}",
            tab, DriverGreen, secondNew = news
        ) { tab = it }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            message?.let { m -> item { Text(m, color = (if (com.example.ui.components.LocalDarkCards.current) com.example.ui.components.DriverGreenBright else DriverGreenDark)) } }
            item {
                var seats by remember { mutableIntStateOf(com.example.util.CarSeats.get(context)) }
                var seatsSet by remember { mutableStateOf(com.example.util.CarSeats.isSet(context)) }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        if (seatsSet) t("Мест для пассажиров в машине (с передним):", "Унаада жүргүнчүлөргө орундар (алдыңкысы менен):")
                        else t("Сколько мест для пассажиров в вашей машине (с передним)? Пассажиры увидят схему по этому числу.", "Унаада жүргүнчүлөргө канча орун бар (алдыңкысы менен)? Жүргүнчүлөр схеманы ушул сан боюнча көрөт."),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.example.util.CarSeats.CHOICES.forEach { n ->
                            FilterChip(selected = seatsSet && seats == n, onClick = { seats = n; seatsSet = true; com.example.util.CarSeats.set(context, n); viewModel.syncCarSeats() }, label = { Text("$n") }, modifier = Modifier.testTag("car_seats_$n"))
                        }
                    }
                }
            }
            val shotsDone = com.example.data.firebase.RegPhoto.CAR.count { it.id in state.driverDocPhotos }
            if (shotsDone < com.example.data.firebase.RegPhoto.CAR.size) item {
                Text(
                    t("Пассажиры смотрят фото машины перед поездкой. Снято $shotsDone из ${com.example.data.firebase.RegPhoto.CAR.size}: добавьте остальные в «Профиль» → «Фото» → «Машина» (все стороны, салон, багажник).",
                        "Жүргүнчүлөр сапардан мурун унаанын сүрөтүн карашат. Тартылды $shotsDone / ${com.example.data.firebase.RegPhoto.CAR.size}: калгандарын «Профиль» → «Сүрөттөр» → «Унаа» бөлүмүнөн кошуңуз."),
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("car_photos_hint")
                )
            }
            item {
                DriverPassengerOrders(
                    orders = allOrders, myUid = me, myCar = state.driverCar, myPlate = state.driverPlate,
                    repo = repo, onOffer = { id, p -> viewModel.offerOnPreorder(id, p) }, onMessage = { message = it },
                    booked = booked, onStart = viewModel::startDriverPreorder, onStartAll = viewModel::startDriverTrip, onTakeMore = { presetTo = it; tab = 0 }, presetTo = presetTo, myOffers = myOffers, mineTab = tab == 1, openId = openId, unseen = { id -> looked.let { !seen.order(id) } }, onSeen = { id -> if (!seen.order(id)) { seen.markOrder(id); looked++ } }
                )
            }
            if (tab == 1) {
            item { Text(t("Мои рейсы", "Менин рейстерим") + " · ${mine.size}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
            if (mine.isEmpty()) {
                item {
                    com.example.ui.components.DriverEmptyState(
                        Icons.Default.Route,
                        t("Опубликуйте поездку", "Сапар жарыялаңыз"),
                        t("Укажите маршрут, время и цену за место. Пассажиры бронируют места, а вы видите их имена и телефоны.", "Маршрутту, убакытты жана орундун баасын жазыңыз. Жүргүнчүлөр орун брондошот, сиз алардын атын жана телефонун көрөсүз.")
                    )
                }
            }
            items(mine, key = { it.id }) { trip ->
                val bookings by remember(trip.id) { repo.observeBookings(trip.id) }.collectAsState(initial = emptyList<SeatBooking>())
                val requests by remember(trip.id) { repo.observeRequests(trip.id) }.collectAsState(initial = emptyList<TripRequest>())
                var expanded by androidx.compose.runtime.saveable.rememberSaveable(trip.id) { mutableStateOf(false) }
                val threads = chats[trip.id].orEmpty()
                // An open card shows everything, so nothing in it stays "new".
                androidx.compose.runtime.LaunchedEffect(expanded, trip.seatsLeft, threads) {
                    if (expanded) { seen.markTrip(trip.id, trip.seatsTotal - trip.seatsLeft, threads.maxOfOrNull { it.lastAt } ?: 0L); looked++ }
                }
                val seats = newSeats(trip)
                val messages = newMessages(trip)
                TripCard(
                    trip, open = expanded, onToggle = { expanded = !expanded },
                    news = listOfNotNull(
                        if (trip.isLate()) t("время вышло: поменяйте время", "убакыт өттү: убакытты өзгөртүңүз") else null,
                        if (seats > 0) t("новых мест занято: $seats", "жаңы ээленген орун: $seats") else null,
                        if (messages > 0) t("новых сообщений: $messages", "жаңы билдирүү: $messages") else null
                    ),
                    badge = when {
                        trip.status == IntercityTrip.COMPLETED -> t("завершён", "аяктады")
                        trip.status == IntercityTrip.STARTED -> t("в пути", "жолдо")
                        requests.isNotEmpty() -> t("просят скидку", "арзандатуу сурашат")
                        else -> null
                    }
                ) {
                    val names = bookings.flatMap { b -> b.seatIds.map { it to b.name.substringBefore(' ').ifBlank { b.name } } }.toMap()
                    TripSeatMap(total = trip.seatsTotal, taken = trip.takenSeats.toSet(), names = names)
                    val unplaced = (trip.seatsTotal - trip.seatsLeft) - trip.takenSeats.size
                    if (unplaced > 0) Text(t("Ещё $unplaced мест забронировано без выбора места", "Дагы $unplaced орун орун тандалбай брондолгон"), style = MaterialTheme.typography.bodySmall)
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
                    if (trip.status == IntercityTrip.COMPLETED) {
                        val stars by remember(trip.id) { repo.observeRatings(trip.id) }.collectAsState(initial = emptyList<Int>())
                        Text(
                            t("Рейс завершён", "Рейс аяктады") + if (stars.isEmpty()) "" else t(" • оценок: ${stars.size} • ★ ${"%.1f".format(java.util.Locale.US, stars.average())}", " • баа: ${stars.size} • ★ ${"%.1f".format(java.util.Locale.US, stars.average())}"),
                            color = (if (com.example.ui.components.LocalDarkCards.current) com.example.ui.components.DriverGreenBright else DriverGreenDark), fontWeight = FontWeight.Bold, modifier = Modifier.testTag("trip_completed_note")
                        )
                    } else if (trip.canStart()) {
                        Button(
                            onClick = { starting = trip },
                            colors = ButtonDefaults.buttonColors(containerColor = DriverGreen, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().testTag("driver_start_trip")
                        ) { Text(t("Поехали", "Кеттик"), fontWeight = FontWeight.Bold) }
                    } else if (trip.status == IntercityTrip.STARTED) {
                        Button(
                            onClick = { scope.launch { repo.completeTrip(trip.id).onSuccess { message = t("Рейс завершён. Пассажиры могут поставить оценку.", "Рейс аяктады. Жүргүнчүлөр баа бере алат.") }.onFailure { message = t("Не удалось завершить: ${it.message}", "Аяктоо ишке ашкан жок: ${it.message}") } } },
                            colors = ButtonDefaults.buttonColors(containerColor = DriverGreen, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().testTag("driver_complete_trip")
                        ) { Text(t("Завершить рейс", "Рейсти аяктоо"), fontWeight = FontWeight.Bold) }
                    }
                    if (trip.isLate()) {
                        Text(t("Ещё ищете пассажиров? Свободно мест: ${trip.seatsLeft}. Пока время прошедшее, пассажиры эту машину не видят.", "Дагы жүргүнчү издеп жатасызбы? Бош орун: ${trip.seatsLeft}. Убакыт өтүп кеткендиктен жүргүнчүлөр бул унааны көрбөйт."))
                        Button(
                            onClick = { editing = trip },
                            colors = ButtonDefaults.buttonColors(containerColor = DriverGreen, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().testTag("driver_move_trip")
                        ) { Text(t("Поменять время", "Убакытты өзгөртүү"), fontWeight = FontWeight.Bold) }
                    }
                    DriverTripActions(
                        upcoming = trip.departureMillis > System.currentTimeMillis() && trip.status == IntercityTrip.OPEN,
                        departed = trip.departureMillis <= System.currentTimeMillis(),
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
        }
        }
    starting?.let { trip ->
        AlertDialog(
            onDismissRequest = { starting = null },
            title = { Text(t("Выезжаете?", "Жолго чыгасызбы?")) },
            text = { Text(t("${trip.fromCity} → ${trip.toCity}, пассажиров: ${trip.seatsTotal - trip.seatsLeft}. Рейс пропадёт из общего списка.", "${trip.fromCity} → ${trip.toCity}, жүргүнчү: ${trip.seatsTotal - trip.seatsLeft}. Рейс жалпы тизмеден өчөт.")) },
            confirmButton = {
                Button(
                    onClick = {
                        starting = null
                        scope.launch { repo.startTrip(trip.id).onSuccess { message = t("Счастливой дороги! Когда довезёте, нажмите «Завершить рейс».", "Ак жол! Жеткиргенде «Рейсти аяктоо» баскычын басыңыз.") }.onFailure { message = t("Не удалось отметить выезд: ${it.message}", "Белгилөө ишке ашкан жок: ${it.message}") } }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DriverGreen, contentColor = Color.White),
                    modifier = Modifier.testTag("driver_start_trip_confirm")
                ) { Text(t("Поехали", "Кеттик")) }
            },
            dismissButton = { TextButton(onClick = { starting = null }) { Text(t("Назад", "Артка")) } }
        )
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

/** Fields as solid blocks, a step lighter than the page. */
@Composable
private fun filledField() = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface)

@Composable
private fun filledInput() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant
)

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
internal fun DriverTripActions(upcoming: Boolean, onEdit: () -> Unit, onShare: () -> Unit, onRepeat: () -> Unit, onBack: () -> Unit, onCancel: () -> Unit, departed: Boolean = !upcoming) {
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
        else if (departed) Text(t("Выезд прошёл — комиссия с занятых мест добавлена во вкладке «Деньги»", "Жолго чыгуу убактысы өттү — ээленген орундардын комиссиясы «Акча» бөлүмүнө кошулду"), style = MaterialTheme.typography.bodySmall)
    }
}

/** Ready-made conditions the driver can add to the comment with one tap. */
private fun tripConditions() = listOf(
    t("Забираю у автовокзала", "Автобекеттен алам"),
    t("Беру багаж", "Жүк алам"),
    t("Не курить", "Чылым чегүүгө болбойт"),
    t("Можно с животными", "Жаныбар менен болот"),
    t("Заберу из дома", "Үйдөн алып кетем")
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

    com.example.ui.components.DriverPageTheme(darkCards = true) {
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
                CityField(t("Откуда", "Кайдан"), from, t("не выбрано", "тандала элек"), "new_trip_from", filled = true) { from = it }
                CityField(t("Куда", "Кайда"), to, t("не выбрано", "тандала элек"), "new_trip_to", filled = true) { to = it }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = ::pickDate, shape = RoundedCornerShape(12.dp), colors = filledField(), modifier = Modifier.weight(1f).height(50.dp).testTag("trip_date")) {
                    Text(SimpleDateFormat("EE, d MMM", com.example.i18n.dateLocale).format(departure))
                }
                OutlinedButton(onClick = ::pickTime, shape = RoundedCornerShape(12.dp), colors = filledField(), modifier = Modifier.weight(1f).height(50.dp).testTag("trip_time")) {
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
                colors = filledInput(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("trip_price")
            )
            OutlinedTextField(
                value = comment,
                onValueChange = { comment = it.take(120) },
                label = { Text(t("Комментарий (необязательно)", "Комментарий (милдеттүү эмес)")) },
                placeholder = { Text(t("Выезжаю от автовокзала, беру багаж", "Автобекеттен чыгам, жүк алам")) },
                colors = filledInput(),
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
}
