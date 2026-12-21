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
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.runtime.key
import com.example.ui.components.DriverGreen
import com.example.ui.components.DriverGreenDark
import kotlinx.coroutines.launch

/** Driver: passengers' open intercity orders, filtered by the direction the driver drives (default: any). */
@Composable
internal fun DriverPassengerOrders(
    orders: List<SharedRide>, myUid: String?, myCar: String, myPlate: String,
    repo: IntercityRepository, onOffer: (String, Int) -> Unit, onMessage: (String) -> Unit,
    /** Orders where a passenger already took my offer: the trip is mine now. */
    booked: List<SharedRide> = emptyList(), onStart: (SharedRide) -> Unit = {},
    myOffers: Map<String, RideOffer?> = emptyMap(),
    /** The «Мои заказы» tab: what I offered on or was chosen for. Otherwise the new orders. */
    mineTab: Boolean = false,
    titled: Boolean = true,
    /** The order that was tapped elsewhere: first in the list and unfolded. */
    openId: String? = null,
    /** A booked order was unfolded. */
    onSeen: (String) -> Unit = {},
    unseen: (String) -> Boolean = { false },
    /** Several booked passengers of one trip set off together. */
    onStartAll: (List<SharedRide>) -> Unit = {},
    /** «Взять ещё»: the order list of this direction. */
    onTakeMore: (String) -> Unit = {},
    presetTo: String? = null
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var to by remember { mutableStateOf("") }
    val all = orders.filter { it.serviceType == "INTERCITY" }
    val mine = booked.filter { it.serviceType == "INTERCITY" }
    val offered = all.filter { myOffers[it.id] != null }
    androidx.compose.runtime.LaunchedEffect(openId) { if (openId != null) to = "" }
    androidx.compose.runtime.LaunchedEffect(presetTo) { if (presetTo != null) to = presetTo }
    // An order I offered on stays in the list: other drivers offer too, and it leaves only when the passenger chooses.
    val shown = all.filter { com.example.data.model.KgGeoCatalog.placeMatches(to, it.dropoffAddress) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().testTag("driver_passenger_orders")) {
        if (mineTab && (mine.isNotEmpty() || offered.isNotEmpty())) {
            if (titled) SectionTitle(t("Мои заявки", "Менин арыздарым") + " · ${mine.size + offered.size}")
            groupBooked(mine).sortedByDescending { g -> g.any { it.id == openId } }.forEach { g ->
                val first = g.first()
                val taken = g.sumOf { it.seats ?: 1 }
                key(g.joinToString { it.id }) {
                    FoldCard(
                        forceOpen = g.any { it.id == openId },
                        title = "${first.city} → ${first.dropoffAddress}",
                        summary = listOfNotNull(first.scheduledAtMillis?.let { com.example.util.formatDeparture(it) }, t("${g.sumOf { it.priceSom }} сом", "${g.sumOf { it.priceSom }} сом")).joinToString(" • "),
                        badge = t("Забронировано", "Брондолду"),
                        news = if (g.any { unseen(it.id) }) listOf(t("пассажир выбрал вас", "жүргүнчү сизди тандады")) else emptyList(),
                        tag = "driver_booked_order", onOpen = { g.forEach { onSeen(it.id) } }, fresh = g.any { unseen(it.id) }
                    ) {
                        g.forEach { r ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(r.passengerName.ifBlank { t("Пассажир", "Жүргүнчү") } + " · " + t("${r.seats ?: 1} мест.", "${r.seats ?: 1} орун") + " · ${r.priceSom} " + t("сом", "сом"), fontWeight = FontWeight.SemiBold)
                                Text(r.pickupAddress, style = MaterialTheme.typography.bodySmall)
                                if (r.passengerPhone.isNotBlank()) OutlinedButton(
                                    onClick = { runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:${r.passengerPhone}"))) } },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(t("Позвонить", "Чалуу")) }
                            }
                        }
                        Text(t("В машине занято $taken из $CAR_SEATS мест", "Унаада $taken / $CAR_SEATS орун ээленди"), style = MaterialTheme.typography.bodySmall)
                        LinearProgressIndicator(progress = { (taken.toFloat() / CAR_SEATS).coerceIn(0f, 1f) }, color = DriverGreen, modifier = Modifier.fillMaxWidth().height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            if (taken < CAR_SEATS) OutlinedButton(
                                onClick = { onTakeMore(first.dropoffAddress) },
                                modifier = Modifier.weight(1f).testTag("driver_take_more")
                            ) { Text(t("Взять ещё пассажиров", "Дагы жүргүнчү алуу"), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                            Button(
                                onClick = { if (g.size > 1) onStartAll(g) else onStart(first) },
                                colors = ButtonDefaults.buttonColors(containerColor = DriverGreen, contentColor = Color.White),
                                modifier = Modifier.weight(1f).testTag("driver_booked_start")
                            ) { Text(if (g.size > 1) t("Выехать со всеми", "Баары менен чыгуу") else t("Выехать", "Чыгуу")) }
                        }
                    }
                }
            }
            offered.forEach { r -> key(r.id) { OrderCard(r, myOffers[r.id], myCar, myPlate, repo, onOffer, onMessage) } }
        }
        if (mineTab) return@Column
        // One field: where to. With many orders the driver keeps only one direction.
        CityField(t("Направление", "Багыт"), to, t("любое", "каалаган"), "orders_to", regions = true) { to = it }
        if (shown.isEmpty()) {
            Text(t("Пока нет заказов пассажиров", "Азырынча жүргүнчүлөрдүн буйрутмалары жок"), style = MaterialTheme.typography.bodyMedium)
        }
        shown.sortedByDescending { it.id == openId }.forEach { r -> key(r.id) { OrderCard(r, myOffers[r.id], myCar, myPlate, repo, onOffer, onMessage, r.id == openId) } }
    }
}

internal const val CAR_SEATS = com.example.data.model.SharedTrip.SEATS

/** Booked passengers going the same way at about the same time are one trip. */
internal fun groupBooked(list: List<SharedRide>): List<List<SharedRide>> {
    val out = mutableListOf<MutableList<SharedRide>>()
    for (r in list.sortedBy { it.scheduledAtMillis ?: Long.MAX_VALUE }) {
        val g = out.firstOrNull { g -> com.example.data.model.SharedTrip.sameTrip(g.first(), r) }
        if (g != null) g.add(r) else out.add(mutableListOf(r))
    }
    return out
}

/** My own offer for every open intercity order: it decides which tab the order is on. */
@Composable
internal fun rememberMyOffers(orders: List<SharedRide>, myUid: String?, repo: IntercityRepository): Map<String, RideOffer?> =
    orders.associate { r ->
        r.id to key(r.id) {
            remember(r.id, myUid) { myUid?.let { repo.observeMyOffer(r.id, it) } ?: kotlinx.coroutines.flow.flowOf(null) }.collectAsState(initial = null).value
        }
    }

/** Two big tabs at the top of a page. */
@Composable
internal fun TwoTabs(first: String, second: String, selected: Int, color: Color, padded: Boolean = true, secondNew: Int = 0, onSelect: (Int) -> Unit) {
    val swipe = com.example.ui.components.LocalSwipeTabs.current
    androidx.compose.runtime.SideEffect {
        swipe?.right = if (selected == 1) ({ onSelect(0) }) else null
        swipe?.left = if (selected == 0) ({ onSelect(1) }) else null
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = if (padded) 16.dp else 0.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(first, second).forEachIndexed { i, label ->
            Surface(
                onClick = { onSelect(i) }, shape = RoundedCornerShape(12.dp),
                color = if (selected == i) color else if (com.example.ui.components.LocalDarkCards.current) com.example.ui.components.DriverGreenDark else color.copy(alpha = 0.12f),
                contentColor = if (selected == i) Color.White else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).heightIn(min = 46.dp).testTag("page_tab_$i")
            ) {
                Box(contentAlignment = androidx.compose.ui.Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(label, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f, fill = false))
                        if (i == 1 && secondNew > 0) Surface(shape = RoundedCornerShape(9.dp), color = Color(0xFFC62F2F), contentColor = Color.White) {
                            Text("$secondNew", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
}

/** A folded card: route and one line; a tap opens the rest. */
@Composable
private fun FoldCard(title: String, summary: String, badge: String? = null, tag: String, forceOpen: Boolean = false, news: List<String> = emptyList(), onOpen: () -> Unit = {}, fresh: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(open) { if (open) onOpen() }
    androidx.compose.runtime.LaunchedEffect(forceOpen) { if (forceOpen) open = true }
    Surface(shape = RoundedCornerShape(14.dp), color = if (fresh) NewsCardColor else if (com.example.ui.components.LocalDarkCards.current) com.example.ui.components.DriverGreenDark else MaterialTheme.colorScheme.surface, contentColor = if (fresh) NewsTextColor else MaterialTheme.colorScheme.onSurface, border = androidx.compose.foundation.BorderStroke(if (fresh) 2.dp else 1.dp, if (fresh) NewsBorderColor else DriverGreen.copy(alpha = 0.5f)), modifier = Modifier.fillMaxWidth().testTag(tag)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Column(Modifier.fillMaxWidth().clickable { open = !open }.testTag("fold_header"), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (badge != null) Text(badge, color = (if (com.example.ui.components.LocalDarkCards.current) com.example.ui.components.DriverGreenBright else DriverGreenDark), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                    Icon(if (open) androidx.compose.material.icons.Icons.Default.ExpandLess else androidx.compose.material.icons.Icons.Default.ExpandMore, contentDescription = null)
                }
                Text(summary, style = MaterialTheme.typography.bodyMedium)
                NewsChips(news)
            }
            if (open) content()
        }
    }
}

/** One open order: folded; inside are the passenger's price and my offer. */
@Composable
private fun OrderCard(
    r: SharedRide, offer: RideOffer?, myCar: String, myPlate: String,
    repo: IntercityRepository, onOffer: (String, Int) -> Unit, onMessage: (String) -> Unit, forceOpen: Boolean = false
) {
    val scope = rememberCoroutineScope()
    var dialog by remember { mutableStateOf(false) }
    val time = r.scheduledAtMillis?.let { com.example.util.formatDeparture(it) }
    FoldCard(
        title = "${r.city} → ${r.dropoffAddress}",
        summary = listOfNotNull(time, if (offer?.status == RideOffer.PENDING) t("ваша цена ${offer.priceSom} сом", "сиздин баа ${offer.priceSom} сом") else t("${r.priceSom} сом", "${r.priceSom} сом")).joinToString(" • "),
        badge = when {
            offer == null -> null
            offer.status != RideOffer.PENDING -> t("отказ", "баш тартты")
            offer.askDiscount -> t("просит скидку", "арзандатуу сурайт")
            else -> t("ждём ответа", "жооп күтөбүз")
        },
        tag = "intercity_order", forceOpen = forceOpen
    ) {
        Text(listOfNotNull(t("${r.seats ?: 1} мест.", "${r.seats ?: 1} орун"), r.passengerName.substringBefore(' ').takeIf { it.isNotBlank() }).joinToString(" • "), style = MaterialTheme.typography.bodyMedium)
        Text(t("Пассажир даёт ${r.priceSom} сом", "Жүргүнчү ${r.priceSom} сом берет"), color = (if (com.example.ui.components.LocalDarkCards.current) com.example.ui.components.DriverGreenBright else DriverGreenDark), fontWeight = FontWeight.SemiBold)
        val o = offer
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
