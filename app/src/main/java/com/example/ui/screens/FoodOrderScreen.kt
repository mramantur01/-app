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
import com.example.ui.KgTaxiUiState
import com.example.ui.KgTaxiViewModel
import com.example.ui.theme.KgInk
import com.example.ui.theme.KgTurquoise

private const val PLACES_SHOWN = 30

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
    val counts = remember(openId) { mutableStateMapOf<Int, Int>() }
    var promo by remember(openId) { mutableStateOf("") }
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

    // A page under the app header (logo, language, profile), not a window over it.
    androidx.activity.compose.BackHandler(onBack = back)
    Surface(modifier = modifier.fillMaxSize().testTag("food_screen"), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = back) { Icon(Icons.Default.ArrowBack, contentDescription = t("Назад", "Артка")) }
                    Text(if (inCart && open != null) t("Корзина", "Себет") else open?.name ?: t("Еда и продукты", "Тамак жана азык-түлүк"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
                // Outside the scrolling part, so a finger moves the map and not the page.
                if (open == null && !listForm && view == PlacesView.MAP) PlacesMap(shown, state.pickupPoint, choosePlace)
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (open != null) {
                        if (inCart) {
                            Text(open.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            open.menu.forEachIndexed { i, item -> if ((counts[i] ?: 0) > 0) MenuRow(item.name, item.priceSom, item.left, counts[i] ?: 0, item.desc, item.tags, item.photo) { counts[i] = it } }
                            if (com.example.data.model.ShopCart.totalSom(open, counts) == 0) Text(t("В корзине пока пусто", "Себет азырынча бош"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (open.promos.isNotEmpty()) {
                                OutlinedTextField(
                                    value = promo,
                                    onValueChange = { promo = it.filter { c -> c.isLetterOrDigit() }.take(12).uppercase() },
                                    label = { Text(t("Промокод", "Промокод")) },
                                    supportingText = if (promo.isBlank()) null else ({
                                        Text(if (com.example.data.model.ShopCart.promoOk(open, promo, System.currentTimeMillis())) t("Код принят", "Код кабыл алынды") else t("Код не подходит", "Код туура келбейт"))
                                    }),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("promo_code")
                                )
                            }
                            Text(t("Куда доставить", "Кайда жеткирүү"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(state.pickupAddress.ifBlank { t("Определяем адрес…", "Дарек аныкталууда…") }, fontWeight = FontWeight.SemiBold)
                            PaymentRow()
                        } else {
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
                val cartSom = if (open != null) com.example.data.model.ShopCart.totalSom(open, counts) else goods.toIntOrNull() ?: 0
                val history by remember(open?.id) {
                    if (open != null && viewModel.currentUid().isNotBlank()) com.example.data.firebase.ShopRepository(context).observeHistory(open.id, viewModel.currentUid())
                    else kotlinx.coroutines.flow.flowOf(0 to 0L)
                }.collectAsState(0 to 0L)
                val offer = open?.let { com.example.data.model.ShopCart.best(it, counts, history.first, history.second, System.currentTimeMillis(), promo) }
                val closedUntil = open?.let {
                    val cal = java.util.Calendar.getInstance()
                    val weekend = cal.get(java.util.Calendar.DAY_OF_WEEK).let { d -> d == java.util.Calendar.SATURDAY || d == java.util.Calendar.SUNDAY }
                    com.example.data.model.ShopCart.closedUntil(it, System.currentTimeMillis(), weekend, cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE))
                }
                val belowMin = open != null && open.minOrderSom > 0 && cartSom < open.minOrderSom
                val goodsSom = cartSom - (offer?.som ?: 0)
                val km = open?.point?.let { com.example.data.model.Delivery.km(it, state.pickupPoint) }
                val fee = km?.let { com.example.data.model.Delivery.feeSom(it) } ?: FOOD_DELIVERY_FEE_SOM
                val minutes = km?.let { com.example.data.model.Delivery.minutes(it) } ?: 30
                val demo = open != null && com.example.data.model.DemoExamples.isDemo(open.id)
                // The bottom bar belongs to an order: a chosen shop or the shopping list, not the catalog.
                if (open != null || listForm) Surface(shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth()) {
                            Text(t("Доставка", "Жеткирүү"), modifier = Modifier.weight(1f))
                            Text("$fee ${t("сом", "сом")}", fontWeight = FontWeight.Bold)
                        }
                        Row(Modifier.fillMaxWidth()) {
                            Text(t("Время, обычно", "Убактысы, адатта"), modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(if (km == null) t("30–45 мин", "30–45 мүн") else t("около $minutes мин", "болжол менен $minutes мүн"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (offer != null) Row(Modifier.fillMaxWidth()) {
                            Text((when (offer.kind) {
                                com.example.data.model.ShopCart.Kind.COMEBACK -> t("Скидка «Мы скучали»", "«Сагындык» арзандатуусу")
                                com.example.data.model.ShopCart.Kind.LOYALTY -> t("Скидка постоянному клиенту", "Туруктуу кардарга арзандатуу")
                                com.example.data.model.ShopCart.Kind.PROMO -> t("Скидка по промокоду", "Промокод боюнча арзандатуу")
                                com.example.data.model.ShopCart.Kind.COMBO -> t("Скидка за набор", "Топтом үчүн арзандатуу")
                            }) + " ${offer.percent}%", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
                            Text("−${offer.som} ${t("сом", "сом")}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                        if (goodsSom > 0) Row(Modifier.fillMaxWidth()) {
                            Text(t("Покупки примерно", "Сатып алуу болжол менен"), modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("≈ $goodsSom ${t("сом", "сом")}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        // With dishes chosen, the next step is the cart.
                        val toCart = open != null && !inCart && goodsSom > 0 && closedUntil == null && !belowMin
                        if (closedUntil != null) Text(if (closedUntil.isEmpty()) t("Закрыто: заведение сделало перерыв", "Жабык: заведение тыныгууда") else t("Закрыто, откроется в", "Жабык, ачылат саат") + " $closedUntil", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                        else if (belowMin && open != null && cartSom > 0) Text(t("Минимальный заказ", "Минималдуу буйрутма") + " ${open.minOrderSom} " + t("сом", "сом"), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                        Button(
                            onClick = {
                                if (toCart) { inCart = true; return@Button }
                                if (open != null) {
                                    val list = com.example.data.model.ShopCart.items(open, counts)
                                    if (list.isEmpty() || list.length > com.example.data.model.ShopCart.MAX_ITEMS_TEXT) return@Button
                                    viewModel.requestFoodOrder(open.kind, list, open.label, goodsSom, "", shopId = open.id, shopPoint = open.point)
                                } else {
                                    if (lines.isEmpty()) { itemsError = true; return@Button }
                                    viewModel.requestFoodOrder(kind.id, cartText(lines), shop, goodsSom, note)
                                }
                                onDismiss()
                            },
                            enabled = toCart || FOOD_ORDERS_ON && closedUntil == null && !belowMin && (open == null || (!demo && goodsSom > 0 && com.example.data.model.ShopCart.items(open, counts).length <= com.example.data.model.ShopCart.MAX_ITEMS_TEXT)),
                            colors = ButtonDefaults.buttonColors(containerColor = com.example.ui.theme.UberGreen, contentColor = Color.White),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().height(54.dp).testTag("food_order_button")
                        ) {
                            val total = fee + goodsSom
                            Text(
                                when {
                                    toCart -> t("Открыть корзину • $goodsSom сом", "Себетти ачуу • $goodsSom сом")
                                    !FOOD_ORDERS_ON -> t("Скоро: подключаем оплату", "Жакында: төлөм кошулууда")
                                    open == null -> t("Заказать доставку • $fee сом", "Жеткирүүгө буйрутма • $fee сом")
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
