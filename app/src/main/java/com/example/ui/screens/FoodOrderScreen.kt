package com.example.ui.screens

import com.example.i18n.t
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.ui.FOOD_DELIVERY_FEE_SOM
import com.example.ui.EXTRA_VENUE_FEE_SOM
import com.example.ui.FoodPart
import com.example.ui.KgTaxiUiState
import com.example.ui.KgTaxiViewModel
import com.example.ui.theme.KgInk
import com.example.ui.theme.KgTurquoise

private const val PLACES_SHOWN = 30

/** One venue of the cart with what it adds up to. */
private class CartPart(
    val shop: com.example.data.model.Shop,
    val counts: androidx.compose.runtime.snapshots.SnapshotStateMap<Int, Int>,
    val sum: Int,
    val offer: com.example.data.model.ShopCart.Offer?,
    val closedUntil: String?,
    val belowMin: Boolean
)

private data class FoodKind(val id: String, val title: String, val icon: ImageVector, val hint: String)

private val FOOD_KINDS get() = listOf(
    FoodKind("Из кафе", t("Из кафе", "Кафеден"), Icons.Default.Restaurant, t("Лагман 2 порции, самса 4 шт, чай", "Лагман 2 порция, самса 4 даана, чай")),
    FoodKind("Продукты", t("Продукты", "Азык-түлүк"), Icons.Default.ShoppingCart, t("Хлеб, молоко 2 л, яйца 10 шт, сахар 1 кг", "Нан, сүт 2 л, жумуртка 10 даана, кум шекер 1 кг")),
    FoodKind("Аптека", t("Аптека", "Дарыкана"), Icons.Default.LocalPharmacy, t("Парацетамол, пластырь, витамин C", "Парацетамол, лейкопластырь, C витамини"))
)

/**
 * "Еда и продукты": the customer writes what to buy, a courier (a driver who takes deliveries)
 * buys it and brings it. Ordering stays off until prepayment works: delivery is never paid in cash.
 */
