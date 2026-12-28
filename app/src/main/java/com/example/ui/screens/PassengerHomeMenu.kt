package com.example.ui.screens

import com.example.i18n.t
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.firebase.RideStatus
import com.example.data.model.KgGeoCatalog
import com.example.data.model.ServiceType
import com.example.ui.KgTaxiUiState
import com.example.ui.KgTaxiViewModel
import com.example.ui.theme.KgTurquoise

/**
 * Passenger home: greeting, "Куда едем?", service tiles and recent addresses.
 * Choosing anything opens the order screen (map, addresses, tariff cards, order button).
 */
@Composable
fun PassengerHomeMenu(
    state: KgTaxiUiState,
    viewModel: KgTaxiViewModel,
    onOpenMyRides: () -> Unit,
    onRequestGps: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    // Ask for the location once when the home opens (silent if already allowed).
    androidx.compose.runtime.LaunchedEffect(Unit) { onRequestGps() }
    val firstName = state.profile.displayName.takeIf { com.example.data.local.isOwnName(it) }?.substringBefore(' ')
    val hour = remember { java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) }
    val greeting = when (hour) {
        in 5..11 -> com.example.i18n.t("Доброе утро", "Кутман таң")
        in 12..17 -> com.example.i18n.t("Добрый день", "Кутман күн")
        in 18..22 -> com.example.i18n.t("Добрый вечер", "Кутман кеч")
        else -> com.example.i18n.t("Доброй ночи", "Бейпил түн")
    }
    // Cheapest seat from this city to another one, with the owner's prices.
    val cheapestSeat = remember(state.selectedCity.name, state.appConfig) {
        KgGeoCatalog.intercityRoutes
            .filter { it.fromCity.equals(state.selectedCity.name, ignoreCase = true) || it.toCity.equals(state.selectedCity.name, ignoreCase = true) }
            .ifEmpty { KgGeoCatalog.intercityRoutes }
            .minOfOrNull { state.pricedRoute(it).seatPriceSom }
    }
    val econom = KgGeoCatalog.taxiTariffs.firstOrNull { it.id == "econom" }?.let { state.priced(it) }
    // Recent destinations from real orders, without repeats.
    val recent = remember(state.passengerRides) {
        state.passengerRides.filter { it.status == RideStatus.COMPLETED || it.status == RideStatus.CANCELLED }
            .distinctBy { it.dropoffAddress }
            .take(4)
    }

    // A section lights up while I have an order in it: turquoise while it waits, red once a driver took it.
    val homeContext = androidx.compose.ui.platform.LocalContext.current
    val seatTrips by remember(state.signedInUid) {
        state.signedInUid?.let { com.example.data.firebase.IntercityRepository(homeContext).observeMyBookedTrips(it) } ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsState(initial = emptyList<com.example.data.firebase.IntercityTrip>())
    val seatTrip = seatTrips.firstOrNull { it.status == com.example.data.firebase.IntercityTrip.OPEN && it.departureMillis > System.currentTimeMillis() }
    val bookedRide = state.passengerPreorders.firstOrNull { it.serviceType == ServiceType.INTERCITY.name && it.status == RideStatus.BOOKED }
    val searchingPre = state.passengerPreorders.any { it.status == RideStatus.SEARCHING && !it.isExpired }
    val takenPre = state.passengerPreorders.any { it.status == RideStatus.BOOKED && it.serviceType != ServiceType.INTERCITY.name }
    val foodRide = state.passengerRides.firstOrNull { it.serviceType == ServiceType.FOOD.name && (it.status in RideStatus.ACTIVE || it.status == RideStatus.BOOKED) }

    // One car order at a time: its tile opens that order, nothing else.
    val myOrder = state.passengerPreorders.firstOrNull { !it.isExpired }
    var showMyOrder by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (showMyOrder && myOrder != null) MyOrderPage(myOrder, onDismiss = { showMyOrder = false }, onCancel = viewModel::cancelPreorder, onEdit = viewModel::editPreorder)

    var showMyRides by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (showMyRides) {
        MyRidesSheet(state = state, viewModel = viewModel, recent = recent, onDismiss = { showMyRides = false })
    }
    var showIntercity by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var intercityTab by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(0) }
    if (showIntercity) {
        IntercityTripsScreen(
            state = state,
            onDismiss = { showIntercity = false; intercityTab = 0 },
            startTab = intercityTab,
            onCancelOrder = viewModel::cancelPreorder,
            onEditOrder = viewModel::editPreorder,
            onOrderCar = { route -> showIntercity = false; route?.let(viewModel::selectIntercityRoute); viewModel.openPassengerOrder(ServiceType.INTERCITY) }
        )
    }
    var showFood by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (showFood) {
        FoodOrderScreen(state = state, viewModel = viewModel, onDismiss = { showFood = false }, modifier = modifier)
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            if (firstName != null) "$greeting, $firstName" else greeting,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )

        var locateTaps by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
        var mapStart by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<com.example.data.model.GeoPoint?>(null) }
        mapStart?.let { start ->
            com.example.ui.components.MapPointPickerDialog(
                title = t("Куда едем?", "Кайда барабыз?"),
                note = t("Едем сюда", "Ушул жерге барабыз"),
                start = start,
                pinColor = com.example.ui.theme.UberRed,
                onPicked = { p -> mapStart = null; viewModel.openPassengerOrder(ServiceType.TAXI); viewModel.setDestinationFromMap(p) },
                onDismiss = { mapStart = null }
            )
        }
        var fillHome by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Boolean?>(null) }
        fillHome?.let { home -> SavedAddressDialog(home, state, viewModel) { fillHome = null } }
        // Compact map with "where I am" right under the greeting.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .clip(RoundedCornerShape(18.dp))
                .testTag("home_location_map")
        ) {
            if (!state.offlineMode) {
                val me = state.pickupPoint
                val myZoom = if (locateTaps == 0) 15.5 else com.example.ui.components.locateZoom(locateTaps)
                com.example.ui.components.OsmMapLayer(
                    center = me,
                    centerKey = "${me.lat},${me.lng}",
                    pins = buildList {
                        state.nearbyDrivers.forEach { d ->
                            add(com.example.ui.components.OsmPin(d.point, "", 0xFF3B82F6.toInt(), "KG Taxi", small = true))
                        }
                        add(com.example.ui.components.OsmPin(me, t("Я", "Мен"), 0xFF0097A7.toInt(), state.pickupAddress))
                    },
                    route = emptyList(),
                    routeColor = 0xFF0097A7.toInt(),
                    darkTheme = com.example.ui.theme.isAppDark(),
                    fitTo = emptyList(),
                    onTap = { mapStart = it },
                    zoom = myZoom,
                    recenterTick = locateTaps,
                    recenterTo = me,
                    recenterZoom = myZoom,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(Modifier.fillMaxSize().background(tealLight), contentAlignment = Alignment.Center) {
                    Text(t("Нет интернета — карта недоступна", "Интернет жок — карта жеткиликсиз"), color = ink)
                }
            }
            // Address of the current place and "my location" button.
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = paper,
                shadowElevation = 4.dp,
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp).fillMaxWidth(0.78f)
            ) {
                Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.MyLocation, contentDescription = null, tint = KgTurquoise, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(state.pickupAddress, style = MaterialTheme.typography.bodySmall, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            SmallFloatingActionButton(
                onClick = { locateTaps++; onRequestGps() },
                containerColor = KgTurquoise,
                contentColor = Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp).testTag("home_locate_me")
            ) { Icon(Icons.Default.GpsFixed, contentDescription = t("Моё местоположение", "Менин турган жерим")) }
        }

        // Search: opens the order screen.
        Surface(
            onClick = { viewModel.openPassengerOrder(ServiceType.TAXI) },
            shape = RoundedCornerShape(16.dp),
            color = paper,
            border = androidx.compose.foundation.BorderStroke(2.dp, KgTurquoise),
            modifier = Modifier.fillMaxWidth().testTag("home_search")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.Search, contentDescription = null, tint = KgTurquoise)
                Text(com.example.i18n.t("Куда едем?", "Кайда барабыз?"), style = MaterialTheme.typography.titleMedium, color = ink)
            }
        }

        // Home and work in one tap (set in the profile).
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            QuickPlaceChip(
                icon = Icons.Default.Home,
                title = t("Домой", "Үйгө"),
                address = state.profile.homeAddress,
                tag = "home_quick_home",
                modifier = Modifier.weight(1f)
            ) {
                if (state.profile.homeAddress.isBlank()) fillHome = true else viewModel.goToSavedAddress(t("Дом", "Үй"), state.profile.homeAddress, home = true)
            }
            QuickPlaceChip(
                icon = Icons.Default.Work,
                title = t("На работу", "Жумушка"),
                address = state.profile.workAddress,
                tag = "home_quick_work",
                modifier = Modifier.weight(1f)
            ) {
                if (state.profile.workAddress.isBlank()) fillHome = false else viewModel.goToSavedAddress(t("Работа", "Жумуш"), state.profile.workAddress, home = false)
            }
        }

        // The last trip was not rated: stars right here, one tap.
        val unrated = remember(state.passengerRides) {
            val dayAgo = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            state.passengerRides.firstOrNull {
                it.status == RideStatus.COMPLETED && it.driverRating == null && it.driverId != null && it.createdAtMillis >= dayAgo
            }
        }
        if (unrated != null && !viewModel.isQuickRated(unrated.id)) {
            var rated by remember(unrated.id) { mutableStateOf(0) }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = tealBg,
                border = androidx.compose.foundation.BorderStroke(1.dp, tealLight),
                modifier = Modifier.fillMaxWidth().testTag("home_quick_rate")
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(
                        if (rated > 0) t("Спасибо за оценку!", "Бааңыз үчүн рахмат!") else t("Оцените поездку: ${unrated.driverName.orEmpty()}", "Сапарды баалаңыз: ${unrated.driverName.orEmpty()}"),
                        fontWeight = FontWeight.Bold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(unrated.dropoffAddress, style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row {
                        (1..5).forEach { star ->
                            IconButton(
                                onClick = { if (rated == 0) { rated = star; viewModel.quickRateRide(unrated.id, star) } },
                                modifier = Modifier.testTag("home_quick_rate_$star")
                            ) {
                                Icon(
                                    Icons.Default.Star,
                                    contentDescription = "$star",
                                    tint = if (star <= rated) Color(0xFFFFB300) else ink.copy(alpha = 0.25f),
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Pre-orders waiting for departure.
        if (state.passengerPreorders.isNotEmpty()) {
            Text(com.example.i18n.t("Ваши заказы", "Сиздин буйрутмаларыңыз"), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            state.passengerPreorders.forEach { r ->
                RecentRow(
                    icon = Icons.Default.Event,
                    title = "${r.city} → ${r.dropoffAddress}",
                    subtitle = (r.scheduledAtMillis?.let { com.example.util.formatDeparture(it) } ?: "") +
                        if (r.status == RideStatus.BOOKED) t(" • забронировано, водитель найден", " • брондолду, айдоочу табылды") else t(" • ищем водителя", " • айдоочу изделүүдө"),
                    onClick = {
                        // An intercity order opens with its details and offers; a city one on the taxi page.
                        if (r.serviceType == "INTERCITY") { intercityTab = 1; showIntercity = true } else viewModel.openPassengerOrder(ServiceType.TAXI)
                    }
                )
            }
        }

        // One tap to order the last trip again.
        val lastRide = remember(state.passengerRides) {
            state.passengerRides.firstOrNull { it.status == RideStatus.COMPLETED && it.serviceType == ServiceType.TAXI.name }
        }
        if (lastRide != null) {
            Surface(
                onClick = { viewModel.repeatRide(lastRide) },
                shape = RoundedCornerShape(12.dp),
                color = tealLight,
                modifier = Modifier.fillMaxWidth().testTag("home_repeat_last_ride")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Replay, contentDescription = null, tint = KgTurquoise, modifier = Modifier.size(15.dp))
                    Text(
                        t("Повторить: ${lastRide.dropoffAddress}", "Кайталоо: ${lastRide.dropoffAddress}"),
                        modifier = Modifier.weight(1f),
                        fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(t("${lastRide.priceSom} сом", "${lastRide.priceSom} сом"), fontSize = 11.sp, color = ink.copy(alpha = 0.7f))
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = KgTurquoise, modifier = Modifier.size(15.dp))
                }
            }
        }

        // Service tiles 2×2.
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HomeTile(
                icon = Icons.Default.DirectionsCar,
                title = t("Такси", "Такси"),
                subtitle = econom?.let { com.example.i18n.t("от ${it.baseSom} сом", "${it.baseSom} сомдон") } ?: com.example.i18n.t("по городу", "шаар ичинде"),
                highlighted = true,
                tag = "home_tile_taxi",
                modifier = Modifier.weight(1f)
            ) { viewModel.openPassengerOrder(ServiceType.TAXI) }
            HomeTile(
                icon = Icons.Default.Restaurant,
                title = com.example.i18n.t("Еда", "Тамак-аш"),
                subtitle = if (foodRide == null) com.example.i18n.t("кафе, продукты", "кафе, азык-түлүк") else if (foodRide.status == RideStatus.SEARCHING) t("ждём ответа кафе", "кафенин жообун күтөбүз") else t("заказ принят", "буйрутма кабыл алынды"),
                highlighted = foodRide != null,
                taken = foodRide != null && foodRide.status != RideStatus.SEARCHING,
                tag = "home_tile_food",
                modifier = Modifier.weight(1f),
                onClick = { showFood = true }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HomeTile(
                icon = Icons.Default.Event,
                title = com.example.i18n.t("Предзаказ", "Алдын ала заказ"),
                subtitle = if (takenPre) t("водитель найден", "айдоочу табылды") else if (searchingPre) t("ищем водителя", "айдоочуну издеп жатабыз") else com.example.i18n.t("межгород на завтра", "эртеңки шаар аралык"),
                highlighted = searchingPre || takenPre,
                taken = takenPre && !searchingPre,
                tag = "home_tile_preorder",
                modifier = Modifier.weight(1f)
            ) { if (myOrder != null) showMyOrder = true else viewModel.openPassengerPreorder() }
            HomeTile(
                icon = Icons.Default.Route,
                title = com.example.i18n.t("Межгород", "Шаар аралык"),
                subtitle = (if (bookedRide != null) "${bookedRide.city} → ${bookedRide.dropoffAddress}, ${bookedRide.scheduledAtMillis?.let { com.example.util.formatDeparture(it) }.orEmpty()}"
                    else seatTrip?.let { "${it.fromCity} → ${it.toCity}, ${com.example.util.formatDeparture(it.departureMillis)}" })
                    ?: cheapestSeat?.let { t("от $it сом за место", "орун $it сомдон") } ?: com.example.i18n.t("места и машины", "орундар жана унаалар"),
                highlighted = bookedRide != null || seatTrip != null,
                taken = bookedRide != null || seatTrip != null,
                tag = "home_tile_intercity",
                modifier = Modifier.weight(1f)
            ) { if (myOrder != null && myOrder.serviceType == ServiceType.INTERCITY.name) showMyOrder = true else if (seatTrip != null) { intercityTab = 1; showIntercity = true } else showIntercity = true }
        }
        // "Мои поездки" moved from the tiles to a row under them.
        RecentRow(
            icon = Icons.Default.History,
            title = com.example.i18n.t("Мои поездки", "Менин сапарларым"),
            subtitle = if (state.passengerRides.isEmpty()) com.example.i18n.t("пока пусто", "азырынча бош") else com.example.i18n.t("история и повтор заказа", "тарых жана кайра заказ кылуу"),
            onClick = { showMyRides = true }
        )

        // AI guide: stories about places of Kyrgyzstan (moved here from the intercity screen).
        if (com.example.FeatureFlags.AI_TOUR_GUIDE) {
            com.example.ui.components.AiTourGuideCard(
                language = state.language,
                currentTopic = state.tourGuideTopic,
                storyText = state.tourGuideText,
                isLoading = state.tourGuideLoading,
                onRequestStory = viewModel::requestAiTourGuide
            )
        }

        // Safety, become a driver, support.
        InfoCardFrame(Icons.Default.Map, com.example.i18n.t("Регионы и города", "Аймактар жана шаарлар"), collapseKey = "regions_expanded_v1") {
            com.example.ui.components.RegionsBrowser(state.selectedCity.name)
        }
        SafetyCard()
        BecomeDriverCard(
            isDriver = state.isAdmin || com.example.data.model.AppRole.DRIVER in state.allowedRoles,
            status = state.registration?.driverStatus,
            onStart = viewModel::openDriverApplication,
            onOpenDriverMode = { viewModel.setRole(com.example.data.model.AppRole.DRIVER) }
        )
        SupportCard(sending = state.supportSending, onSend = { text -> viewModel.sendSupportMessage(text, null) })
        viewModel.myInviteCode()?.let { code -> InviteFriendCard(code = code, percent = state.appConfig.referralPercent) }
        HomeAdSlots()

    }
}

/** Places for advertising at the bottom of the home page; the format is chosen later. */
@Composable
private fun HomeAdSlots() {
    Text(com.example.i18n.t("Партнёры", "Өнөктөштөр"), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("home_ad_slots")) {
        repeat(2) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.Transparent,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.weight(1f).height(84.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(com.example.i18n.t("Место для рекламы", "Жарнама орду"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun HomeTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    highlighted: Boolean,
    tag: String,
    modifier: Modifier = Modifier,
    /** A driver took the order: red instead of turquoise. */
    taken: Boolean = false,
    onClick: () -> Unit
) {
    val fill = if (taken) Color(0xFFB3261E) else KgTurquoise
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (highlighted) fill else paper,
        // A white card with a turquoise edge: every section is seen as clearly as «Такси».
        border = if (highlighted) null else androidx.compose.foundation.BorderStroke(1.5.dp, KgTurquoise.copy(alpha = 0.55f)),
        shadowElevation = 2.dp,
        modifier = modifier.heightIn(min = 108.dp).testTag(tag)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, contentDescription = null, tint = if (highlighted) Color.White else KgTurquoise, modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(4.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = if (highlighted) Color.White else ink)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = if (highlighted) Color.White.copy(alpha = 0.9f) else ink.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun QuickPlaceChip(icon: ImageVector, title: String, address: String, tag: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = paper,
        border = androidx.compose.foundation.BorderStroke(1.dp, tealLight),
        modifier = modifier.testTag(tag)
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, contentDescription = null, tint = KgTurquoise, modifier = Modifier.size(18.dp))
            Column {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(
                    address.ifBlank { t("указать адрес", "даректи көрсөтүү") },
                    style = MaterialTheme.typography.labelSmall, color = ink.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun RecentRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(14.dp), color = tealBg, border = androidx.compose.foundation.BorderStroke(1.dp, tealLight), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(shape = RoundedCornerShape(9.dp), color = tealLight, modifier = Modifier.size(30.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, tint = KgTurquoise, modifier = Modifier.size(17.dp)) }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = ink.copy(alpha = 0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = ink.copy(alpha = 0.4f))
        }
    }
}


/** "Мои поездки": saved places, recent addresses and the history of orders with repeat and complaint. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MyRidesSheet(
    state: KgTaxiUiState,
    viewModel: KgTaxiViewModel,
    recent: List<com.example.data.firebase.SharedRide>,
    onDismiss: () -> Unit
) {
    var complainRide by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<com.example.data.firebase.SharedRide?>(null) }
    var openRide by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<com.example.data.firebase.SharedRide?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = paper) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .testTag("my_rides_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(com.example.i18n.t("Мои поездки", "Менин сапарларым"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = ink)

            Text(com.example.i18n.t("Недавние адреса", "Акыркы даректер"), fontWeight = FontWeight.Bold, color = ink)
            RecentRow(
                icon = Icons.Default.Home,
                title = com.example.i18n.t("Дом", "Үй"),
                subtitle = state.profile.homeAddress.ifBlank { t("Укажите адрес в профиле", "Даректи профилден көрсөтүңүз") },
                onClick = { onDismiss(); viewModel.goToSavedAddress(t("Дом", "Үй"), state.profile.homeAddress, home = true) }
            )
            RecentRow(
                icon = Icons.Default.Work,
                title = com.example.i18n.t("Работа", "Жумуш"),
                subtitle = state.profile.workAddress.ifBlank { t("Укажите адрес в профиле", "Даректи профилден көрсөтүңүз") },
                onClick = { onDismiss(); viewModel.goToSavedAddress(t("Работа", "Жумуш"), state.profile.workAddress, home = false) }
            )
            recent.forEach { r ->
                RecentRow(
                    icon = Icons.Default.Schedule,
                    title = r.dropoffAddress,
                    subtitle = t("из: ${r.pickupAddress}", "кайдан: ${r.pickupAddress}"),
                    onClick = { onDismiss(); viewModel.goToRecentDestination(r) }
                )
            }

            Text(com.example.i18n.t("История заказов", "Заказдар тарыхы"), fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.padding(top = 6.dp))
            if (state.passengerRides.isEmpty()) {
                Text(com.example.i18n.t("Здесь появятся ваши заказы.", "Бул жерде заказдарыңыз пайда болот."), color = ink.copy(alpha = 0.6f))
            }
            com.example.data.model.DemoExamples.rides(state.passengerRides).take(30).forEach { r ->
                val real = !com.example.data.model.DemoExamples.isDemo(r.id)
                val repeat = { onDismiss(); viewModel.repeatRide(r) }
                RideHistoryRow(ride = r, onRepeat = repeat, onComplain = { complainRide = r }, onOpen = { openRide = r })
                if (openRide?.id == r.id) PassengerRideDetails(r, repeat.takeIf { real }, { complainRide = r }.takeIf { real }, marks = r.driverId?.takeIf { real && r.status == com.example.data.firebase.RideStatus.COMPLETED }?.let { id ->
                    { com.example.ui.components.DriverMarkChips(id, r.driverName.orEmpty(), state.favoriteDrivers, state.blockedDrivers, viewModel::toggleFavoriteDriver, viewModel::toggleBlockedDriver) }
                }, onReverse = ({ onDismiss(); viewModel.repeatRideReversed(r) }).takeIf { real }) { openRide = null }
            }
        }
    }
    complainRide?.let { ride ->
        var text by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
        var reason by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { complainRide = null },
            title = { Text(t("Жалоба на поездку", "Сапар боюнча даттануу")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${ride.pickupAddress} → ${ride.dropoffAddress}", style = MaterialTheme.typography.bodySmall)
                    Text(t("Что не так?", "Эмне туура эмес?"), style = MaterialTheme.typography.labelMedium)
                    Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(t("Цена выше обычной", "Баа кадимкиден жогору"), t("Водитель", "Айдоочу"), t("Машина", "Унаа"), t("Маршрут", "Маршрут"), t("Забыл вещи", "Буюмумду унутуп калдым"), t("Безопасность", "Коопсуздук")).forEach { r ->
                            FilterChip(selected = reason == r, onClick = { reason = r }, label = { Text(r) })
                        }
                    }
                    OutlinedTextField(value = text, onValueChange = { text = it.take(1000) }, label = { Text(t("Что случилось?", "Эмне болду?")) }, minLines = 3, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.sendSupportMessage(listOfNotNull(reason?.let { "[$it]" }, text.trim().ifBlank { null }).joinToString(" "), ride.id); complainRide = null }, enabled = reason != null || text.isNotBlank()) { Text(com.example.i18n.t("Отправить", "Жөнөтүү")) }
            },
            dismissButton = { TextButton(onClick = { complainRide = null }) { Text(com.example.i18n.t("Отмена", "Жокко чыгаруу")) } }
        )
    }
}

@Composable
private fun RideHistoryRow(ride: com.example.data.firebase.SharedRide, onRepeat: () -> Unit, onComplain: () -> Unit, onOpen: () -> Unit) {
    val date = androidx.compose.runtime.remember(ride.createdAtMillis) {
        if (ride.createdAtMillis > 0) java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.US).format(java.util.Date(ride.createdAtMillis)) else ""
    }
    val status = when (ride.status) {
        RideStatus.COMPLETED -> t("Выполнен", "Аткарылды")
        RideStatus.CANCELLED -> t("Отменён", "Жокко чыгарылды")
        RideStatus.BOOKED -> t("Предзаказ принят", "Алдын ала буйрутма кабыл алынды")
        RideStatus.SEARCHING -> if (ride.isExpired) t("Время прошло", "Убакыты өттү") else t("Ищем водителя", "Айдоочу изделүүдө")
        else -> t("В пути", "Жолдо")
    }
    Surface(onClick = onOpen, shape = RoundedCornerShape(14.dp), color = tealBg, border = androidx.compose.foundation.BorderStroke(1.dp, tealLight), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row {
                Text(date, style = MaterialTheme.typography.labelMedium, color = ink.copy(alpha = 0.6f), modifier = Modifier.weight(1f))
                Text("${ride.priceSom} ${t("сом", "сом")}", fontWeight = FontWeight.Bold, color = ink)
            }
            Text("${ride.pickupAddress} → ${ride.dropoffAddress}", color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(status, ride.driverName?.takeIf { it.isNotBlank() }, ride.driverCar?.takeIf { it.isNotBlank() }).joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = if (ride.status == RideStatus.CANCELLED) Color(0xFFC62828) else KgTurquoise
            )
            // A sample row has no buttons: there is nothing to repeat or complain about.
            if (!com.example.data.model.DemoExamples.isDemo(ride.id)) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onRepeat, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(com.example.i18n.t("Повторить", "Кайталоо"))
                }
                if (ride.status == RideStatus.COMPLETED || ride.status == RideStatus.CANCELLED) {
                    TextButton(onClick = onComplain, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Default.ReportProblem, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(com.example.i18n.t("Пожаловаться", "Арыздануу"))
                    }
                }
            }
        }
    }
}


/**
 * Card with a title. With [collapseKey] it gets an arrow in the corner to hide / show the content;
 * the choice is remembered on the phone.
 */
@Composable
private fun InfoCardFrame(
    icon: ImageVector,
    title: String,
    collapseKey: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("home_ui", android.content.Context.MODE_PRIVATE) }
    var expanded by remember(collapseKey) { mutableStateOf(collapseKey == null) } // optional cards start hidden every time
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = tealBg,
        border = androidx.compose.foundation.BorderStroke(1.dp, tealLight),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = null, tint = KgTurquoise, modifier = Modifier.size(22.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.weight(1f))
                if (collapseKey != null) {
                    IconButton(
                        onClick = {
                            expanded = !expanded
                            prefs.edit().putBoolean(collapseKey, expanded).apply()
                        },
                        modifier = Modifier.size(36.dp).testTag("toggle_$collapseKey")
                    ) {
                        Icon(
                            if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (expanded) t("Свернуть", "Жыйноо") else t("Развернуть", "Жайып көрсөтүү"),
                            tint = KgTurquoise
                        )
                    }
                }
            }
            if (expanded) content()
        }
    }
}

@Composable
private fun InfoLine(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, contentDescription = null, tint = KgTurquoise, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = ink)
    }
}

/** What keeps a ride safe, plus a quick call to 112. */
@Composable
private fun SafetyCard() {
    val context = androidx.compose.ui.platform.LocalContext.current
    InfoCardFrame(Icons.Default.Shield, com.example.i18n.t("Безопасность", "Коопсуздук"), collapseKey = "safety_expanded") {
        InfoLine(Icons.Default.VerifiedUser, com.example.i18n.t("Водители проверены: паспорт, права и фото авто", "Айдоочулар текшерилген: паспорт, күбөлүк жана унаанын сүрөтү"))
        InfoLine(Icons.Default.Share, com.example.i18n.t("В поездке — «Поделиться» маршрутом с близкими", "Сапарда маршрутту жакындарыңыз менен «Бөлүшүңүз»"))
        InfoLine(Icons.Default.Pin, com.example.i18n.t("PIN-код помогает пассажиру и водителю убедиться, что они нашли друг друга", "PIN-код жүргүнчү менен айдоочуга бири-бирин туура тапканын текшерүүгө жардам берет"))
        InfoLine(Icons.Default.Sos, com.example.i18n.t("Кнопка SOS в поездке отправляет тревогу диспетчеру", "Сапардагы SOS баскычы диспетчерге кабар жөнөтөт"))
        OutlinedButton(
            onClick = {
                runCatching {
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:112")))
                }
            },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC62828)),
            modifier = Modifier.fillMaxWidth().testTag("home_call_112")
        ) {
            Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(com.example.i18n.t("Экстренный вызов 112", "Шашылыш чалуу 112"))
        }
    }
}

