package com.example.ui.screens

import com.example.ui.components.inkTurquoise
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.example.i18n.t
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.FeatureFlags
import com.example.R
import com.example.data.model.*
import com.example.data.model.OrderOptions
import com.example.i18n.AppLanguage
import com.example.i18n.KgStrings
import com.example.ui.KgTaxiUiState
import com.example.ui.KgTaxiViewModel
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun PassengerHomeScreen(
    strings: KgStrings,
    state: KgTaxiUiState,
    viewModel: KgTaxiViewModel,
    onRequestGps: () -> Unit,
    onRequestVoice: () -> Unit,
    onOpenAiChat: () -> Unit,
    onOpenDriverChat: () -> Unit,
    onOpenMyRides: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    // Home menu first (search, tiles, recent); the map and tariffs open after a choice.
    if (state.passengerHome && state.activeRide == null) {
        PassengerHomeMenu(state = state, viewModel = viewModel, onOpenMyRides = onOpenMyRides, onRequestGps = onRequestGps, modifier = modifier.swipeSideways(onRight = null, onLeft = { viewModel.openPassengerOrder(state.serviceType) }))
        return
    }
    androidx.activity.compose.BackHandler(enabled = state.activeRide == null) { viewModel.backToPassengerHome() }
    // Food delivery: the courier comes to the customer, so no taxi route on the map.
    val isDelivery = state.activeRide?.serviceType == ServiceType.FOOD
    // The points of the order itself: the ones chosen for the next order may already be others.
    val rideTo = state.activeRide?.dropoffPoint ?: state.dropoffPoint
    val rideFrom = if (isDelivery) rideTo else state.activeRide?.pickupPoint ?: state.pickupPoint
    com.example.ui.components.RespectNote(
        tripId = state.activeRide?.tripId,
        searching = state.activeRide?.status == com.example.data.model.TripStatus.SEARCHING,
        courier = isDelivery
    )
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 720.dp
        if (isWide) {
            Row(modifier = Modifier.fillMaxSize()) {
                if (state.activeRide != null) InteractiveKgMap(
                    strings = strings,
                    city = state.selectedCity,
                    pickupPoint = rideFrom,
                    dropoffPoint = rideTo,
                    waypoints = state.waypoints,
                    routePolyline = if (isDelivery) emptyList() else state.routePolyline,
                    routeFromOsrm = state.routeFromOsrm,
                    distanceKm = if (isDelivery) 0.0 else state.routeDistanceKm,
                    durationMin = if (isDelivery) 0 else state.routeDurationMin,
                    nearbyDrivers = state.nearbyDrivers,
                    activeRide = state.activeRide,
                    showSurgeHeatmap = state.showSurgeHeatmap,
                    showTrafficOverlay = state.showTrafficOverlay,
                    mapPickModeIsDropoff = state.mapPickModeIsDropoff,
                    darkTheme = com.example.ui.theme.isAppDark(),
                    offlineMode = state.offlineMode,
                    mapLayerStyle = state.mapLayerStyle,
                    onSelectCity = viewModel::selectCity,
                    // A chance touch must not change where the car goes.
                    onTapMapPoint = {},
                    onTogglePickTarget = viewModel::toggleMapPickTarget,
                    onLocateGps = onRequestGps,
                    onToggleSurge = viewModel::toggleSurgeHeatmap,
                    onToggleTraffic = viewModel::toggleTrafficOverlay,
                    onCycleMapLayer = viewModel::cycleMapLayerStyle,
                    onVoiceSearch = onRequestVoice,
                    onOpenAiAssistant = onOpenAiChat,
                    modifier = Modifier.weight(1.1f).fillMaxHeight()
                )
                PassengerControlSheet(
                    strings = strings,
                    state = state,
                    viewModel = viewModel,
                    onRequestVoice = onRequestVoice,
                    onOpenDriverChat = onOpenDriverChat,
                    modifier = Modifier.weight(0.9f).fillMaxHeight()
                )
            }
        } else {
            // During a ride the card is as high as what is in it and stands at the bottom, the map takes all the rest.
            val cardMaxHeight = maxHeight - 255.dp
            Column(modifier = Modifier.fillMaxSize()) {
                if (state.activeRide != null) InteractiveKgMap(
                    strings = strings,
                    city = state.selectedCity,
                    pickupPoint = rideFrom,
                    dropoffPoint = rideTo,
                    waypoints = state.waypoints,
                    routePolyline = if (isDelivery) emptyList() else state.routePolyline,
                    routeFromOsrm = state.routeFromOsrm,
                    distanceKm = if (isDelivery) 0.0 else state.routeDistanceKm,
                    durationMin = if (isDelivery) 0 else state.routeDurationMin,
                    nearbyDrivers = state.nearbyDrivers,
                    activeRide = state.activeRide,
                    showSurgeHeatmap = state.showSurgeHeatmap,
                    showTrafficOverlay = state.showTrafficOverlay,
                    mapPickModeIsDropoff = state.mapPickModeIsDropoff,
                    darkTheme = com.example.ui.theme.isAppDark(),
                    offlineMode = state.offlineMode,
                    mapLayerStyle = state.mapLayerStyle,
                    onSelectCity = viewModel::selectCity,
                    // A chance touch must not change where the car goes.
                    onTapMapPoint = {},
                    onTogglePickTarget = viewModel::toggleMapPickTarget,
                    onLocateGps = onRequestGps,
                    onToggleSurge = viewModel::toggleSurgeHeatmap,
                    onToggleTraffic = viewModel::toggleTrafficOverlay,
                    onCycleMapLayer = viewModel::cycleMapLayerStyle,
                    onVoiceSearch = onRequestVoice,
                    onOpenAiAssistant = onOpenAiChat,
                    modifier = Modifier.fillMaxWidth().weight(1f)
                )
                PassengerControlSheet(
                    strings = strings,
                    state = state,
                    viewModel = viewModel,
                    onRequestVoice = onRequestVoice,
                    onOpenDriverChat = onOpenDriverChat,
                    modifier = (if (state.activeRide == null) Modifier.weight(1f) else Modifier.heightIn(max = cardMaxHeight)).fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun PassengerControlSheet(
    strings: KgStrings,
    state: KgTaxiUiState,
    viewModel: KgTaxiViewModel,
    onRequestVoice: () -> Unit,
    onOpenDriverChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    var breakdownExpanded by remember { mutableStateOf(false) }
    var showBidDialog by remember { mutableStateOf(false) }
    var bidInput by remember { mutableStateOf("") }
    var showReserveDialog by remember { mutableStateOf(false) }
    var showWaypointDialog by remember { mutableStateOf(false) }
    var showForOtherDialog by remember { mutableStateOf(false) }
    var showOptions by remember { mutableStateOf(false) }
    if (showOptions) {
        TripOptionsSheet(
            strings = strings,
            state = state,
            viewModel = viewModel,
            onForOther = { showForOtherDialog = true },
            onAddStop = { showWaypointDialog = true },
            onDismiss = { showOptions = false }
        )
    }
    var pickStopOnMap by remember { mutableStateOf(false) }
    var pickStopOnMapForDest by remember { mutableStateOf(false) }
    // Where the passenger tapped the map: the picker opens there.
    var tappedForDest by remember { mutableStateOf<com.example.data.model.GeoPoint?>(null) }
    // Exact pickup spot marked with the pin next to point A.
    var pinPickupOnMap by remember { mutableStateOf(false) }
    var pickupPinned by remember { mutableStateOf(false) }
    // Taxi: once the destination is known, the passenger must mark point A on the map first,
    // so the driver and the passenger do not look for each other. Not again over a running order.
    val needsPin = state.activeRide == null && state.serviceType == ServiceType.TAXI && state.dropoffAddress.isNotBlank() && !pickupPinned
    androidx.compose.runtime.LaunchedEffect(state.dropoffAddress, state.serviceType) {
        if (needsPin) pinPickupOnMap = true
    }
    if (pinPickupOnMap) {
        com.example.ui.components.PickupPointDialog(
            start = state.pickupPoint,
            onPicked = { p ->
                pinPickupOnMap = false
                pickupPinned = true
                viewModel.onMapTapPickPoint(p, false)
            },
            onDismiss = { pinPickupOnMap = false }
        )
    }
    if (pickStopOnMapForDest) {
        com.example.ui.components.MapPointPickerDialog(
            title = t("Куда едем?", "Кайда барабыз?"),
            note = t("Едем сюда", "Ушул жерге барабыз"),
            // No destination yet: open the map where the passenger is, not at an old default point.
            start = tappedForDest ?: if (state.dropoffAddress.isBlank()) state.pickupPoint else state.dropoffPoint,
            pinColor = UberRed,
            onPicked = { p -> pickStopOnMapForDest = false; tappedForDest = null; viewModel.setDestinationFromMap(p) },
            onDismiss = { pickStopOnMapForDest = false; tappedForDest = null }
        )
    }
    if (pickStopOnMap) {
        com.example.ui.components.MapPointPickerDialog(
            title = t("Где остановиться по пути?", "Жолдо кайда токтойбуз?"),
            note = t("Остановимся здесь", "Ушул жерде токтойбуз"),
            start = state.dropoffPoint,
            pinColor = UberAmber,
            onPicked = { p -> pickStopOnMap = false; viewModel.addWaypointPoint(p) },
            onDismiss = { pickStopOnMap = false }
        )
    }
    var showVoiceDialog by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()
    // The map is on top of the taxi order; it gives its place to the suggestions while "Куда" is typed.
    var destinationFocused by remember { mutableStateOf(false) }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val searching = destinationFocused || state.searchQuery.isNotBlank()
    val showMap = state.activeRide == null && state.serviceType == ServiceType.TAXI && !searching
    androidx.activity.compose.BackHandler(enabled = state.activeRide == null && destinationFocused) { focusManager.clearFocus() }
    LaunchedEffect(state.dropoffAddress) { focusManager.clearFocus() }
    // Pulled up, the panel shows the rest of the order options; the map gives up its space.
    // Pushed down, only the handle stays and the map takes the screen.
    var panelLevel by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val panelMaxHeight = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.5f).dp

    // The panel is easy to put away: back, a touch on the map, or a swipe down anywhere on it.
    androidx.activity.compose.BackHandler(enabled = showMap && panelLevel == 1) { panelLevel = 0 }
    val panel = com.example.ui.components.rememberPanelDrag(panelLevel) { panelLevel = it }
    // Heights with the panel closed; the panel may then grow by what the map gives up.
    var closedPanelPx by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var closedMapPx by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    panel.range = (closedMapPx - with(density) { 130.dp.toPx() }).coerceAtLeast(1f)
    // At rest and closed the panel keeps its natural height; while moving or open it gets an exact one.
    val closed = panelLevel == 0 && panel.progress == 0f
    panel.lowRange = closedPanelPx.coerceAtLeast(1).toFloat()
    LaunchedEffect(panelLevel) { if (panelLevel != 1) scrollState.animateScrollTo(0) }

    // The order bar below goes down to the edge of the screen and keeps its buttons above the phone's own bar itself.
    Column(modifier = if (state.activeRide == null) modifier else modifier.navigationBarsPadding()) {
    // While an address is typed the map only shrinks to nothing: building it again each time froze slow phones.
    val mapBuilt = state.activeRide == null && state.serviceType == ServiceType.TAXI
    if (mapBuilt) OrderRouteMap(state, onBack = viewModel::backToPassengerHome, onLocate = { viewModel.locateMyGps() }, onTapMap = if (state.activeRide == null && state.serviceType == ServiceType.TAXI) ({ p -> tappedForDest = p; pickStopOnMapForDest = true }) else null, modifier = (if (showMap) Modifier.weight(1f) else Modifier.height(0.dp).clipToBounds()).fillMaxWidth().onSizeChanged { if (showMap && panelLevel == 0 && panel.progress == 0f) closedMapPx = it.height }.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                if (event.type == androidx.compose.ui.input.pointer.PointerEventType.Press && panelLevel == 1) panelLevel = 0
            }
        }
    })
    if (showMap) PanelHandle(level = panelLevel, panel = panel, onChange = { panelLevel = it })
    Column(
        // Without the map it takes what is left, so the order button below keeps its size.
        modifier = (when {
            state.activeRide != null -> Modifier.weight(1f, fill = false)
            !showMap -> Modifier.weight(1f)
            closed || closedPanelPx == 0 -> Modifier.heightIn(max = panelMaxHeight).onSizeChanged { if (panelLevel == 0 && panel.progress == 0f) closedPanelPx = it.height }
            else -> Modifier.height(with(density) {
                (if (panel.progress >= 0f) closedPanelPx + panel.range * panel.progress else closedPanelPx * (1f + panel.progress)).toDp()
            })
        })
            .fillMaxWidth()
            .then(if (showMap) Modifier.nestedScroll(panel.nested) else Modifier)
            .verticalScroll(scrollState)
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // If an Active Ride is running, show live ActiveTripCard prominently!
        if (state.activeRide != null) {
            ActiveTripCard(
                strings = strings,
                ride = state.activeRide,
                displayCurrency = state.displayCurrency,
                unreadMessages = state.driverChatMessages.drop(state.passengerChatSeen).count { !it.fromPassenger },
                onOpenDriverChat = onOpenDriverChat,
                onTriggerSos = { viewModel.triggerEmergencySos(fromActiveRide = true, openDialer = false) },
                onTriggerRideCheck = viewModel::triggerManualRideCheck,
                onDismissRideCheck = viewModel::dismissRideCheck,
                onEditDestination = { viewModel.editDestinationInTrip(it) },
                onCompleteNow = viewModel::completeActiveRideNow,
                onCancelRide = { reason -> viewModel.cancelActiveRide(reason) },
                onSetPayment = viewModel::setActiveRidePayment,
                onPayCard = if (state.cardPayOn) viewModel::payActiveRideByCard else null,
                hasLinkedCard = state.cardMask != null,
                onRequestRouteChange = if (com.example.FeatureFlags.REAL_RIDES) { drop, stop -> viewModel.requestRouteChange(drop, stop) } else null,
                routeRequestStatus = state.passengerRouteRequestStatus,
                closePhones = state.passengerPeople.filter { it.shareTrips }.map { it.phone },
                onRaisePrice = if (com.example.FeatureFlags.REAL_RIDES) { price -> viewModel.raiseSearchingPrice(price) } else null,
                trackingLink = if (com.example.FeatureFlags.REAL_RIDES) viewModel::trackingLink else null,
                lateCancelSom = state.appConfig.lateCancelSom
            )
            return@Column
        }

        // My pre-orders: the first thing on the screen, in a bright colour.
        // Hidden while an address is typed, so the suggestions are not pushed under the keyboard.
        if (state.passengerPreorders.isNotEmpty() && !searching) {
            PassengerPreordersCard(
                preorders = state.passengerPreorders,
                onCancel = viewModel::cancelPreorder,
                onEdit = viewModel::editPreorder
            )
        }

        // Back to the home menu + city picker (the map with city buttons is gone from this screen).
        if (!showMap) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = viewModel::backToPassengerHome, modifier = Modifier.testTag("order_back_home")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(com.example.i18n.t("Главная", "Башкы бет"))
            }
            Spacer(Modifier.weight(1f))
            // City comes from the phone's GPS; tap shows the list of regions and cities (view only).
            com.example.ui.components.DetectedCityChip(state.selectedCity.name, Modifier.testTag("order_city_picker"))
        }

        // Weather / currency strip: hidden to keep the order screen short.
        if (FeatureFlags.DEMO_EXTRAS) CityWeatherAndCurrencyStrip(
            weather = state.cityWeather,
            currency = state.displayCurrency,
            businessModeActive = state.profile.businessProfileActive,
            onSelectCurrency = viewModel::setDisplayCurrency,
            onToggleBusinessMode = {
                viewModel.updateProfile { it.copy(businessProfileActive = !it.businessProfileActive) }
            },
            onRefreshWeather = viewModel::refreshCityWeatherAndPasses
        )

        // Address Inputs Card ("Откуда" / "Куда") + Voice Search
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.TripOrigin, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    // Point A: detected automatically, tap to change (another address, map, someone else).
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { viewModel.openPickupDialog(true) }
                            .testTag("pickup_row")
                    ) {
                        // Red only while there is no pickup point at all.
                        Text(
                            when {
                                pickupPinned -> t("✓ Место подачи отмечено", "✓ Отургузуу жери белгиленди")
                                !state.pickupConfirmed -> t("Укажите точку подачи", "Отургузуу чекитин көрсөтүңүз")
                                else -> t("Где вас ждать", "Сизди кайда күтөлү")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                pickupPinned -> UberGreen
                                !state.pickupConfirmed -> Color(0xFFC62828)
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("pickup_pin_hint")
                        )
                        Text(
                            text = state.pickupAddress,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    // Right after the address of point A: opens the map to mark the exact spot.
                    Surface(
                        onClick = { pinPickupOnMap = true },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.testTag("pickup_pin_button")
                    ) {
                        Row(Modifier.padding(horizontal = 8.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Icon(Icons.Default.PushPin, contentDescription = null, modifier = Modifier.size(15.dp))
                            Text(t("Уточнить", "Тактоо"), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                    if (OrderOptions.COMMENT !in state.appConfig.hiddenOptions) {
                        EntranceChip(state.passengerComment, viewModel::setPassengerComment)
                    }
                }
                if (state.serviceType != ServiceType.INTERCITY) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                if (state.serviceType != ServiceType.INTERCITY) Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Square, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = viewModel::setSearchQuery,
                        placeholder = {
                            Text(
                                text = state.dropoffAddress.ifBlank { strings.whereTo },
                                color = if (state.dropoffAddress.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { destinationFocused = it.isFocused }
                            .testTag("destination_search_input")
                    )
                    IconButton(onClick = { pickStopOnMapForDest = true }, modifier = Modifier.testTag("pick_dropoff_on_map")) {
                        Icon(Icons.Default.Map, contentDescription = t("Указать на карте", "Картадан көрсөтүү"), tint = MaterialTheme.colorScheme.primary)
                    }
                    if (state.serviceType == ServiceType.TAXI && state.dropoffAddress.isNotBlank() && OrderOptions.STOP !in state.appConfig.hiddenOptions) {
                        IconButton(onClick = { showWaypointDialog = true }, modifier = Modifier.testTag("add_stop_button")) {
                            Icon(Icons.Default.Add, contentDescription = t("Добавить остановку по пути", "Жолдо аялдама кошуу"), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    if (FeatureFlags.DEMO_EXTRAS) IconButton(
                        onClick = viewModel::saveCurrentRouteOffline,
                        modifier = Modifier.testTag("save_offline_route_button")
                    ) {
                        Icon(
                            Icons.Default.BookmarkAdd,
                            contentDescription = t("Сохранить маршрут офлайн", "Маршрутту офлайн сактоо"),
                            tint = UberBlue
                        )
                    }
                    if (FeatureFlags.VOICE_COMMANDS) IconButton(
                        onClick = { showVoiceDialog = true },
                        modifier = Modifier.testTag("open_ai_voice_order_button")
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = strings.voiceSearch, tint = UberBlue)
                    }
                }

                // Saved places while "Куда" is empty.
                if (state.serviceType != ServiceType.INTERCITY && state.dropoffAddress.isBlank() && state.searchQuery.isBlank()) {
                    val saved = listOf(
                        Triple(strings.home, state.profile.homeAddress, Icons.Default.Home),
                        Triple(strings.work, state.profile.workAddress, Icons.Default.Work)
                    ).filter { it.second.isNotBlank() }
                    if (saved.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        saved.forEach { (label, address, icon) ->
                            AssistChip(
                                onClick = { viewModel.selectSavedAddressQuick(label, address, home = label == strings.home) },
                                label = { Text(label) },
                                leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                        }
                    }
                }

                // Destination suggestions.
                // Live Autocomplete (Nominatim Live + Curated KG Landmarks) & Rating/Price Filtered Places
                val matchingPlaces = remember(
                    state.searchQuery,
                    state.selectedCity,
                    state.filterMinRating,
                    state.filterMaxPriceLevel,
                    state.liveSearchResults
                ) {
                    val base = state.selectedCity.landmarks.filter {
                        it.rating >= state.filterMinRating && it.priceLevel <= state.filterMaxPriceLevel
                    }
                    if (state.searchQuery.isBlank()) base.take(5)
                    else {
                        val curated = KgGeoCatalog.cities.flatMap { it.landmarks }.filter {
                            (it.name.contains(state.searchQuery, ignoreCase = true) ||
                                it.address.contains(state.searchQuery, ignoreCase = true) ||
                                it.category.contains(state.searchQuery, ignoreCase = true)) &&
                                it.rating >= state.filterMinRating &&
                                it.priceLevel <= state.filterMaxPriceLevel
                        }
                        (state.liveSearchResults + curated).distinctBy { it.name }.take(8)
                    }
                }

                // Address suggestions right under "Куда" while typing (not hidden below the tariffs).
                if (state.searchQuery.isNotBlank()) {
                    Column(modifier = Modifier.fillMaxWidth().testTag("destination_suggestions")) {
                        if (matchingPlaces.isEmpty()) {
                            val waited by androidx.compose.runtime.produceState(false, state.searchQuery) { value = false; kotlinx.coroutines.delay(8_000); value = true }
                            Text(
                                if (state.searchQuery.trim().length < 2) t("Введите ещё пару букв…", "Дагы бир-эки тамга жазыңыз…")
                                else if (!waited) t("Ищем адрес…", "Дарек изделүүдө…")
                                else t("Пока не нашли такой адрес. Измените его или укажите место на карте.", "Мындай дарек табыла элек. Аны өзгөртүңүз же жерди картадан көрсөтүңүз."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 30.dp, top = 4.dp, bottom = 4.dp)
                            )
                        }
                        matchingPlaces.forEach { place ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        // The place is chosen: the keyboard goes away first.
                                        keyboard?.hide()
                                        focusManager.clearFocus(force = true)
                                        viewModel.selectDestinationPlace(place)
                                    }
                                    .padding(start = 24.dp, top = 8.dp, bottom = 8.dp)
                                    .testTag("landmark_${place.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.Place, contentDescription = null, tint = UberBlue, modifier = Modifier.size(18.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(place.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(place.address, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        TextButton(onClick = { pickStopOnMapForDest = true }, modifier = Modifier.padding(start = 18.dp)) {
                            Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(t("Нет в списке — указать на карте", "Тизмеде жок — картадан көрсөтүү"))
                        }
                    }
                }

                // Multi-Stop Waypoint Chips (A -> Stop 1 -> Stop 2 -> B)
                if (state.waypoints.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        state.waypoints.forEachIndexed { idx, wp ->
                            InputChip(
                                selected = true,
                                onClick = { viewModel.removeWaypoint(wp.id) },
                                label = { Text("${idx + 1}. ${wp.name}", style = MaterialTheme.typography.labelSmall) },
                                trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Remove stop", modifier = Modifier.size(14.dp)) }
                            )
                        }
                    }
                }
            }
        }

        // Pick "from" / "to" on a full-screen map.
        var pickOnMap by remember { mutableStateOf<Boolean?>(null) } // true = dropoff, false = pickup
        if (FeatureFlags.DEMO_EXTRAS) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { pickOnMap = false }, modifier = Modifier.weight(1f).testTag("pick_pickup_on_map")) {
                Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(com.example.i18n.t("Откуда на карте", "Кайдан — картадан"), maxLines = 1)
            }
            OutlinedButton(onClick = { pickOnMap = true }, modifier = Modifier.weight(1f).testTag("pick_dropoff_on_map")) {
                Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(com.example.i18n.t("Куда на карте", "Кайда — картадан"), maxLines = 1)
            }
        }
        if (state.pickupDialogOpen) {
            PickupPointDialog(
                state = state,
                onQuery = viewModel::setPickupSearchQuery,
                onPickPlace = viewModel::setPickupFromPlace,
                onMyLocation = viewModel::usePickupMyLocation,
                onPickOnMap = { viewModel.openPickupDialog(false); pickOnMap = false },
                onDismiss = { viewModel.openPickupDialog(false) }
            )
        }
        pickOnMap?.let { isDropoff ->
            if (isDropoff) com.example.ui.components.MapPointPickerDialog(
                title = t("Куда поедем?", "Кайда барабыз?"),
                note = t("Едем сюда", "Ушул жерге барабыз"),
                start = state.dropoffPoint,
                pinColor = UberRed,
                onPicked = { p -> viewModel.onMapTapPickPoint(p, true); pickOnMap = null },
                onDismiss = { pickOnMap = null }
            ) else com.example.ui.components.PickupPointDialog(
                start = state.pickupPoint,
                onPicked = { p -> viewModel.onMapTapPickPoint(p, false); pickOnMap = null },
                onDismiss = { pickOnMap = null }
            )
        }

        // Route length and time (was on the map) — only once the destination is chosen.
        val noDestination = state.serviceType == ServiceType.TAXI && state.dropoffAddress.isBlank()
        if (!noDestination && !showMap) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.Route, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Text(
                t("${String.format(java.util.Locale.US, "%.1f", state.routeDistanceKm)} км • ${state.routeDurationMin} мин в пути", "${String.format(java.util.Locale.US, "%.1f", state.routeDistanceKm)} км • жолдо ${state.routeDurationMin} мүн"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Smart Pickup Spots (Uber US Hub Entrances — Airport, Asia Mall, TSUM, Ala-Too, etc.)
        val smartSpots = remember(state.pickupAddress) { KgGeoCatalog.pickupSpotsForAddress(state.pickupAddress) }
        if (FeatureFlags.DEMO_EXTRAS) Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.MyLocation, contentDescription = null, tint = UberBlue, modifier = Modifier.size(14.dp))
            smartSpots.forEach { spot ->
                FilterChip(
                    selected = state.selectedPickupSpot == spot,
                    onClick = { viewModel.selectPickupSpot(spot) },
                    label = { Text(spot, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("pickup_spot_${spot.hashCode()}")
                )
            }
        }

        // 1-Tap Repeat Last Trip Bar (if trip history exists)
        val lastTrip = state.trips.firstOrNull()
        if (lastTrip != null && FeatureFlags.DEMO_EXTRAS) {
            Surface(
                onClick = { viewModel.repeatTripFromHistory(lastTrip) },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth().testTag("repeat_last_trip_bar")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Replay, contentDescription = null, tint = UberBlue, modifier = Modifier.size(18.dp))
                        Column {
                            Text(t("Повторить поездку (${lastTrip.tariffName})", "Сапарды кайталоо (${lastTrip.tariffName})"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text("${lastTrip.pickupAddress} → ${lastTrip.dropoffAddress}", style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Text("${lastTrip.totalPriceSom}с", fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, color = UberBlue)
                }
            }
        }

        // 6-Service Selector Carousel
        val serviceItems = listOf(
            Triple(ServiceType.TAXI, strings.serviceTaxi, Icons.Default.DirectionsCar),
            Triple(ServiceType.HOURLY, strings.serviceHourly, Icons.Default.Schedule),
            Triple(ServiceType.COURIER, strings.serviceCourier, Icons.Default.Inventory2),
            Triple(ServiceType.CARGO, strings.serviceCargo, Icons.Default.LocalShipping),
            Triple(ServiceType.INTERCITY, strings.serviceIntercity, Icons.Default.AirlineSeatReclineNormal),
            Triple(ServiceType.FOOD, strings.serviceFood, Icons.Default.Restaurant)
        ).filter { (type, _, _) -> FeatureFlags.isServiceEnabled(type) && type != ServiceType.FOOD } // Food has its own page from the home tile
        if (FeatureFlags.DEMO_EXTRAS) Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            serviceItems.forEach { (type, label, icon) ->
                val selected = state.serviceType == type
                Surface(
                    onClick = { viewModel.setServiceType(type) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("service_${type.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Dynamic Body Based on Selected Service
        when (state.serviceType) {
            ServiceType.TAXI -> {
                // Adaptive Learning Suggestion Banner
                val topTariff = KgGeoCatalog.taxiTariffs.firstOrNull { it.id == state.profile.preferredTariffId && it.id in FeatureFlags.ENABLED_TARIFF_IDS }
                if (FeatureFlags.DEMO_EXTRAS && topTariff != null && topTariff.id != state.selectedTariffId) {
                    Surface(
                        onClick = { viewModel.selectTariff(topTariff.id) },
                        shape = RoundedCornerShape(12.dp),
                        color = UberBlue.copy(alpha = 0.11f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = UberBlue, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "${strings.adaptiveForYou}: ${topTariff.nameRu}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = UberBlue
                                )
                            }
                            Text(strings.apply, style = MaterialTheme.typography.labelMedium, color = UberBlue, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Photo banner: hidden to keep tariffs right under the addresses.
                if (FeatureFlags.DEMO_EXTRAS) Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .clip(RoundedCornerShape(16.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_uber_black_sedan_1795421299011),
                        contentDescription = "KG Taxi fleet",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f))
                            .padding(12.dp),
                        contentAlignment = Alignment.BottomStart
                    ) {
                        Text(
                            text = if (state.profile.kgOneActive) t("KG One активен • -7% на все тарифы", "KG One иштеп жатат • бардык тарифтерге -7%") else t("Быстрая подача по всему Кыргызстану", "Бүт Кыргызстан боюнча тез жетүү"),
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                TariffStrip(state, viewModel::selectTariff, asList = showMap && panelLevel == 1)

                // Carpool / Share Mode ("Попутчик • Вместе -30%")
                if (FeatureFlags.DEMO_EXTRAS) {
                Surface(
                    onClick = viewModel::toggleCarpoolMode,
                    shape = RoundedCornerShape(14.dp),
                    color = if (state.carpoolModeEnabled) UberGreen.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = if (state.carpoolModeEnabled) 1.5.dp else 0.dp,
                            color = if (state.carpoolModeEnabled) UberGreen else Color.Transparent,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .testTag("carpool_share_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Groups, contentDescription = null, tint = if (state.carpoolModeEnabled) UberGreen else UberBlue)
                            Column {
                                Text(
                                    text = "Попутчик «Вместе» • Экономия -30%",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (state.carpoolModeEnabled) UberGreen else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Совместная поездка по пути (Аэропорт Манас, пр. Чуй, Ош)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = state.carpoolModeEnabled,
                            onCheckedChange = { viewModel.toggleCarpoolMode() }
                        )
                    }
                }
                }

            }
            ServiceType.HOURLY -> HourlyRentalPanel(strings, state, viewModel::setHourlyHours, viewModel::selectExcursion, viewModel::requestAiTourGuide)
            ServiceType.COURIER -> CourierPanel(state, viewModel::setCourierDetails, viewModel::setCourierParcelPhotoUri)
            ServiceType.CARGO -> CargoPanel(strings, state, viewModel::setCargoOptions)
            ServiceType.INTERCITY -> IntercitySeatPickerPanel(strings, state, viewModel::selectIntercityRoute, viewModel::setIntercityDeparture, viewModel::toggleIntercitySeat, viewModel::requestAiTourGuide, viewModel::updateIntercityOptions, viewModel::setIntercitySeatCount)
            ServiceType.FOOD -> FoodDeliveryPanel(strings, state, viewModel::selectFoodVenue, viewModel::addFoodToCart, viewModel::removeFoodFromCart)
        }

        // Quick Saved Cards: Дом / Работа + Другому человеку + Filters + Reserve
        if (FeatureFlags.DEMO_EXTRAS) Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AssistChip(
                onClick = { viewModel.selectSavedAddressQuick(strings.home, state.profile.homeAddress, home = true) },
                label = { Text(strings.home) },
                leadingIcon = { Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("quick_home_chip")
            )
            AssistChip(
                onClick = { viewModel.selectSavedAddressQuick(strings.work, state.profile.workAddress, home = false) },
                label = { Text(strings.work) },
                leadingIcon = { Icon(Icons.Default.Work, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("quick_work_chip")
            )
            FilterChip(
                selected = state.bookingForOther,
                onClick = { showForOtherDialog = true },
                label = { Text(if (state.bookingForOther && state.recipientName.isNotBlank()) t("Для: ${state.recipientName}", "Кимге: ${state.recipientName}") else t("Заказать другому человеку", "Башка адамга буйрутма")) },
                leadingIcon = { Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("book_for_other_chip")
            )
            // Rating / budget filters used made-up place data; scheduled rides are not supported by
            // real orders yet (they would go out immediately). Hidden with the demo extras.
            if (FeatureFlags.DEMO_EXTRAS) FilterChip(
                selected = state.filterMinRating >= 4.5,
                onClick = { viewModel.setRatingFilter(if (state.filterMinRating >= 4.5) 0.0 else 4.5) },
                label = { Text(strings.filterRating) },
                leadingIcon = { Icon(Icons.Default.Star, contentDescription = null, tint = UberAmber, modifier = Modifier.size(16.dp)) }
            )
            if (FeatureFlags.DEMO_EXTRAS) FilterChip(
                selected = state.filterMaxPriceLevel == 1,
                onClick = { viewModel.setPriceLevelFilter(if (state.filterMaxPriceLevel == 1) 3 else 1) },
                label = { Text("$ Бюджет") }
            )
            if (FeatureFlags.DEMO_EXTRAS) FilterChip(
                selected = state.reserveTimeLabel != null,
                onClick = { showReserveDialog = true },
                label = { Text(state.reserveTimeLabel ?: strings.reserveTrip) },
                leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("reserve_schedule_chip")
            )
        }

        // Bidding Offers List if active
        if (state.biddingActive && state.bidOffers.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = UberBlue.copy(alpha = 0.08f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, UberBlue.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(t("Предложения водителей (ваша цена ${state.userBidSom}с)", "Айдоочулардын сунуштары (сиздин баа ${state.userBidSom}с)"), fontWeight = FontWeight.Bold, color = UberBlue)
                        IconButton(onClick = viewModel::closeBidding, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close bidding")
                        }
                    }
                    state.bidOffers.forEach { offer ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${offer.driverName} ★ ${offer.rating}", fontWeight = FontWeight.Bold)
                                Text(t("${offer.carModel} • ${offer.etaMin} мин", "${offer.carModel} • ${offer.etaMin} мүн"), style = MaterialTheme.typography.bodySmall)
                            }
                            Button(
                                onClick = { viewModel.acceptBidOffer(offer) },
                                colors = ButtonDefaults.buttonColors(containerColor = UberGreen, contentColor = Color.White),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("accept_bid_${offer.id}")
                            ) {
                                Text("${offer.offeredPriceSom}с", fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }


    }

    // Order bar: always visible at the bottom of the screen.
    val pb = state.priceBreakdown
    if (state.activeRide == null) {
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
        val scheduled = state.taxiScheduledMillis.takeIf { state.serviceType == ServiceType.TAXI }
        if (scheduled != null) Text(
            t("Заказ на ", "Буйрутма убактысы") + com.example.util.formatDeparture(scheduled),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
        // "For work": the trip goes to the monthly work report. Shown when a company is set up in Profile → Работа и бизнес.
        if (state.serviceType == ServiceType.TAXI && state.profile.companyName.isNotBlank()) {
            Row(Modifier.fillMaxWidth().testTag("order_work_switch"), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Work, contentDescription = null, modifier = Modifier.size(18.dp), tint = UberBlue)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(t("Для работы", "Жумуш үчүн"), fontWeight = FontWeight.Medium)
                    Text(
                        if (state.profile.businessProfileActive) t("Поездка пойдёт в рабочий отчёт: ${state.profile.companyName.take(30)}", "Сапар жумуш отчетуна кошулат: ${state.profile.companyName.take(30)}")
                        else t("Включите, и поездка попадёт в рабочий отчёт", "Күйгүзсөңүз, сапар жумуш отчетуна кирет"),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1
                    )
                }
                Switch(checked = state.profile.businessProfileActive, onCheckedChange = { on -> viewModel.updateProfile { it.copy(businessProfileActive = on) } })
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (OrderOptions.ALL.any { it.first !in state.appConfig.hiddenOptions }) {
                val chosen = listOf(
                    scheduled != null,
                    state.passengerComment.isNotBlank(),
                    state.pickupSpeed != PickupSpeed.STANDARD,
                    state.preferences.quietRide || !state.preferences.climateAc || state.preferences.luggageHelp || state.preferences.petFriendly,
                    state.bookingForOther,
                    state.waypoints.isNotEmpty()
                ).count { it }
                OutlinedButton(onClick = { showOptions = true }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).height(48.dp).testTag("order_options_button")) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(t("Пожелания", "Каалоолор") + if (chosen > 0) " ($chosen)" else "", maxLines = 1)
                }
            }
            PaymentMethodRow(
                selected = state.ridePayment, onSelect = viewModel::setRidePayment,
                cardOn = state.cardPayOn, cards = state.myCards, onLink = viewModel::linkCard, onSelectCard = viewModel::selectCard,
                modifier = Modifier.weight(1f).height(48.dp)
            )
        }
        // Bottom CTA Row: Bidding ("Предложить цену") + Primary Uber Black Order CTA
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Own price is off: prices are set only by the owner.
            if (state.serviceType == ServiceType.TAXI && FeatureFlags.DEMO_EXTRAS) {
                OutlinedButton(
                    onClick = {
                        bidInput = (pb.finalTotalSom * 0.9).roundToInt().toString()
                        showBidDialog = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("bid_your_price_button")
                ) {
                    Icon(Icons.Default.Gavel, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(t("Своя цена", "Өз баам"), fontWeight = FontWeight.Bold)
                }
            }

            Button(
                onClick = { if (needsPin) pinPickupOnMap = true else viewModel.requestOrder() },
                enabled = state.serviceType != ServiceType.FOOD || state.foodCart.isNotEmpty(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp)
                    .testTag("primary_order_ride_button")
            ) {
                Text(
                    text = if (state.serviceType == ServiceType.TAXI && state.dropoffAddress.isBlank()) com.example.i18n.t("Укажите, куда едем", "Кайда барасыз?")
                    else if (needsPin) t("Отметьте, где вас забрать", "Сизди кайдан алаарын белгилеңиз")
                    else (if (state.serviceType == ServiceType.INTERCITY && state.intercityDepartureMillis != null) t("Предзаказать", "Алдын ала буйрутма") else orderLabel(strings, state)) +
                        " • ${state.displayCurrency.formatSom(pb.finalTotalSom)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
            }
        }
    }
    }

    // Bidding Dialog
    if (showBidDialog) {
        AlertDialog(
            onDismissRequest = { showBidDialog = false },
            title = { Text(strings.bidYourPrice, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(t("Рекомендуемая цена: ${state.priceBreakdown.finalTotalSom} ${strings.currencySom}", "Сунушталган баа: ${state.priceBreakdown.finalTotalSom} ${strings.currencySom}"))
                    OutlinedTextField(
                        value = bidInput,
                        onValueChange = { bidInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text(t("Ваша цена (${strings.currencySom})", "Сиздин баа (${strings.currencySom})")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val offer = bidInput.toIntOrNull() ?: state.priceBreakdown.finalTotalSom
                    viewModel.startBidding(offer)
                    showBidDialog = false
                }) {
                    Text(t("Отправить водителям", "Айдоочуларга жөнөтүү"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showBidDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    // Uber Reserve + Flight Tracker + Airport Meet & Greet Dialog (FRU / OSS)
    if (showReserveDialog) {
        var pickedSlot by remember { mutableStateOf("Сегодня, 18:30") }
        var pickedFlight by remember { mutableStateOf(state.selectedFlight) }
        var meetGreetOn by remember { mutableStateOf(state.meetAndGreetEnabled) }
        var meetGreetText by remember { mutableStateOf(state.meetAndGreetSignText.ifBlank { state.profile.displayName }) }
        AlertDialog(
            onDismissRequest = { showReserveDialog = false },
            title = { Text("${strings.reserveTrip} & ${strings.flightTracker}", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(t("Выберите время подачи:", "Келүү убактысын тандаңыз:"), style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(t("Через 1 час", "1 сааттан кийин"), "Сегодня, 18:30", "Завтра, 06:00", "Завтра, 09:00").forEach { slot ->
                            FilterChip(
                                selected = pickedSlot == slot,
                                onClick = { pickedSlot = slot },
                                label = { Text(slot) }
                            )
                        }
                    }
                    Text(t("Отслеживание авиарейса (FRU / OSS):", "Авиарейске көз салуу (FRU / OSS):"), style = MaterialTheme.typography.titleSmall)
                    KgGeoCatalog.flights.forEach { flight ->
                        val selected = pickedFlight?.code == flight.code
                        Surface(
                            onClick = { pickedFlight = if (selected) null else flight },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) UberBlue.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("${flight.code} (${flight.airport}) • ${flight.origin}", fontWeight = FontWeight.Bold)
                                    Text(t("Прилёт ${flight.etaTime} • ${flight.status}", "Конуу ${flight.etaTime} • ${flight.status}"), style = MaterialTheme.typography.bodySmall)
                                }
                                if (selected) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = UberBlue)
                            }
                        }
                    }

                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(t("Встреча с табличкой (Meet & Greet)", "Тактайча менен тосуп алуу (Meet & Greet)"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                            Text(
                                text = if (state.profile.kgOneActive) t("45 мин ожидания • Бесплатно с KG One", "45 мүн күтүү • KG One менен акысыз") else t("45 мин ожидания после посадки (+150 сом)", "Конгондон кийин 45 мүн күтүү (+150 сом)"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = meetGreetOn, onCheckedChange = { meetGreetOn = it }, modifier = Modifier.testTag("meet_greet_switch"))
                    }
                    if (meetGreetOn) {
                        OutlinedTextField(
                            value = meetGreetText,
                            onValueChange = { meetGreetText = it },
                            label = { Text(t("Текст на табличке (имя гостя / компания)", "Тактайчадагы текст (коноктун аты / компания)")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.setReserveSchedule(pickedSlot, pickedFlight)
                    viewModel.setMeetAndGreet(meetGreetOn, meetGreetText)
                    showReserveDialog = false
                }) {
                    Text(strings.save)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.setReserveSchedule(null, null)
                    viewModel.setMeetAndGreet(false, "")
                    showReserveDialog = false
                }) { Text(t("Сбросить", "Тазалоо")) }
            }
        )
    }

    if (showVoiceDialog) {
        VoiceOrderAssistantDialog(
            isParsing = state.voiceOrderParsing,
            lastResultSummary = state.lastVoiceOrderSummary,
            onLaunchSystemMic = {
                showVoiceDialog = false
                onRequestVoice()
            },
            onSubmitVoicePhrase = viewModel::handleVoiceCommand,
            onDismiss = { showVoiceDialog = false }
        )
    }

    // Multi-Stop Waypoint Picker Dialog
    if (showWaypointDialog) {
        AlertDialog(
            onDismissRequest = { showWaypointDialog = false },
            title = { Text(t("Добавить остановку по пути (+45 сом)", "Жолдо аялдама кошуу (+45 сом)"), fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showWaypointDialog = false; pickStopOnMap = true },
                        modifier = Modifier.fillMaxWidth().testTag("waypoint_on_map")
                    ) {
                        Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(t("Указать остановку на карте", "Аялдаманы картадан көрсөтүү"))
                    }
                    Text(t("Или выберите место в г. ${state.selectedCity.name} (до 2 остановок):", "Же ${state.selectedCity.name} шаарынан жер тандаңыз (2 аялдамага чейин):"), style = MaterialTheme.typography.bodySmall)
                    state.selectedCity.landmarks.forEach { place ->
                        val added = state.waypoints.any { it.id == place.id }
                        Surface(
                            onClick = {
                                if (added) viewModel.removeWaypoint(place.id) else viewModel.addWaypoint(place)
                                showWaypointDialog = false
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (added) UberAmber.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(place.name, fontWeight = FontWeight.SemiBold)
                                    Text(place.address, style = MaterialTheme.typography.labelSmall)
                                }
                                Icon(
                                    imageVector = if (added) Icons.Default.CheckCircle else Icons.Default.AddCircleOutline,
                                    contentDescription = null,
                                    tint = if (added) UberGreen else UberBlue
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showWaypointDialog = false }) { Text(com.example.i18n.t("Закрыть", "Жабуу")) }
            }
        )
    }

    // Order for Someone Else Dialog
    if (showForOtherDialog) {
        var rName by remember { mutableStateOf(state.recipientName) }
        var rPhone by remember { mutableStateOf(state.recipientPhone.ifBlank { "+996 " }) }
        AlertDialog(
            onDismissRequest = { showForOtherDialog = false },
            title = { Text(com.example.i18n.t("Заказать другому человеку", "Башка адамга заказ берүү"), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(t("Водитель увидит имя получателя, а PIN безопасности можно переслать ему в 1 клик.", "Айдоочу алуучунун атын көрөт, ал эми коопсуздук PIN-кодун ага бир басуу менен жөнөтсө болот."), style = MaterialTheme.typography.bodySmall)
                    if (state.passengerPeople.isNotEmpty()) {
                        Text(t("Близкие", "Жакындар"), style = MaterialTheme.typography.labelMedium)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.passengerPeople.forEach { p ->
                                AssistChip(onClick = { rName = p.name; rPhone = p.phone }, label = { Text(p.name.ifBlank { p.phone }) })
                            }
                        }
                    }
                    OutlinedTextField(value = rName, onValueChange = { rName = it }, label = { Text(t("Имя получателя", "Алуучунун аты")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = rPhone, onValueChange = { rPhone = it }, label = { Text("Телефон (+996...)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.setBookingForOther(true, rName, rPhone)
                    showForOtherDialog = false
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.setBookingForOther(false, "", "")
                    showForOtherDialog = false
                }) { Text(t("Отменить", "Жокко чыгаруу")) }
            }
        )
    }
}

@Composable
private fun PriceRow(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelLarge, fontFamily = JetBrainsMono, color = valueColor)
    }
}

/** "Мой предзаказ": a bright card at the top with the departure, status and the actions. */
@Composable
internal fun PassengerPreordersCard(
    preorders: List<com.example.data.firebase.SharedRide>,
    onCancel: (String) -> Unit,
    onEdit: (com.example.data.firebase.SharedRide, PreorderChange) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var confirmId by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<com.example.data.firebase.SharedRide?>(null) }
    var gallery by remember { mutableStateOf<String?>(null) }
    val onAccent = Color.White
    val chipColor = onAccent.copy(alpha = 0.2f)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().testTag("passenger_preorders_card")) {
        preorders.forEach { r ->
            val booked = r.status == com.example.data.firebase.RideStatus.BOOKED
            val whenText = r.scheduledAtMillis?.let { com.example.util.formatDeparture(it) }.orEmpty()
            val what = if (r.serviceType == "INTERCITY") t("${r.seats ?: 1} мест.", "${r.seats ?: 1} орун") else r.tariffName.orEmpty()
            Surface(shape = RoundedCornerShape(18.dp), color = Color(0xFF00838F), contentColor = onAccent, modifier = Modifier.fillMaxWidth().testTag(if (booked) "booked_preorder_card" else "open_preorder_card")) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(t("Мой предзаказ", "Менин алдын ала буйрутмам"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Surface(shape = RoundedCornerShape(10.dp), color = chipColor, contentColor = onAccent) {
                            Text(
                                if (booked) t("забронировано", "брондолду") else if (r.isExpired) t("время прошло", "убакыты өттү") else t("ищем водителя", "айдоочу изделүүдө"),
                                style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Text("${r.city} → ${r.dropoffAddress}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(listOf(whenText, what, t("${r.priceSom} сом", "${r.priceSom} сом")).filter { it.isNotBlank() }.joinToString(" • "), style = MaterialTheme.typography.bodyMedium)
                    if (r.isExpired) Text(t("Водители этот заказ уже не видят. Нажмите «Изменить» и выберите новое время.", "Айдоочулар бул буйрутманы көрбөйт. «Өзгөртүү» баскычын басып, жаңы убакытты тандаңыз."), style = MaterialTheme.typography.bodySmall)
                    if (!booked && !r.isExpired && r.serviceType == "INTERCITY") PreorderOffersView(r) { }
                    if (booked) {
                        val mine = r.seats ?: 1
                        val total = r.carSeatsTotal ?: com.example.data.model.SharedTrip.SEATS
                        val taken = (r.carSeatsTaken ?: mine).coerceIn(mine, total)
                        untilDeparture(r.scheduledAtMillis)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold) }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(r.driverName.orEmpty(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text("${r.driverCar.orEmpty()} ${r.driverPlate.orEmpty()}".trim(), style = MaterialTheme.typography.bodySmall)
                                Text(t("Вы забронировали: $mine мест.", "Сиз брондодуңуз: $mine орун"), style = MaterialTheme.typography.bodySmall)
                            }
                            // The driver's car; a tap opens all the photos.
                            r.driverId?.let { id -> Box(Modifier.clickable { gallery = id }) { CarCornerPhoto(id) } }
                        }
                        SeatScheme(mine, taken - mine, total)
                        Text(
                            if (taken >= total) t("Машина заполнена, скоро выезжаем.", "Унаа толду, жакында чыгабыз.")
                            else t("В машине занято $taken из $total, свободно ${total - taken}.", "Унаада $taken / $total орун ээленди, бош: ${total - taken}."),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(t("Места на схеме условные: водитель посадит вас на месте, которое свободно.", "Схемадагы орундар шарттуу: айдоочу сизди бош орунга отургузат."), style = MaterialTheme.typography.bodySmall)
                        if (r.driverPayPhone.isNullOrBlank()) Text(t("Водитель не указал телефон. Напишите в поддержку, если нужно связаться.", "Айдоочу телефонун көрсөткөн жок. Байланышуу керек болсо колдоого жазыңыз."), style = MaterialTheme.typography.bodySmall)
                        r.driverId?.let { id ->
                            Surface(shape = RoundedCornerShape(10.dp), color = chipColor, contentColor = onAccent, modifier = Modifier.fillMaxWidth().clickable { gallery = id }.testTag("booked_car_photos")) {
                                Text(t("Фото машины", "Унаанын сүрөттөрү"), modifier = Modifier.padding(vertical = 9.dp).fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        if (booked) {
                            Surface(shape = RoundedCornerShape(10.dp), color = chipColor, contentColor = onAccent, modifier = Modifier.weight(1f).clickable {
                                if (r.driverPayPhone.isNullOrBlank()) android.widget.Toast.makeText(context, t("Номер водителя пока не указан. Он появится после обновления у водителя.", "Айдоочунун номери азырынча жок. Айдоочу тиркемени жаңыртканда пайда болот."), android.widget.Toast.LENGTH_LONG).show()
                                else runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:${r.driverPayPhone}"))) }
                            }) { Text(t("Позвонить", "Чалуу"), modifier = Modifier.padding(vertical = 9.dp).fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelLarge) }
                        }
                        if (!booked) Surface(shape = RoundedCornerShape(10.dp), color = chipColor, contentColor = onAccent, modifier = Modifier.weight(1f).clickable { editing = r }) {
                            Text(t("Изменить", "Өзгөртүү"), modifier = Modifier.padding(vertical = 9.dp).fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                        }
                        Surface(shape = RoundedCornerShape(10.dp), color = chipColor, contentColor = onAccent, modifier = Modifier.weight(1f).clickable {
                            val text = t("Еду $whenText: ${r.city} → ${r.dropoffAddress}. KG Taxi", "$whenText барам: ${r.city} → ${r.dropoffAddress}. KG Taxi")
                            runCatching {
                                context.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, text) }, null))
                            }
                        }) { Text(t("Поделиться", "Бөлүшүү"), modifier = Modifier.padding(vertical = 9.dp).fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelLarge) }
                        Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFFB3261E), contentColor = Color.White, modifier = Modifier.weight(1f).clickable { confirmId = r.id }) {
                            Text(t("Отменить", "Жокко чыгаруу"), modifier = Modifier.padding(vertical = 9.dp).fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
    gallery?.let { CarGalleryDialog(it, onDismiss = { gallery = null }) }
    editing?.let { r ->
        PreorderEditDialog(r, onSave = { change -> editing = null; onEdit(r, change) }, onDismiss = { editing = null })
    }
    confirmId?.let { id ->
        AlertDialog(
            onDismissRequest = { confirmId = null },
            title = { Text(t("Отменить предзаказ?", "Алдын ала буйрутманы жокко чыгарасызбы?")) },
            text = { Text(t("Заказ пропадёт у водителя, поездки не будет.", "Буйрутма айдоочудан өчөт, сапар болбойт.")) },
            confirmButton = {
                TextButton(onClick = { onCancel(id); confirmId = null }) { Text(t("Отменить предзаказ", "Алдын ала буйрутманы жокко чыгаруу")) }
            },
            dismissButton = { TextButton(onClick = { confirmId = null }) { Text(t("Оставить", "Калтыруу")) } }
        )
    }
}

@Composable
private fun PickupPointDialog(
    state: KgTaxiUiState,
    onQuery: (String) -> Unit,
    onPickPlace: (com.example.data.model.KgPlace) -> Unit,
    onMyLocation: () -> Unit,
    onPickOnMap: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(com.example.i18n.t("Точка подачи", "Алып кетүү жери")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    t("Где вас будет ждать водитель? Можно указать другой адрес, если заказываете для другого человека.", "Айдоочу сизди кайдан күтөт? Башка адамга буйрутма берсеңиз, башка дарек көрсөтсөңүз болот."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = onMyLocation, modifier = Modifier.fillMaxWidth().testTag("pickup_my_location")) {
                    Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(com.example.i18n.t("Моё местоположение", "Менин жайгашкан жерим"))
                }
                OutlinedButton(onClick = onPickOnMap, modifier = Modifier.fillMaxWidth().testTag("pickup_on_map")) {
                    Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(com.example.i18n.t("Указать точку на карте", "Картадан көрсөтүү"))
                }
                OutlinedTextField(
                    value = state.pickupSearchQuery,
                    onValueChange = onQuery,
                    label = { Text(com.example.i18n.t("Или введите адрес", "Же даректи жазыңыз")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("pickup_search")
                )
                state.pickupSearchResults.forEach { place ->
                    Surface(
                        onClick = { onPickPlace(place) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(place.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (place.address.isNotBlank()) {
                                Text(place.address, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(com.example.i18n.t("Закрыть", "Жабуу")) } }
    )
}


/** Short note to the driver: luggage, child seat, where to drive in from. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DriverCommentRow(comment: String, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = true }, contentPadding = PaddingValues(horizontal = 12.dp), modifier = Modifier.fillMaxWidth().height(36.dp).testTag("driver_comment_row")) {
        Icon(Icons.Default.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            if (comment.isBlank()) com.example.i18n.t("Комментарий водителю", "Айдоочуга комментарий") else comment,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
    if (open) {
        var draft by remember { mutableStateOf(comment) }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(com.example.i18n.t("Комментарий водителю", "Айдоочуга комментарий")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it.take(80) },
                        placeholder = { Text(t("Заезд со стороны двора, 2 подъезд", "Короо тараптан кириңиз, 2-подъезд")) },
                        modifier = Modifier.fillMaxWidth().testTag("driver_comment_field")
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(t("Буду с багажом", "Жүгүм бар"), t("Нужно детское кресло", "Балдар отургучу керек"), t("Позвоните, когда подъедете", "Келгенде чалыңыз"), t("Заезд через шлагбаум", "Кирүү шлагбаум аркылуу")).forEach { hint ->
                            AssistChip(onClick = { draft = listOf(draft.trim(), hint).filter { it.isNotBlank() }.joinToString(", ").take(80) }, label = { Text(hint) })
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { onChange(draft.trim()); open = false }) { Text(com.example.i18n.t("Готово", "Даяр")) } },
            dismissButton = { TextButton(onClick = { open = false }) { Text(com.example.i18n.t("Отмена", "Жокко чыгаруу")) } }
        )
    }
}

@Composable
private fun PaymentMethodRow(
    selected: String,
    onSelect: (String) -> Unit,
    cardOn: Boolean,
    cards: List<com.example.data.model.SavedCard>,
    onLink: () -> Unit,
    onSelectCard: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var open by remember { mutableStateOf(false) }
    val isCard = selected == "CARD"
    OutlinedButton(onClick = { open = true }, shape = RoundedCornerShape(14.dp), modifier = modifier.testTag("payment_row")) {
        Icon(if (isCard) Icons.Default.CreditCard else Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(if (isCard) t("Карта", "Карта") else t("Наличные", "Накталай"), maxLines = 1)
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(com.example.i18n.t("Способ оплаты", "Төлөм ыкмасы")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PaymentOption(
                        icon = Icons.Default.Payments,
                        title = com.example.i18n.t("Наличные или QR", "Накталай же QR"),
                        subtitle = t("Наличными водителю или по QR / на его карту по номеру", "Айдоочуга накталай же QR / номери боюнча картасына"),
                        selected = !isCard,
                        enabled = true,
                        tag = "payment_cash"
                    ) { onSelect("CASH"); open = false }
                    // Every linked card is its own choice; with none, one row offers to link the first.
                    cards.takeIf { cardOn }.orEmpty().forEach { card ->
                        PaymentOption(
                            icon = Icons.Default.CreditCard,
                            title = t("Карта •••• ${card.mask}", "Карта •••• ${card.mask}"),
                            subtitle = t("Снимем сразу при заказе", "Буйрутма берерде дароо алынат"),
                            selected = isCard && card.active,
                            enabled = true,
                            tag = "payment_card_${card.id}"
                        ) { if (!card.active) onSelectCard(card.id); onSelect("CARD"); open = false }
                    }
                    if (!cardOn || cards.isEmpty()) PaymentOption(
                        icon = Icons.Default.CreditCard,
                        title = com.example.i18n.t("Банковская карта", "Банк картасы"),
                        subtitle = if (!cardOn) t("Привязка карты появится после подключения платёжной системы", "Картаны байлоо төлөм системасы туташкандан кийин пайда болот")
                        else t("Привяжите карту один раз на странице банка", "Картаны банктын барагында бир жолу байлаңыз"),
                        selected = false,
                        enabled = cardOn,
                        tag = "payment_card"
                    ) { onLink(); open = false }
                    else TextButton(onClick = { onLink(); open = false }, modifier = Modifier.testTag("payment_add_card")) {
                        Text(t("Добавить карту", "Карта кошуу"))
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { open = false }) { Text(com.example.i18n.t("Закрыть", "Жабуу")) } }
        )
    }
}

@Composable
private fun PaymentOption(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        border = if (selected) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier.fillMaxWidth().testTag(tag)
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, contentDescription = null, tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (selected) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}


/** "Заказать эконом": the button names the chosen taxi tariff. */
private fun orderLabel(strings: KgStrings, state: KgTaxiUiState): String {
    val tariff = KgGeoCatalog.taxiTariffs.firstOrNull { it.id == state.selectedTariffId }
    if (state.serviceType != ServiceType.TAXI || tariff == null) return strings.orderRide
    return when (state.language) {
        AppLanguage.RU -> "Заказать ${tariff.nameRu.lowercase()}"
        AppLanguage.KG -> "${tariff.nameKg} чакыруу"
        AppLanguage.EN -> "Order ${tariff.nameEn}"
    }
}

/** "Когда ехать": now or a chosen date and time (up to 30 days ahead). */
@Composable
private fun ScheduleRow(scheduled: Long?, onSet: (Long?) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    fun pick() {
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = scheduled ?: (System.currentTimeMillis() + 60 * 60_000L) }
        android.app.DatePickerDialog(context, { _, y, m, d ->
            android.app.TimePickerDialog(context, { _, h, min ->
                val c = java.util.Calendar.getInstance().apply { set(y, m, d, h, min, 0) }
                val t = c.timeInMillis
                val now = System.currentTimeMillis()
                when {
                    t < now + 30 * 60_000L -> android.widget.Toast.makeText(context, t("Выберите время минимум через 30 минут", "Кеминде 30 мүнөттөн кийинки убакытты тандаңыз"), android.widget.Toast.LENGTH_LONG).show()
                    t > now + 30L * 24 * 3600_000L -> android.widget.Toast.makeText(context, t("Заказать можно не дальше чем на 30 дней", "30 күндөн ары эмес убакытка гана буйрутма берилет"), android.widget.Toast.LENGTH_LONG).show()
                    else -> onSet(t)
                }
            }, cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE), true).show()
        }, cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH)).apply {
            datePicker.minDate = System.currentTimeMillis() - 1000
            datePicker.maxDate = System.currentTimeMillis() + 30L * 24 * 3600_000L
        }.show()
    }
    Surface(
        onClick = { pick() },
        shape = RoundedCornerShape(16.dp),
        color = if (scheduled != null) KgTurquoise.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().testTag("schedule_row")
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Schedule, contentDescription = null, tint = inkTurquoise())
            Spacer(Modifier.width(10.dp))
            Text(
                if (scheduled == null) t("Когда: сейчас", "Качан: азыр") else t("Когда: ${com.example.util.formatDeparture(scheduled)}", "Качан: ${com.example.util.formatDeparture(scheduled)}"),
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            if (scheduled != null) TextButton(onClick = { onSet(null) }) { Text(t("Сейчас", "Азыр")) }
            else Text(t("Запланировать", "Пландоо"), color = inkTurquoise(), fontWeight = FontWeight.Bold)
        }
    }
}

/** Everything optional about the trip, opened from the order bar. The owner can switch items off. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TripOptionsSheet(
    strings: KgStrings,
    state: KgTaxiUiState,
    viewModel: KgTaxiViewModel,
    onForOther: () -> Unit,
    onAddStop: () -> Unit,
    onDismiss: () -> Unit
) {
    var breakdownExpanded by remember { mutableStateOf(false) }
    fun on(key: String) = key !in state.appConfig.hiddenOptions
    val taxi = state.serviceType == ServiceType.TAXI
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp).testTag("order_options_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(t("Пожелания", "Каалоолор"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (taxi && on(OrderOptions.SCHEDULE)) ScheduleRow(scheduled = state.taxiScheduledMillis, onSet = viewModel::setTaxiSchedule)
            if (on(OrderOptions.COMMENT)) DriverCommentRow(comment = state.passengerComment, onChange = viewModel::setPassengerComment)
            if (taxi && on(OrderOptions.SPEED)) {
                // Pickup speed: "Подождать" (cheaper, drivers see it 3 min later) / "Обычно" / "Приоритет" (shown to drivers first).
                Text(t("Скорость подачи", "Жетүү ылдамдыгы"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                run {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = state.pickupSpeed == PickupSpeed.WAIT_AND_SAVE,
                        onClick = { viewModel.setPickupSpeed(PickupSpeed.WAIT_AND_SAVE) },
                        label = { Text(strings.speedWaitSave) },
                        modifier = Modifier.testTag("speed_wait_save")
                    )
                    FilterChip(
                        selected = state.pickupSpeed == PickupSpeed.STANDARD,
                        onClick = { viewModel.setPickupSpeed(PickupSpeed.STANDARD) },
                        label = { Text(strings.speedStandard) },
                        modifier = Modifier.testTag("speed_standard")
                    )
                    FilterChip(
                        selected = state.pickupSpeed == PickupSpeed.PRIORITY,
                        onClick = { viewModel.setPickupSpeed(PickupSpeed.PRIORITY) },
                        label = { Text(strings.speedPriority) },
                        modifier = Modifier.testTag("speed_priority")
                    )
                }
                }
            }
            if (taxi && on(OrderOptions.PREFS)) {
                // Ride Preferences Chips + Split Fare
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = state.preferences.quietRide,
                        onClick = { viewModel.updatePreferences { it.copy(quietRide = !it.quietRide) } },
                        label = { Text(strings.prefQuiet) }
                    )
                    FilterChip(
                        selected = state.preferences.climateAc,
                        onClick = { viewModel.updatePreferences { it.copy(climateAc = !it.climateAc) } },
                        label = { Text(strings.prefClimate) }
                    )
                    FilterChip(
                        selected = state.preferences.luggageHelp,
                        onClick = { viewModel.updatePreferences { it.copy(luggageHelp = !it.luggageHelp) } },
                        label = { Text(strings.prefLuggage) }
                    )
                    FilterChip(
                        selected = state.preferences.petFriendly,
                        onClick = { viewModel.updatePreferences { it.copy(petFriendly = !it.petFriendly) } },
                        label = { Text(strings.prefPet) }
                    )
                }
            }
            if (taxi && on(OrderOptions.ACCESS)) {
                // Special needs: the driver sees them in the order.
                Text(t("Нужна помощь водителя?", "Айдоочунун жардамы керекпи?"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    com.example.util.ACCESSIBILITY_OPTIONS.forEach { (key, label) ->
                        FilterChip(
                            selected = key in state.passengerAccessibility,
                            onClick = { viewModel.togglePassengerAccessibility(key) },
                            label = { Text(t(label, com.example.util.accessibilityKg(key)).substringBefore(" —")) },
                            leadingIcon = if (key == "wheelchair") ({ Icon(Icons.Default.Accessible, contentDescription = null, modifier = Modifier.size(16.dp)) }) else null,
                            modifier = Modifier.testTag("access_$key")
                        )
                    }
                    if (com.example.FeatureFlags.DEMO_EXTRAS) FilterChip(
                        selected = state.splitCount > 1,
                        onClick = { viewModel.setSplitCount(if (state.splitCount >= 4) 1 else state.splitCount + 1) },
                        label = { Text("${strings.splitFare}: ÷${state.splitCount}") },
                        modifier = Modifier.testTag("split_fare_chip")
                    )
                }
            }
            if (on(OrderOptions.OTHER)) OutlinedButton(onClick = onForOther, modifier = Modifier.fillMaxWidth().testTag("book_for_other_option")) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (state.bookingForOther && state.recipientName.isNotBlank()) t("Для: ${state.recipientName}", "Кимге: ${state.recipientName}") else t("Заказать другому человеку", "Башка адамга буйрутма"))
            }
            if (taxi && on(OrderOptions.STOP)) OutlinedButton(onClick = onAddStop, modifier = Modifier.fillMaxWidth().testTag("add_waypoint_button")) {
                Icon(Icons.Default.AddLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (state.waypoints.isEmpty()) t("Добавить остановку по пути", "Жолдо аялдама кошуу") else t("Остановок: ${state.waypoints.size} — добавить ещё", "Аялдамалар: ${state.waypoints.size} — дагы кошуу"))
            }
            if (on(OrderOptions.BREAKDOWN)) {
        // Expandable Transparent Price Breakdown Card
        val pb = state.priceBreakdown
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { breakdownExpanded = !breakdownExpanded }
                        .testTag("price_breakdown_toggle"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(strings.priceBreakdown, style = MaterialTheme.typography.titleSmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = state.displayCurrency.formatSom(pb.finalTotalSom),
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = if (breakdownExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "Toggle breakdown"
                        )
                    }
                }

                AnimatedVisibility(visible = breakdownExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        HorizontalDivider()
                        PriceRow(t("Базовая подача / тариф", "Негизги тариф"), "${pb.baseSom} ${strings.currencySom}")
                        if (pb.distanceSom > 0) PriceRow(t("Километраж / доставка", "Аралык / жеткирүү"), "${pb.distanceSom} ${strings.currencySom}")
                        if (pb.waypointsSom > 0) PriceRow(t("Промежуточные остановки (${state.waypoints.size})", "Аралык аялдамалар (${state.waypoints.size})"), "+${pb.waypointsSom} ${strings.currencySom}", UberAmber)
                        if (pb.meetAndGreetSom > 0) PriceRow(t("Встреча с табличкой (Meet & Greet)", "Тактайча менен тосуп алуу (Meet & Greet)"), "+${pb.meetAndGreetSom} ${strings.currencySom}", UberBlue)
                        if (pb.timeSurchargeSom > 0) PriceRow(t("Ночной / праздничный тариф (+${pb.timeSurchargePercent}%)", "Түнкү / майрамдык тариф (+${pb.timeSurchargePercent}%)"), "+${pb.timeSurchargeSom} ${strings.currencySom}", UberAmber)
                        if (pb.surgeSom > 0) PriceRow(t("Коэффициент спроса (x${state.selectedCity.effectiveSurge})", "Суроо-талап коэффициенти (x${state.selectedCity.effectiveSurge})"), "+${pb.surgeSom} ${strings.currencySom}", UberAmber)
                        if (pb.speedDeltaSom != 0) PriceRow(t("Скорость подачи", "Жетүү ылдамдыгы"), "${if (pb.speedDeltaSom > 0) "+" else ""}${pb.speedDeltaSom} ${strings.currencySom}")
                        if (pb.carpoolDiscountSom > 0) PriceRow(t("Попутчик «Вместе» (-30%)", "«Бирге» жолдош (-30%)"), "-${pb.carpoolDiscountSom} ${strings.currencySom}", UberGreen)
                        if (pb.kgOneDiscountSom > 0) PriceRow(t("Подписка KG Plus (-7% + защита спроса)", "KG Plus жазылуусу (-7% + суроо-талаптан коргоо)"), "-${pb.kgOneDiscountSom} ${strings.currencySom}", UberGreen)
                        if (pb.promoDiscountSom > 0) PriceRow(t("Промокод (-${state.appliedPromoPercent}%)", "Промокод (-${state.appliedPromoPercent}%)"), "-${pb.promoDiscountSom} ${strings.currencySom}", UberGreen)
                        if (pb.bonusUsedSom > 0) PriceRow(t("Списано бонусов", "Бонустар колдонулду"), "-${pb.bonusUsedSom} ${strings.currencySom}", UberGreen)
                        if (FeatureFlags.WALLET && pb.kgPlusCashbackSom > 0) PriceRow(if (state.profile.kgOneActive) t("Кэшбэк KG Plus (10%)", "KG Plus кэшбэги (10%)") else t("Кэшбэк баллами (5%)", "Упай менен кэшбэк (5%)"), t("+${pb.kgPlusCashbackSom} б.", "+${pb.kgPlusCashbackSom} уп."), UberBlue)
                        if (pb.splitCount > 1) PriceRow("Split Fare (÷${pb.splitCount})", t("${pb.perPersonSom} ${strings.currencySom}/чел", "${pb.perPersonSom} ${strings.currencySom}/киши"), UberBlue)

                        // Promo code + Bonus toggle
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = state.promoCodeInput,
                                onValueChange = viewModel::setPromoInput,
                                placeholder = { Text(t("Промокод", "Промокод")) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(onClick = viewModel::applyPromoCode) {
                                Text(strings.apply)
                            }
                        }
                        // Bonus points are off with the wallet.
                        if (FeatureFlags.WALLET) Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${strings.bonusPoints}: ${state.profile.bonusPoints} ${strings.currencySom}")
                            Switch(checked = state.useBonusPoints, onCheckedChange = { viewModel.toggleUseBonusPoints() })
                        }
                    }
                }
            }
        }
            }
            Button(onClick = onDismiss, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().height(50.dp).testTag("order_options_done")) {
                Text(com.example.i18n.t("Готово", "Даяр"), fontWeight = FontWeight.Bold)
            }
        }
    }
}