/** Turn on together with in-app prepayment. */
private const val FOOD_ORDERS_ON = false

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FoodOrderScreen(state: KgTaxiUiState, viewModel: KgTaxiViewModel, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    var kind by remember { mutableStateOf(FOOD_KINDS.first()) }
    var lines by remember { mutableStateOf(emptyList<CartLine>()) }
    var inCart by remember { mutableStateOf(false) }
    var shop by remember { mutableStateOf("") }
    var goods by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var itemsError by remember { mutableStateOf(false) }

    // Cafes and shops of the city. With none added, the page is just the shopping list, as before.
    val context = androidx.compose.ui.platform.LocalContext.current
    val city = state.selectedCity.name
    val real by remember(city) { com.example.data.firebase.ShopRepository(context).observe(city) }.collectAsState(emptyList())
    val shops = if (real.isEmpty() && com.example.data.model.DemoExamples.ON) listOf(demoShop(city)) else real
    // Places from the open map: no menu, choosing one fills "where to buy".
    val mapPlaces by produceState(emptyList<Pair<com.example.data.model.Shop, com.example.data.model.GeoPoint>>()) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { com.example.data.model.Places.parse(context.assets.open("places.tsv").bufferedReader().use { it.readText() }) }.getOrDefault(emptyList())
        }
    }
    val places = remember(mapPlaces, city, state.pickupPoint) { com.example.data.model.Places.nearest(mapPlaces, city, state.pickupPoint) }
    val ratings by remember(city) { com.example.data.firebase.ShopRepository(context).observeRatings(city) }.collectAsState(emptyMap())
    var byList by remember { mutableStateOf(false) }
    var view by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(PlacesView.TILES) }
    var openOnly by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var allDay by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var openId by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    // The cart outlives the venue page: dishes stay while the customer looks at another venue.
    val carts = remember { HashMap<String, androidx.compose.runtime.snapshots.SnapshotStateMap<Int, Int>>() }
    val counts = remember(openId) { carts.getOrPut(openId ?: "") { mutableStateMapOf() } }
    val promos = remember { mutableStateMapOf<String, String>() }
    val promo = promos[openId ?: ""] ?: ""
    val histories = remember { mutableStateMapOf<String, Pair<Int, Long>>() }
    val lastItems by remember(openId) {
        val uid = viewModel.currentUid()
        if (openId != null && uid.isNotBlank()) com.example.data.firebase.ShopRepository(context).observeLastItems(openId!!, uid) else kotlinx.coroutines.flow.flowOf("")
    }.collectAsState("")
    val open = shops.firstOrNull { it.id == openId }
    val listForm = byList || (shops.isEmpty() && places.isEmpty())
    val back = {
        when {
            inCart -> inCart = false
            openId != null -> openId = null
            byList && (shops.isNotEmpty() || places.isNotEmpty()) -> byList = false
            else -> onDismiss()
        }
    }

    val minuteOfDay = remember(kind, openId, byList) { java.util.Calendar.getInstance().let { it.get(java.util.Calendar.HOUR_OF_DAY) * 60 + it.get(java.util.Calendar.MINUTE) } }
    val found = remember(places, kind, query, openOnly, allDay, minuteOfDay) {
        com.example.data.model.ShopCart.find(places, kind.id, query).filter { p ->
            val o = com.example.data.model.Places.openAt(p.hours, minuteOfDay)
            (!openOnly || o?.now == true) && (!allDay || (o?.now == true && o.until.isEmpty()))
        }
    }
    // The nearest ones, the closed among them last.
    val shown = remember(found) { found.take(PLACES_SHOWN).sortedBy { com.example.data.model.Places.openAt(it.hours, minuteOfDay)?.now == false } }
    val choosePlace = { place: com.example.data.model.Shop -> shop = place.label.take(60); byList = true }

    // Everything in the cart, venue by venue: totals, the venue's own discount, closed hours, the minimum order.
    val cartShops = shops.filter { sh -> carts[sh.id]?.values?.any { it > 0 } == true }
    val uidNow = viewModel.currentUid()
    cartShops.forEach { sh ->
        key(sh.id) {
            LaunchedEffect(sh.id, uidNow) {
                if (uidNow.isNotBlank()) com.example.data.firebase.ShopRepository(context).observeHistory(sh.id, uidNow).collect { histories[sh.id] = it }
            }
        }
    }
    val parts = if (listForm) emptyList() else cartShops.map { sh ->
        val c = carts.getValue(sh.id)
        val sum = com.example.data.model.ShopCart.totalSom(sh, c)
        val h = histories[sh.id] ?: (0 to 0L)
        val nowMs = System.currentTimeMillis()
        val cal = java.util.Calendar.getInstance()
        val weekend = cal.get(java.util.Calendar.DAY_OF_WEEK).let { d -> d == java.util.Calendar.SATURDAY || d == java.util.Calendar.SUNDAY }
        CartPart(
            sh, c, sum,
            com.example.data.model.ShopCart.best(sh, c, h.first, h.second, nowMs, promos[sh.id] ?: ""),
            com.example.data.model.ShopCart.closedUntil(sh, nowMs, weekend, cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)),
            sh.minOrderSom > 0 && sum < sh.minOrderSom
        )
    }

    // A page under the app header (logo, language, profile), not a window over it.
    androidx.activity.compose.BackHandler(onBack = back)
    Surface(modifier = modifier.fillMaxSize().testTag("food_screen"), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = back) { Icon(Icons.Default.ArrowBack, contentDescription = t("Назад", "Артка")) }
                    Text(if (inCart) t("Корзина", "Себет") else open?.name ?: t("Еда и продукты", "Тамак жана азык-түлүк"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
                // Outside the scrolling part, so a finger moves the map and not the page.
                if (open == null && !listForm && view == PlacesView.MAP) PlacesMap(shown, state.pickupPoint, choosePlace)
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (inCart || open != null) {
                        if (inCart) {
                            parts.forEach { part ->
                            val open = part.shop
                            val counts = part.counts
                            val promo = promos[open.id] ?: ""
                            Text(open.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            open.menu.forEachIndexed { i, item -> if ((counts[i] ?: 0) > 0) MenuRow(item.name, item.priceSom, item.left, counts[i] ?: 0, item.desc, item.tags, item.photo) { counts[i] = it } }
                            if (open.promos.isNotEmpty()) {
                                OutlinedTextField(
                                    value = promo,
                                    onValueChange = { promos[open.id] = it.filter { c -> c.isLetterOrDigit() }.take(12).uppercase() },
                                    label = { Text(t("Промокод", "Промокод")) },
                                    supportingText = if (promo.isBlank()) null else ({
                                        Text(if (com.example.data.model.ShopCart.promoOk(open, promo, System.currentTimeMillis())) t("Код принят", "Код кабыл алынды") else t("Код не подходит", "Код туура келбейт"))
                                    }),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("promo_code")
                                )
                            }
                            }
                            if (parts.isEmpty()) Text(t("В корзине пока пусто", "Себет азырынча бош"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedButton(onClick = { inCart = false; openId = null }, modifier = Modifier.fillMaxWidth().testTag("cart_add_more")) {
                                Text(t("Добавить из другого заведения", "Башка жерден кошуу"))
                            }
                            Text(t("Куда доставить", "Кайда жеткирүү"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(state.pickupAddress.ifBlank { t("Определяем адрес…", "Дарек аныкталууда…") }, fontWeight = FontWeight.SemiBold)
                            PaymentRow()
                        } else if (open != null) {
                            Surface(shape = RoundedCornerShape(16.dp), color = com.example.ui.theme.UberGreen.copy(alpha = 0.14f), modifier = Modifier.fillMaxWidth().testTag("shop_header")) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(Modifier.size(52.dp).background(com.example.ui.theme.UberGreen, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                                        Icon(kind.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(open.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        val line = listOf(open.address, open.hours).filter { it.isNotBlank() }.joinToString(" · ")
                                        if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        val extra = listOfNotNull(
                                            open.point?.let { p -> com.example.data.model.Delivery.km(p, state.pickupPoint).let { k -> t("доставка ${com.example.data.model.Delivery.feeSom(k)} сом · около ${com.example.data.model.Delivery.minutes(k)} мин", "жеткирүү ${com.example.data.model.Delivery.feeSom(k)} сом · болжол менен ${com.example.data.model.Delivery.minutes(k)} мүн") } },
                                            open.minOrderSom.takeIf { it > 0 }?.let { t("минимум $it сом", "минимум $it сом") }
                                        ).joinToString(" · ")
                                        if (extra.isNotBlank()) Text(extra, style = MaterialTheme.typography.bodySmall, color = com.example.ui.theme.UberGreen, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            val again = remember(lastItems, open) { com.example.data.model.ShopCart.repeatCounts(open, lastItems) }
                            if (again.isNotEmpty() && counts.values.all { it == 0 }) {
                                OutlinedButton(onClick = { again.forEach { (i, n) -> counts[i] = n } }, modifier = Modifier.fillMaxWidth().testTag("repeat_order")) {
                                    Text(t("Повторить прошлый заказ", "Мурунку буйрутманы кайталоо"))
                                }
                            }
                            open.menu.forEachIndexed { i, item -> MenuRow(item.name, item.priceSom, item.left, counts[i] ?: 0, item.desc, item.tags, item.photo) { counts[i] = it } }
                        }
                        Text(t("Заказы скоро откроются: оплата будет только заранее, в приложении.", "Буйрутма жакында ачылат: төлөм алдын ала колдонмодо гана болот."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                    if (!listForm) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it.take(40) },
                            placeholder = { Text(t("Блюдо, кафе или магазин", "Тамак, кафе же дүкөн")) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("shop_search")
                        )
                    } else Text(
                        t("Заказы скоро откроются: оплата будет только заранее, в приложении.", "Буйрутма жакында ачылат: төлөм алдын ала колдонмодо гана болот."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FOOD_KINDS.forEach { k ->
                            val on = kind == k
                            Surface(
                                onClick = { kind = k },
                                shape = RoundedCornerShape(14.dp),
                                color = if (on) com.example.ui.theme.UberGreen else com.example.ui.theme.UberGreen.copy(alpha = 0.14f),
                                modifier = Modifier.weight(1f).testTag("food_kind_${k.id}")
                            ) {
                                Column(Modifier.padding(vertical = 12.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(k.icon, contentDescription = null, modifier = Modifier.size(26.dp), tint = if (on) Color.White else com.example.ui.theme.UberGreen)
                                    Text(k.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, color = if (on) Color.White else MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                    if (!listForm) {
                        PlacesBar(view, { view = it }, openOnly, { openOnly = !openOnly }, allDay, { allDay = !allDay })
                        com.example.data.model.ShopCart.find(shops, kind.id, query).forEach { shop -> ShopRow(shop, ratings[shop.id]) { openId = shop.id } }
                        PlaceItems(shown, view, state.pickupPoint, minuteOfDay, choosePlace)
                        if (found.isEmpty() && places.isNotEmpty()) Text(t("Ничего не найдено", "Эч нерсе табылган жок"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (found.size > PLACES_SHOWN) Text(t("Показаны ближайшие. Остальные найдите по названию.", "Эң жакындары көрсөтүлдү. Калгандарын аты боюнча издеңиз."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        BuyByListRow { shop = ""; byList = true }
                        if (found.isNotEmpty()) Text("© OpenStreetMap contributors", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                    ShoppingCartEditor(lines, kind.hint, itemsError) { lines = it; itemsError = false }
                    OutlinedTextField(
                        value = shop,
                        onValueChange = { shop = it.take(60) },
                        label = { Text(t("Где купить (необязательно)", "Кайдан алуу (милдеттүү эмес)")) },
                        placeholder = { Text(t("Любой магазин рядом", "Жакын жердеги каалаган дүкөн")) },
                        leadingIcon = { Icon(Icons.Default.Storefront, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("food_shop")
                    )
                    OutlinedTextField(
                        value = goods,
                        onValueChange = { v -> goods = v.filter { it.isDigit() }.take(6) },
                        label = { Text(t("Примерная сумма покупок, сом", "Сатып алуунун болжолдуу суммасы, сом")) },
                        leadingIcon = { Icon(Icons.Default.Payments, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("food_goods")
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(60) },
                        label = { Text(t("Комментарий курьеру", "Курьерге комментарий")) },
                        placeholder = { Text(t("Подъезд 2, позвонить у двери", "2-подъезд, эшиктен чалыңыз")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Surface(shape = RoundedCornerShape(14.dp), color = KgTurquoise.copy(alpha = 0.10f), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Place, contentDescription = null, tint = Color(0xFFC62828))
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(t("Куда доставить", "Кайда жеткирүү"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(state.pickupAddress.ifBlank { t("Определяем адрес…", "Дарек аныкталууда…") }, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    PaymentRow()
                    FoodAdSlot()
                    }
                    }
                }
                // The venue page and the cart share one set of numbers; the catalog shows a bar only when the cart is not empty.
                val cartAllSom = parts.sumOf { it.sum }
                val cartSom = if (listForm) goods.toIntOrNull() ?: 0 else cartAllSom
                val offerSom = parts.sumOf { it.offer?.som ?: 0 }
                val goodsSom = cartSom - offerSom
                val farKm = parts.mapNotNull { p -> p.shop.point?.let { com.example.data.model.Delivery.km(it, state.pickupPoint) } }.maxOrNull()
                val extraStops = (parts.size - 1).coerceAtLeast(0)
                val fee = (farKm?.let { com.example.data.model.Delivery.feeSom(it) } ?: FOOD_DELIVERY_FEE_SOM) + EXTRA_VENUE_FEE_SOM * extraStops
                val minutes = (farKm?.let { com.example.data.model.Delivery.minutes(it) } ?: 30) + 10 * extraStops
                val closedPart = parts.firstOrNull { it.closedUntil != null }
                val belowMinPart = parts.firstOrNull { it.belowMin }
                val demo = parts.any { com.example.data.model.DemoExamples.isDemo(it.shop.id) }
                val showBar = (open != null && !inCart) || inCart || listForm || (parts.isNotEmpty() && open == null)
                if (showBar) Surface(shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (inCart || listForm) {
                            Row(Modifier.fillMaxWidth()) {
                                Text(t("Доставка", "Жеткирүү"), modifier = Modifier.weight(1f))
                                Text("$fee ${t("сом", "сом")}", fontWeight = FontWeight.Bold)
                            }
                            if (extraStops > 0) Text(t("Курьер заедет в ${parts.size} заведения(й), на каждое следующее +$EXTRA_VENUE_FEE_SOM сом", "Курьер ${parts.size} жерге кирет, ар бир кийинкиге +$EXTRA_VENUE_FEE_SOM сом"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(Modifier.fillMaxWidth()) {
                                Text(t("Время, обычно", "Убактысы, адатта"), modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(if (farKm == null) t("30–45 мин", "30–45 мүн") else t("около $minutes мин", "болжол менен $minutes мүн"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            parts.forEach { p -> p.offer?.let { offer ->
                                Row(Modifier.fillMaxWidth()) {
                                    Text((when (offer.kind) {
                                        com.example.data.model.ShopCart.Kind.COMEBACK -> t("Скидка «Мы скучали»", "«Сагындык» арзандатуусу")
                                        com.example.data.model.ShopCart.Kind.LOYALTY -> t("Скидка постоянному клиенту", "Туруктуу кардарга арзандатуу")
                                        com.example.data.model.ShopCart.Kind.PROMO -> t("Скидка по промокоду", "Промокод боюнча арзандатуу")
                                        com.example.data.model.ShopCart.Kind.COMBO -> t("Скидка за набор", "Топтом үчүн арзандатуу")
                                    }) + " ${offer.percent}%" + if (parts.size > 1) " • ${p.shop.name}" else "", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
                                    Text("−${offer.som} ${t("сом", "сом")}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                }
                            } }
                            if (goodsSom > 0) Row(Modifier.fillMaxWidth()) {
                                Text(if (listForm) t("Покупки примерно", "Сатып алуу болжол менен") else t("Блюда и товары", "Тамак жана товарлар"), modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${if (listForm) "≈ " else ""}$goodsSom ${t("сом", "сом")}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        // With dishes chosen, the next step is the cart; there everything is paid together.
                        val toCart = !inCart && !listForm && parts.isNotEmpty() && goodsSom > 0 && closedPart == null && belowMinPart == null
                        if (closedPart != null) Text(if (closedPart.closedUntil.isNullOrEmpty()) t("Закрыто: ${closedPart.shop.name} сделало перерыв", "Жабык: ${closedPart.shop.name} тыныгууда") else t("${closedPart.shop.name} закрыто, откроется в", "${closedPart.shop.name} жабык, ачылат саат") + " ${closedPart.closedUntil}", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                        else if (belowMinPart != null && belowMinPart.sum > 0) Text(t("Минимальный заказ", "Минималдуу буйрутма") + " ${belowMinPart.shop.minOrderSom} " + t("сом", "сом") + " • ${belowMinPart.shop.name}", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                        Button(
                            onClick = {
                                if (toCart) { inCart = true; return@Button }
                                if (!listForm) {
                                    val ready = parts.filter { it.sum > 0 }
                                    if (ready.isEmpty() || ready.any { com.example.data.model.ShopCart.items(it.shop, it.counts).length > com.example.data.model.ShopCart.MAX_ITEMS_TEXT }) return@Button
                                    // The farthest venue first, so the last stop is the one nearest to the customer.
                                    val ordered = ready.sortedByDescending { p -> p.shop.point?.let { com.example.data.model.Delivery.km(it, state.pickupPoint) } ?: 0.0 }
                                    val first = ordered.first()
                                    val more = ordered.drop(1).map { p ->
                                        FoodPart(p.shop.id, p.shop.label, com.example.data.model.ShopCart.items(p.shop, p.counts), p.sum - (p.offer?.som ?: 0), p.shop.point)
                                    }
                                    viewModel.requestFoodOrder(first.shop.kind, com.example.data.model.ShopCart.items(first.shop, first.counts), first.shop.label, goodsSom, "", shopId = first.shop.id, shopPoint = first.shop.point, more = more)
                                } else {
                                    if (lines.isEmpty()) { itemsError = true; return@Button }
                                    viewModel.requestFoodOrder(kind.id, cartText(lines), shop, goodsSom, note)
                                }
                                onDismiss()
                            },
                            enabled = toCart || (inCart || listForm) && FOOD_ORDERS_ON && closedPart == null && belowMinPart == null && (listForm || (!demo && goodsSom > 0 && parts.all { com.example.data.model.ShopCart.items(it.shop, it.counts).length <= com.example.data.model.ShopCart.MAX_ITEMS_TEXT })),
                            colors = ButtonDefaults.buttonColors(containerColor = com.example.ui.theme.UberGreen, contentColor = Color.White),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().height(54.dp).testTag("food_order_button")
                        ) {
                            val total = fee + goodsSom
                            val inBasket = parts.sumOf { p -> p.counts.values.sum() }
                            Text(
                                when {
                                    toCart -> t("Корзина: $inBasket • $goodsSom сом", "Себет: $inBasket • $goodsSom сом")
                                    !inCart && !listForm -> t("Выберите блюда", "Тамак тандаңыз")
                                    !FOOD_ORDERS_ON -> t("Скоро: подключаем оплату", "Жакында: төлөм кошулууда")
                                    listForm -> t("Заказать доставку • $fee сом", "Жеткирүүгө буйрутма • $fee сом")
                                    demo -> t("Это пример, заказать нельзя", "Бул мисал, буйрутма берүүгө болбойт")
                                    goodsSom == 0 -> t("Выберите блюда", "Тамак тандаңыз")
                                    else -> t("Заказать • $total сом", "Буйрутма • $total сом")
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
    }
}

/** Place for a partner offer on the food page; the format is chosen later. */
@Composable
private fun FoodAdSlot() {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().height(64.dp).testTag("food_ad_slot")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(if (com.example.data.model.DemoExamples.ON) t("Пример: кафе «Ала-Тоо» — скидка 10% по четвергам", "Мисал: «Ала-Тоо» кафеси — бейшемби күнү 10% арзандатуу") else t("Здесь будет предложение партнёра", "Бул жерде өнөктөштүн сунушу болот"), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}