/** Invitation to drive with KG Taxi (hidden for drivers and the owner). */
@Composable
private fun BecomeDriverCard(isDriver: Boolean, status: String?, onStart: () -> Unit, onOpenDriverMode: () -> Unit) {
    InfoCardFrame(Icons.Default.DirectionsCar, com.example.i18n.t(if (isDriver) "Водителю" else "Стать водителем или курьером", if (isDriver) "Айдоочуга" else "Айдоочу же курьер болуу"), collapseKey = "driver_invite_expanded") {
        if (isDriver) {
            Text(
                com.example.i18n.t("Вы водитель KG Taxi. Для работы есть отдельное приложение «KG Driver».", "Сиз KG Taxi айдоочусусуз. Иштөө үчүн өзүнчө «KG Driver» тиркемеси бар."),
                style = MaterialTheme.typography.bodyMedium,
                color = ink
            )
            Button(
                onClick = onOpenDriverMode,
                colors = ButtonDefaults.buttonColors(containerColor = KgTurquoise, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().testTag("home_driver_mode")
            ) { Text(com.example.i18n.t("Открыть KG Driver", "KG Driver ачуу")) }
            return@InfoCardFrame
        }
        Text(
            when (status) {
                "pending" -> com.example.i18n.t("Ваша заявка на проверке. Мы сообщим, когда откроется экран водителя.", "Арызыңыз текшерилүүдө. Айдоочу экраны ачылганда кабарлайбыз.")
                "rejected" -> com.example.i18n.t("Заявка отклонена. Можно исправить данные и подать снова.", "Арыз четке кагылды. Маалыматты оңдоп, кайра тапшырсаңыз болот.")
                else -> com.example.i18n.t("Водитель: паспорт, права и фото машины. Курьер: доставляет еду и продукты, нужен только паспорт.", "Айдоочу: паспорт, күбөлүк жана унаанын сүрөтү. Курьер: тамак-аш жеткирет, паспорт гана керек.")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = ink
        )
        Button(
            onClick = onStart,
            colors = ButtonDefaults.buttonColors(containerColor = KgTurquoise, contentColor = Color.White),
            modifier = Modifier.fillMaxWidth().testTag("home_become_driver")
        ) {
            Text(
                when (status) {
                    "pending" -> com.example.i18n.t("Статус заявки", "Арыздын абалы")
                    "rejected" -> com.example.i18n.t("Подать заново", "Кайра тапшыруу")
                    else -> t("Начать", "Баштоо")
                }
            )
        }
    }
}

/** Message to support right from the home screen. */
@Composable
private fun SupportCard(sending: Boolean, onSend: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    InfoCardFrame(Icons.Default.SupportAgent, com.example.i18n.t("Поддержка", "Колдоо кызматы"), collapseKey = "support_expanded") {
        Text(
            com.example.i18n.t("Есть вопрос или что-то пошло не так? Напишите нам: поможем с поездкой, оплатой или забытыми вещами. Ответим в ближайшее время.", "Сурооңуз барбы же бир нерсе туура эмес болдубу? Бизге жазыңыз: сапар, төлөм же унаада калган буюмдар боюнча жардам беребиз. Жакын арада жооп беребиз."),
            style = MaterialTheme.typography.bodyMedium,
            color = ink
        )
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().testTag("home_support")) {
            Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(com.example.i18n.t("Написать нам", "Бизге жазуу"))
        }
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(com.example.i18n.t("Написать в поддержку", "Колдоо кызматына жазуу")) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(1000) },
                    label = { Text(com.example.i18n.t("Опишите вопрос", "Сурооңузду жазыңыз")) },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("home_support_text")
                )
            },
            confirmButton = {
                Button(
                    onClick = { onSend(text); text = ""; open = false },
                    enabled = text.isNotBlank() && !sending
                ) { Text(com.example.i18n.t("Отправить", "Жөнөтүү")) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(com.example.i18n.t("Отмена", "Жокко чыгаруу")) } }
        )
    }
}


/** "Пригласи друга": my code and a share button. */
@Composable
private fun InviteFriendCard(code: String, percent: Int) {
    val context = androidx.compose.ui.platform.LocalContext.current
    InfoCardFrame(Icons.Default.CardGiftcard, com.example.i18n.t("Пригласи друга", "Досуңду чакыр"), collapseKey = "invite_expanded") {
        Text(
            com.example.i18n.t("Отправьте другу свой код. Он получит скидку $percent% на первую поездку.", "Досуңузга кодуңузду жөнөтүңүз. Ал биринчи сапарга $percent% арзандатуу алат."),
            style = MaterialTheme.typography.bodyMedium,
            color = ink
        )
        Surface(shape = RoundedCornerShape(12.dp), color = paper, border = androidx.compose.foundation.BorderStroke(1.dp, KgTurquoise)) {
            Text(
                code,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = KgTurquoise,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag("invite_code")
            )
        }
        Button(
            onClick = {
                val text = t("Еду с KG Taxi. Скачай приложение: https://mramantur-site.vercel.app/ и введи мой код $code — скидка $percent% на первую поездку.", "KG Taxi менен жүрөм. Тиркемени жүктө: https://mramantur-site.vercel.app/ жана $code кодумду киргиз — биринчи сапарга $percent% арзандатуу.")
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_TEXT, text)
                }
                runCatching { context.startActivity(android.content.Intent.createChooser(send, t("Пригласить друга", "Досту чакыруу"))) }
            },
            colors = ButtonDefaults.buttonColors(containerColor = KgTurquoise, contentColor = Color.White),
            modifier = Modifier.fillMaxWidth().testTag("invite_share")
        ) {
            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(com.example.i18n.t("Поделиться кодом", "Кодду бөлүшүү"))
        }
    }
}


// Home colours that follow the day/night theme (the screen used fixed light colours).
private val ink: Color @androidx.compose.runtime.Composable get() = if (com.example.ui.theme.isAppDark()) Color(0xFFE6F0F1) else Color(0xFF1F2D30)
private val tealLight: Color @androidx.compose.runtime.Composable get() = if (com.example.ui.theme.isAppDark()) Color(0xFF17383B) else com.example.ui.theme.KgTurquoiseLight
private val tealBg: Color @androidx.compose.runtime.Composable get() = if (com.example.ui.theme.isAppDark()) Color(0xFF142A2C) else Color.White
private val paper: Color @androidx.compose.runtime.Composable get() = if (com.example.ui.theme.isAppDark()) Color(0xFF1E2426) else Color.White
