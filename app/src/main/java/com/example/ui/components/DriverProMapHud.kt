package com.example.ui.components

import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.i18n.t
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.model.*
import com.example.i18n.KgStrings
import com.example.ui.KgTaxiUiState
import com.example.ui.accountNeedFor
import com.example.ui.theme.*
import com.example.util.ExternalMapNavigator
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.*
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun DriverLineMapCockpit(
    strings: KgStrings,
    state: KgTaxiUiState,
    onToggleOnline: () -> Unit,
    onAcceptOrder: (DriverIncomingOrder) -> Unit,
    onSkipOrder: (DriverIncomingOrder) -> Unit,
    onAdvanceStage: () -> Unit,
    onDeliveryPhoto: (android.net.Uri, () -> Unit) -> Unit = { _, done -> done() },
    onCancelAcceptedOrder: () -> Unit,
    onToggleSurgeMap: () -> Unit,
    onToggleAutoAccept: () -> Unit,
    onToggleHomeFilter: () -> Unit,
    onToggleCoffeeBreak: () -> Unit,
    onAcceptBackToBack: () -> Unit,
    onDeclineBackToBack: () -> Unit,
    onOpenDriverPassengerChat: () -> Unit,
    onSelectCity: (KgCity) -> Unit,
    onOpenEarningsTab: () -> Unit,
    onOpenProTab: () -> Unit,
    onOpenVoiceControl: () -> Unit,
    onOpenElqrDialog: () -> Unit,
    onOpenMeetGreetPlacard: () -> Unit,
    onTriggerSos: () -> Unit,
    onToggleTariff: (String) -> Unit = {},
    onBookPreorder: (String) -> Unit = {},
    onReleasePreorder: (String) -> Unit = {},
    onToggleAlertDay: (Int) -> Unit = {},
    onStartPreorder: (com.example.data.firebase.SharedRide) -> Unit = {},
    onOfferPreorder: (String, Int) -> Unit = { _, _ -> },
    onStartTrip: (List<com.example.data.firebase.SharedRide>) -> Unit = {},
    onTripStep: (com.example.data.firebase.SharedRide) -> Unit = {},
    onCancelWithReason: (String) -> Unit = { onCancelAcceptedOrder() },
    onToggleDemand: () -> Unit = {},
    onToggleLastOrder: () -> Unit = {},
    onToggleHomeMode: () -> Unit = {},
    onAnswerRouteChange: (Boolean) -> Unit = {},
    onSetRadius: (Int) -> Unit = {},
    onSetVoice: (Boolean) -> Unit = {},
    onSetHome: (GeoPoint) -> Unit = {},
    onStartErrand: (GeoPoint) -> Unit = {},
    onSearchPlaces: suspend (String, String) -> List<com.example.data.model.KgPlace> = { _, _ -> emptyList() },
    onSetMinRating: (Double) -> Unit = {},
    onSetMinTripKm: (Int) -> Unit = {},
    onSetDeaf: (Boolean) -> Unit = {},
    onSetTakesDelivery: (Boolean) -> Unit = {},
    onSetTakesPets: (Boolean) -> Unit = {},
    onSetArea: (GeoPoint?, Int) -> Unit = { _, _ -> },
    onOpenIntercityTrips: () -> Unit = {},
    /** Take an order from the list (or as the next one while on a trip). */
    onTakeOrder: (DriverIncomingOrder) -> Unit = onAcceptOrder,
    onLocateMe: (Boolean) -> Unit = {},
    /** One-tap message to the passenger of the current order. */
    onQuickMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    // Find the car once when the screen opens, so the dot is there even before GO.
    LaunchedEffect(Unit) { onLocateMe(false) }
    // Taps on "my location": the automatic search when the screen opens does not count.
    var locateTaps by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    // The arrow button: the map follows the car and turns the way it is heading.
    var headingOn by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // Read every 3 s on the way and every 15 s at other times, so it is never older than driverPosition.
    val headingMe = state.driverGpsPoint ?: state.driverPosition
    val heading = rememberHeading(headingOn, headingMe)
    val toggleHeading = {
        if (!headingOn) onLocateMe(false)
        headingOn = !headingOn
    }
    var showLineSettings by remember { mutableStateOf(false) }
    var showPreorders by remember { mutableStateOf(false) }
    // «Мой рейс»: the pre-order it was opened from. Opens by itself once when a run is already on the way.
    var tripRideId by remember { mutableStateOf<String?>(null) }
    val runningTrip = com.example.data.model.SharedTrip.running(state.driverHistory)
    LaunchedEffect(runningTrip != null) { if (runningTrip != null && tripRideId == null) tripRideId = runningTrip.id }
    var showEarnings by remember { mutableStateOf(false) }
    var showCancelReasons by remember { mutableStateOf(false) }
    var showRadar by remember { mutableStateOf(false) }
    var orderCardHeight by remember { mutableStateOf(0.dp) }
    var offerCardHeight by remember { mutableStateOf(0.dp) }
    // What else stands over the map on an order, measured: the turn banner on top, the next order and SOS above the card.
    var mapHeight by remember { mutableStateOf(0.dp) }
    var turnHeight by remember { mutableStateOf(0.dp) }
    var aboveCardHeight by remember { mutableStateOf(0.dp) }
    var orderCardOpen by remember { mutableStateOf(false) }
    LaunchedEffect(state.driverAcceptedOrder == null) { if (state.driverAcceptedOrder == null) { orderCardHeight = 0.dp; orderCardOpen = false } }
    val hudDensity = androidx.compose.ui.platform.LocalDensity.current
    val underTurn = MAP_TOP_ROW + if (turnHeight > 0.dp) turnHeight + 8.dp else 0.dp
    // The round buttons share the line with SOS, unless something wide stands above SOS.
    val roomForCard = if (mapHeight == 0.dp) androidx.compose.ui.unit.Dp.Infinity
    else mapHeight - underTurn - 58.dp - if (aboveCardHeight > 60.dp) aboveCardHeight + 8.dp else 0.dp
    var declinedNext by remember { mutableStateOf(emptySet<String>()) }
    var sentPhrases by remember(state.driverAcceptedOrder?.id, state.driverOrderStage) { mutableStateOf(emptySet<String>()) }
    // Close to the drop-off, an order that starts near it is offered; 7 seconds to answer.
    val onTheWay = state.driverAcceptedOrder?.takeIf {
        com.example.FeatureFlags.REAL_RIDES && state.driverOrderStage == DriverOrderStage.IN_TRIP &&
            state.driverQueuedNextOrder == null && !state.driverLastOrder
    }?.let { active -> nextOrdersNear(state, active).firstOrNull { it.id !in declinedNext } }
    LaunchedEffect(onTheWay?.id) {
        if (onTheWay != null) {
            com.example.util.SoundAndNotificationManager.playCue(com.example.util.SoundCue.DRIVER_ASSIGNED, state.soundEnabled)
            delay(7_000)
            if ("accept" !in com.example.util.Busy) declinedNext = declinedNext + onTheWay.id
        }
    }

    // Sort incoming offers so home-bound orders appear first when Destination Filter is active
    val targetKey = state.driverHomeTargetDistrict.substringBefore(" /").trim()
    val prioritizedOffers = remember(state.driverIncomingOrders, state.driverHomeFilterEnabled, targetKey) {
        if (state.driverHomeFilterEnabled) {
            state.driverIncomingOrders.sortedByDescending {
                it.dropoffAddress.contains(targetKey, ignoreCase = true) ||
                    it.pickupAddress.contains(targetKey, ignoreCase = true)
            }
        } else {
            state.driverIncomingOrders
        }
    }
    val currentOffer = prioritizedOffers.firstOrNull()

    // Live 10-second offer countdown timer (paused during Coffee Break)
    var offerSecondsLeft by remember(currentOffer?.id, state.driverOnline, state.driverCoffeeBreakActive) { mutableIntStateOf(OFFER_SECONDS) }
    val offerLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val offerContext = androidx.compose.ui.platform.LocalContext.current
    // The window "Поездка завершена" covers the next offer: its ten seconds begin when the window is closed.
    val offerCovered = state.driverPendingPassengerRating != null && !state.driverAutoAccept
    LaunchedEffect(currentOffer?.id, state.driverOnline, state.driverAcceptedOrder?.id, state.driverAutoAccept, state.driverCoffeeBreakActive, offerCovered) {
        // The countdown runs only while the driver can see the offer: with the screen off it must not skip it.
        offerLifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
        if (state.driverOnline && !state.driverCoffeeBreakActive && state.driverAcceptedOrder == null && currentOffer != null && !offerCovered) {
            if (state.driverAutoAccept) {
                delay(1800)
                onAcceptOrder(currentOffer)
                return@repeatOnLifecycle
            }
            offerSecondsLeft = OFFER_SECONDS
            // The next order after a skipped one starts shaking with its own countdown.
            if (com.example.util.DriverWorkPrefs.orderVibration(offerContext) || !state.soundEnabled) com.example.util.SoundAndNotificationManager.startOrderVibration(offerContext, currentOffer.id)
            while (offerSecondsLeft > 0) {
                delay(1000)
                if ("accept" !in com.example.util.Busy) offerSecondsLeft -= 1
            }
            onSkipOrder(currentOffer)
        }
        }
    }

    // The card of the next order stands over the middle of the map: while it is there, the driver is shown above it, if there is room.
    val nextShown = onTheWay != null || (state.driverOrderStage == DriverOrderStage.IN_TRIP && state.driverBackToBackOffer != null)
    val nextCovers = if (nextShown && mapHeight - underTurn - orderCardHeight - aboveCardHeight > 110.dp) aboveCardHeight + 10.dp else 0.dp

    // On the line with nothing to do: the pull-up panel sits at the very bottom.
    val waiting = state.driverOnline && !state.driverCoffeeBreakActive && state.driverAcceptedOrder == null && currentOffer == null

    // A touch on the map above the bottom panel closes the panel.
    var panelHeightPx by remember { mutableStateOf(0) }
    var mapTouches by remember { mutableStateOf(0) }
    Box(
        modifier = modifier.fillMaxSize().onSizeChanged { mapHeight = with(hudDensity) { it.height.toDp() } }.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    val y = event.changes.firstOrNull()?.position?.y
                    if (event.type == androidx.compose.ui.input.pointer.PointerEventType.Press && y != null && y < size.height - panelHeightPx) mapTouches++
                }
            }
        }
    ) {
        // A driver near by is in trouble: a card with "I am coming" and "I cannot".
        DriverHelpWatcher(online = state.driverOnline, me = state.driverGpsPoint, name = state.profile.displayName, car = state.driverCar)
        // 1. FULL-BLEED DRIVER LIVE NAVIGATION MAP (Google Maps or Uber/Yandex Pro Vector Map)
        DriverNavigationMapSurface(
            city = state.selectedCity,
            activeOrder = state.driverAcceptedOrder,
            orderStage = state.driverOrderStage,
            currentOffer = if (state.driverOnline && state.driverAcceptedOrder == null) currentOffer else null,
            showSurgeHeatmap = com.example.FeatureFlags.SURGE_PRICING && (state.showSurgeHeatmap || state.driverOnline),
            darkTheme = com.example.ui.theme.isAppDark(),
            offlineMode = state.offlineMode,
            heat = if (state.driverShowDemand && state.driverAcceptedOrder == null) state.driverDemandPoints else emptyList(),
            navLine = state.driverNavLine.ifEmpty { if (state.driverTripLineOrderId == state.driverAcceptedOrder?.id) state.driverTripLine else emptyList() },
            homeLine = if (state.driverHomeModeOn && state.driverAcceptedOrder == null) state.driverHomeLine else emptyList(),
            home = state.driverHomePoint.takeIf { state.driverHomeModeOn && state.driverAcceptedOrder == null },
            me = state.driverGpsPoint,
            locateTick = state.driverLocateTick,
            locateZoom = locateZoom(locateTaps),
            heading = heading,
            headingFollow = headingMe.takeIf { headingOn },
            driverPos = if (state.driverAcceptedOrder != null) headingMe else null,
            creditBottom = if (waiting) FILTER_PEEK else if (state.driverAcceptedOrder != null) orderCardHeight + nextCovers
                else if (state.driverOnline && currentOffer != null) offerCardHeight + 12.dp else 0.dp,
            coveredTop = underTurn,
            modifier = Modifier.fillMaxSize()
        )

        // 2. FLOATING TOP HUD BAR (Yandex Pro Activity + Uber Earnings Pill + Voice)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                // Left: "Уйти с линии" while on the line (the profile is in the bottom menu, not repeated here).
                // Round red power button; first tap shows "Уйти с линии", second tap goes offline.
                var offlineArmed by remember { mutableStateOf(false) }
                LaunchedEffect(offlineArmed) {
                    if (offlineArmed) { kotlinx.coroutines.delay(3000); offlineArmed = false }
                }
                Row(
                    modifier = Modifier.align(Alignment.CenterStart),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                if (state.driverOnline && state.driverAcceptedOrder == null) {
                    // The round button stays round; after the first tap the label shows under it, the city chip stays in place.
                    Box {
                        Surface(
                            onClick = { if (offlineArmed) { offlineArmed = false; onToggleOnline() } else offlineArmed = true },
                            shape = CircleShape,
                            color = UberRed,
                            shadowElevation = 6.dp,
                            modifier = Modifier.size(44.dp).testTag("driver_hud_go_offline")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.PowerSettingsNew, contentDescription = t("Уйти с линии", "Линиядан чыгуу"), tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                        }
                        if (offlineArmed) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = UberRed,
                                shadowElevation = 4.dp,
                                modifier = Modifier.layout { m, _ -> val p = m.measure(androidx.compose.ui.unit.Constraints()); layout(0, 0) { p.place(0, 50.dp.roundToPx()) } }.testTag("driver_hud_go_offline_hint")
                            ) {
                                Text(
                                    t("Уйти с линии — нажмите ещё раз", "Линиядан чыгуу — дагы бир жолу басыңыз"),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
                // Where the driver is (by GPS): always at the very top edge of the map, next to the power button.
                run {
                    DetectedCityChip(state.selectedCity.name, modifier = Modifier.widthIn(max = 130.dp), onMap = true)
                }
                }

                // Center: "$" — tap and today's earnings appear in its place; tap again to hide.
                // Just the sign, no circle; the earnings show as a small pill.
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { showEarnings = !showEarnings }
                        .animateContentSize()
                        .padding(horizontal = 10.dp, vertical = 2.dp)
                        .testTag("driver_hud_earnings_pill")
                ) {
                    if (showEarnings) {
                        Surface(shape = RoundedCornerShape(16.dp), color = Color.White, shadowElevation = 4.dp) {
                            Text(
                                if (com.example.util.DriverWorkPrefs.hideIncome(androidx.compose.ui.platform.LocalContext.current)) "••• сом"
                                else com.example.i18n.t("${state.driverTodayEarningsSom} сом", "${state.driverTodayEarningsSom} сом"),
                                color = com.example.ui.theme.KgTurquoiseDark,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    } else {
                        Text(
                            "$",
                            color = com.example.ui.theme.KgTurquoiseDark,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Black,
                            style = androidx.compose.ui.text.TextStyle(
                                shadow = androidx.compose.ui.graphics.Shadow(Color.White, blurRadius = 8f)
                            )
                        )
                    }
                }

                // Right: line settings (tariffs and city) and, if switched on, voice control
                Row(
                    modifier = Modifier.align(Alignment.CenterEnd),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (com.example.FeatureFlags.VOICE_COMMANDS) DriverRoundHudButton(
                        onClick = onOpenVoiceControl,
                        modifier = Modifier.testTag("driver_voice_command_button")
                    ) { Icon(Icons.Default.Mic, contentDescription = t("Голосовое управление", "Үн менен башкаруу"), tint = KgTurquoiseDark) }
                    DriverRoundHudButton(
                        onClick = { showLineSettings = true },
                        modifier = Modifier.testTag("driver_line_settings_button")
                    ) { Icon(Icons.Default.Tune, contentDescription = t("Тарифы и город", "Тарифтер жана шаар"), tint = KgTurquoiseDark) }
                }
            }


            // Turn-by-turn: the next manoeuvre, distance to it, and what is left to the target.
            val nav = state.driverNav
            if (state.driverAcceptedOrder != null && nav != null) DriverNavBannerAuto(
                nav, state.driverOrderStage,
                // The card itself says how far the passenger is.
                short = orderCardOpen && state.driverOrderStage != DriverOrderStage.IN_TRIP && mapHeight < 780.dp
            ) { turnHeight = it }
            if (state.driverAcceptedOrder != null) Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val last = state.driverLastOrder
                // "Going home" under the flag: the same switch as on the waiting map.
                var pickHome by remember { mutableStateOf(false) }
                val homeContext = LocalContext.current
                val noUses = t("Сегодня уже включали 2 раза. Попробуйте завтра.", "Бүгүн 2 жолу күйгүздүңүз. Эртең аракет кылыңыз.")
                if (pickHome) MapPointPickerDialog(
                    title = t("Где ваш дом?", "Үйүңүз кайда?"),
                    note = t("Ваш дом здесь", "Үйүңүз ушул жерде"),
                    start = state.driverHomePoint ?: state.selectedCity.center,
                    pinColor = DriverGreen,
                    onPicked = { p -> pickHome = false; onSetHome(p) },
                    onDismiss = { pickHome = false }
                )
                val buttons: @Composable () -> Unit = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (last) Surface(shape = RoundedCornerShape(12.dp), color = Color.White, shadowElevation = 4.dp) {
                            Text(t("Последний заказ", "Акыркы буйрутма"), color = UberRed, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                        }
                        Surface(
                            onClick = onToggleLastOrder,
                            shape = CircleShape,
                            color = if (last) UberRed else Color.White,
                            shadowElevation = 6.dp,
                            modifier = Modifier.size(48.dp).testTag("driver_last_order")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Flag, contentDescription = t("Последний заказ", "Акыркы буйрутма"), tint = if (last) Color.White else UberRed)
                            }
                        }
                    }
                    Surface(
                        onClick = {
                            when {
                                state.driverHomePoint == null -> pickHome = true
                                !state.driverHomeModeOn && state.driverHomeUsesLeft <= 0 -> android.widget.Toast.makeText(homeContext, noUses, android.widget.Toast.LENGTH_LONG).show()
                                else -> onToggleHomeMode()
                            }
                        },
                        shape = CircleShape,
                        color = if (state.driverHomeModeOn) DriverGreen else Color.White,
                        shadowElevation = 6.dp,
                        modifier = Modifier.size(48.dp).testTag("driver_order_go_home")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Home, contentDescription = t("Еду домой", "Үйгө баратам"), tint = if (state.driverHomeModeOn) Color.White else KgTurquoiseDark)
                        }
                    }
                    Surface(
                        onClick = toggleHeading,
                        shape = CircleShape,
                        color = if (headingOn) DriverGreen else Color.White,
                        shadowElevation = 6.dp,
                        modifier = Modifier.size(48.dp).testTag("driver_order_heading")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.NearMe, contentDescription = t("Моё направление", "Менин багытым"), tint = if (headingOn) Color.White else KgTurquoiseDark)
                        }
                    }
                }
                // A tall order panel leaves no room for a column: then the buttons stand in one row, on the left.
                // Not measured yet: a new order's card opens tall.
                val tight = orderCardHeight == 0.dp || mapHeight - underTurn - 168.dp < aboveCardHeight + orderCardHeight + 10.dp
                if (tight) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { buttons() }
                else buttons()
            }

            // Secondary HUD strip: city switch — only before going on the line.
            if (com.example.FeatureFlags.DEMO_EXTRAS && !state.driverOnline && state.driverAcceptedOrder == null) Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Destination Filter Quick Pill ("По пути домой")
                if (com.example.FeatureFlags.DEMO_EXTRAS) {
                Surface(
                    onClick = onToggleHomeFilter,
                    shape = RoundedCornerShape(16.dp),
                    color = if (state.driverHomeFilterEnabled) UberGreen else Color(0xFF141414).copy(alpha = 0.85f),
                    shadowElevation = 3.dp,
                    modifier = Modifier.testTag("driver_hud_home_filter")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Home, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Text(
                            text = if (state.driverHomeFilterEnabled) t("Домой: ${state.driverHomeTargetDistrict}", "Үйгө: ${state.driverHomeTargetDistrict}") else t("По пути", "Жолдо"),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Auto-Accept Toggle Pill (Yandex Pro Автоприём)
                Surface(
                    onClick = onToggleAutoAccept,
                    shape = RoundedCornerShape(16.dp),
                    color = if (state.driverAutoAccept) UberBlue else Color(0xFF141414).copy(alpha = 0.85f),
                    shadowElevation = 3.dp,
                    modifier = Modifier.testTag("driver_hud_auto_accept")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.FlashAuto, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Text(
                            text = if (state.driverAutoAccept) t("Автоприём ВКЛ", "Авто кабыл алуу КҮЙҮК") else t("Автоприём", "Авто кабыл алуу"),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Uber Coffee Break Quick Pill ("Пауза / Кофе")
                Surface(
                    onClick = onToggleCoffeeBreak,
                    shape = RoundedCornerShape(16.dp),
                    color = if (state.driverCoffeeBreakActive) UberAmber else Color(0xFF141414).copy(alpha = 0.85f),
                    shadowElevation = 3.dp,
                    modifier = Modifier.testTag("driver_hud_coffee_break")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Default.LocalCafe,
                            contentDescription = "Coffee Break",
                            tint = if (state.driverCoffeeBreakActive) Color.Black else UberAmber,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (state.driverCoffeeBreakActive) t("Пауза ВКЛ", "Тыныгуу КҮЙҮК") else t("Кофе", "Кофе"),
                            color = if (state.driverCoffeeBreakActive) Color.Black else Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                }

                if (state.driverShiftPass != DriverShiftPass.NONE) {
                    Surface(
                        onClick = onOpenEarningsTab,
                        shape = RoundedCornerShape(16.dp),
                        color = UberGreen
                    ) {
                        Text(
                            text = t("Смена 0%", "Смена 0%"),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                        )
                    }
                }

                // Surge Zones Pill
                Surface(
                    onClick = onToggleSurgeMap,
                    shape = RoundedCornerShape(16.dp),
                    color = UberPurple.copy(alpha = 0.92f),
                    shadowElevation = 3.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.LocalFireDepartment, contentDescription = null, tint = UberAmber, modifier = Modifier.size(14.dp))
                        Text(
                            text = if (com.example.FeatureFlags.SURGE_PRICING) "${state.selectedCity.name} • x${state.selectedCity.surgeMultiplier}" else state.selectedCity.name,
                            color = Color.White,
                            fontFamily = JetBrainsMono,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Quick City Cycle Pill
                Surface(
                    onClick = {
                        val idx = KgGeoCatalog.cities.indexOfFirst { it.name == state.selectedCity.name }
                        val next = KgGeoCatalog.cities[(idx + 1) % KgGeoCatalog.cities.size]
                        onSelectCity(next)
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF141414).copy(alpha = 0.85f)
                ) {
                    Text(
                        text = t("Сменить город ↻", "Шаарды алмаштыруу ↻"),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Preorders: small calendar button on the right side of the map (not during an order or an offer).
        if (com.example.FeatureFlags.REAL_RIDES && state.driverAcceptedOrder == null && !(state.driverOnline && currentOffer != null)) {
            var pickHomeOnMap by remember { mutableStateOf(false) }
            var pickAreaOnMap by remember { mutableStateOf(false) }
            val hudContext = LocalContext.current
            val noHomeUses = t("Сегодня уже включали 2 раза. Попробуйте завтра.", "Бүгүн 2 жолу күйгүздүңүз. Эртең аракет кылыңыз.")
            // One column where it fits under the top row, a little above the middle: easy to reach and clear of GO.
            // On a small phone two short ones, or SOS covers the settings button.
            val twoColumns = mapHeight > 0.dp && mapHeight - MAP_TOP_ROW - 56.dp < IDLE_BUTTONS
            val lowerButtons: @Composable () -> Unit = {
                DriverShortcutButton(Icons.Default.Home, t("Еду домой", "Үйгө баратам"), on = state.driverHomeModeOn, tag = "hud_go_home") {
                    when {
                        state.driverHomePoint == null -> pickHomeOnMap = true
                        !state.driverHomeModeOn && state.driverHomeUsesLeft <= 0 -> android.widget.Toast.makeText(hudContext, noHomeUses, android.widget.Toast.LENGTH_LONG).show()
                        else -> onToggleHomeMode()
                    }
                }
                // My location: finds the car by GPS and moves the map there.
                DriverRoundHudButton(onClick = { locateTaps++; onLocateMe(true) }, modifier = Modifier.size(54.dp).testTag("driver_locate_me")) {
                    Icon(Icons.Default.MyLocation, contentDescription = t("Моё местоположение", "Менин жайгашкан жерим"), tint = UberBlue, modifier = Modifier.size(26.dp))
                }
                DriverShortcutButton(Icons.Default.NearMe, t("Моё направление", "Менин багытым"), on = headingOn, tag = "hud_heading", onClick = toggleHeading)
            }
            Row(
                Modifier.align(Alignment.TopEnd)
                    .padding(top = if (twoColumns) MAP_TOP_ROW else ((mapHeight - IDLE_BUTTONS) * 0.3f).coerceAtLeast(MAP_TOP_ROW), end = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (twoColumns) Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) { lowerButtons() }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    // Help without an order too: a breakdown, a flat tyre, a threat. The dialog only opens here (no alert yet),
                    // so a wrong tap does not wake the park; the alert goes out when the driver calls for help or presses a service.
                    var idleSos by remember { mutableStateOf(false) }
                    if (idleSos) DriverSosDialog(me = state.driverGpsPoint, name = state.profile.displayName, car = state.driverCar, plate = state.driverPlate, city = state.selectedCity.name, onDismiss = { idleSos = false })
                    DriverRoundHudButton(onClick = { idleSos = true }, modifier = Modifier.size(54.dp).testTag("driver_sos_idle_button")) {
                        Icon(Icons.Default.Shield, contentDescription = "SOS", tint = UberRed, modifier = Modifier.size(26.dp))
                    }
                    DriverPreordersFab(state = state, onClick = { showPreorders = true })
                    DriverDemandFab(on = state.driverShowDemand, count = state.driverDemandPoints.size, onClick = onToggleDemand)
                    DriverShortcutButton(Icons.Default.CropFree, t("Мой район", "Менин районум"), on = state.driverArea != null, tag = "hud_area") { pickAreaOnMap = true }
                    if (!twoColumns) lowerButtons()
                }
            }
            if (pickHomeOnMap) {
                MapPointPickerDialog(
                    title = t("Где ваш дом?", "Үйүңүз кайда?"),
                    note = t("Ваш дом здесь", "Үйүңүз ушул жерде"),
                    start = state.driverHomePoint ?: state.selectedCity.center,
                    pinColor = DriverGreen,
                    onPicked = { p -> pickHomeOnMap = false; onSetHome(p) },
                    onDismiss = { pickHomeOnMap = false }
                )
            }
            if (pickAreaOnMap) {
                DriverAreaDialog(
                    area = state.driverArea,
                    me = state.driverGpsPoint ?: state.pickupPoint,
                    onSave = { p, km -> pickAreaOnMap = false; onSetArea(p, km) },
                    onOff = { pickAreaOnMap = false; onSetArea(null, 0) },
                    onDismiss = { pickAreaOnMap = false }
                )
            }
        }

        // 3. FLOATING BOTTOM DRIVER COCKPIT PANEL (3 Authentic States: Offline GO / Live Offer / Active Execution)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(
                    horizontal = if (waiting || state.driverAcceptedOrder != null) 0.dp else 12.dp,
                    vertical = if (waiting || state.driverAcceptedOrder != null) 0.dp else 10.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val activeOrder = state.driverAcceptedOrder
            val queueSpot = com.example.data.firebase.QueueSpots.all.firstOrNull { it.id == state.driverQueueSpotId }
            if (activeOrder == null && state.driverOnline && queueSpot != null) {
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp, modifier = Modifier.testTag("driver_queue_chip")) {
                    Text(
                        t("Очередь: ${queueSpot.nameRu} — вы ${state.driverQueuePosition}-й из ${state.driverQueueSize}", "Кезек: ${queueSpot.nameKg} — сиз ${state.driverQueueSize} ичинен ${state.driverQueuePosition}-сиз"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
            when {
                // STATE C: ACTIVE ORDER STEP-BY-STEP EXECUTION (Yandex Pro / Uber Driver)
                activeOrder != null -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).onSizeChanged { aboveCardHeight = with(hudDensity) { it.height.toDp() } },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val backToBack = state.driverBackToBackOffer
                        if (state.driverOrderStage == DriverOrderStage.IN_TRIP && backToBack != null) {
                            DriverBackToBackBanner(
                                nextOffer = backToBack,
                                onAcceptChain = onAcceptBackToBack,
                                onDeclineChain = onDeclineBackToBack
                            )
                        } else if (onTheWay != null) {
                            DriverBackToBackBanner(
                                nextOffer = onTheWay,
                                onAcceptChain = { onTakeOrder(onTheWay) },
                                onDeclineChain = { declinedNext = declinedNext + onTheWay.id }
                            )
                        } else if (state.driverQueuedNextOrder != null) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = UberGreen,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = t("Следующий заказ в цепочке: ${state.driverQueuedNextOrder.pickupAddress} (+${state.driverQueuedNextOrder.shownSom} с)", "Чынжырдагы кийинки буйрутма: ${state.driverQueuedNextOrder.pickupAddress} (+${state.driverQueuedNextOrder.shownSom} с)"),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                        if (com.example.FeatureFlags.REAL_RIDES && state.driverQueuedNextOrder == null) {
                            val near = nextOrdersNear(state, activeOrder)
                            if (near.isNotEmpty()) DriverRadarChip(t("Следующий рядом (${near.size})", "Жакынкы кийинки буйрутма (${near.size})")) { showRadar = true }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                            var sosServices by remember { mutableStateOf(false) }
                            if (sosServices) DriverSosDialog(me = state.driverGpsPoint, name = state.profile.displayName, car = state.driverCar, plate = state.driverPlate, city = state.selectedCity.name, onDismiss = { sosServices = false })
                            // On its own light plate: red letters straight on the dark map could not be read.
                            Surface(shape = RoundedCornerShape(12.dp), color = Color.White, modifier = Modifier.padding(end = 6.dp)) {
                                Text("SOS", color = UberRed, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                            }
                            DriverRoundHudButton(onClick = { onTriggerSos(); sosServices = true }, modifier = Modifier.testTag("driver_sos_102_button")) {
                                Icon(Icons.Default.Shield, contentDescription = "SOS 112", tint = UberRed)
                            }
                        }
                    }
                    DriverActiveOrderExecutionSheet(
                        order = activeOrder,
                        stage = state.driverOrderStage,
                        waitingSeconds = state.driverOrderWaitingSeconds,
                        unreadMessages = state.driverActiveOrderMessages.drop(state.driverChatSeen).count { it.fromPassenger },
                        sentPhrases = sentPhrases,
                        onQuickMessage = { phrase -> sentPhrases = sentPhrases + phrase; onQuickMessage(phrase) },
                        onAdvanceStage = onAdvanceStage,
                        onDeliveryPhoto = onDeliveryPhoto,
                        onCancelOrder = { showCancelReasons = true },
                        onOpenChat = onOpenDriverPassengerChat,
                        onOpenElqr = onOpenElqrDialog,
                        onOpenMeetGreet = onOpenMeetGreetPlacard,
                        onHeight = { orderCardHeight = it },
                        room = roomForCard,
                        onOpen = { orderCardOpen = it },
                        mapTouches = mapTouches,
                        onHeightPx = { panelHeightPx = it }
                    )
                }

                // STATE B0: ONLINE COFFEE BREAK PAUSE
                state.driverOnline && state.driverCoffeeBreakActive -> {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 12.dp,
                        modifier = Modifier.fillMaxWidth().testTag("driver_coffee_break_sheet")
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Default.LocalCafe, contentDescription = null, tint = UberAmber, modifier = Modifier.size(28.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(t("Пауза «Кофе-брейк»", "Кофе тыныгуусу"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                                    Text(t("Новые заказы приостановлены, статус линии и приоритет сохранены", "Жаңы буйрутмалар токтотулду, линиядагы абалыңыз сакталды"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onToggleOnline, modifier = Modifier.height(48.dp)) {
                                    Text(t("Уйти с линии", "Линиядан чыгуу"), color = UberRed)
                                }
                                Button(
                                    onClick = onToggleCoffeeBreak,
                                    colors = ButtonDefaults.buttonColors(containerColor = UberBlue, contentColor = Color.White),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Text(t("Вернуться к заказам", "Буйрутмаларга кайтуу"), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // STATE B: ONLINE — INCOMING ORDER OFFER CARD WITH 15s COUNTDOWN
                state.driverOnline && currentOffer != null -> {
                    val isHomeMatch = state.driverHomeFilterEnabled && (
                        currentOffer.dropoffAddress.contains(targetKey, ignoreCase = true) ||
                            currentOffer.pickupAddress.contains(targetKey, ignoreCase = true)
                        )
                    Box(Modifier.onSizeChanged { offerCardHeight = with(hudDensity) { it.height.toDp() } }) {
                        DriverIncomingOfferSheet(
                            order = currentOffer,
                            secondsLeft = offerSecondsLeft,
                            isOnTheWayHome = isHomeMatch,
                            autoAcceptOn = state.driverAutoAccept,
                            needSom = state.accountNeedFor(currentOffer),
                            onAccept = { onAcceptOrder(currentOffer) },
                            onSkip = { onSkipOrder(currentOffer) },
                            onGoOffline = onToggleOnline
                        )
                    }
                }

                // STATE A2: ONLINE — waiting for orders. The map stays clean, the tabs stay below.
                state.driverOnline -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (state.driverRadarOrders.isNotEmpty()) DriverRadarChip(t("Все заказы (${state.driverRadarOrders.size})", "Бардык буйрутмалар (${state.driverRadarOrders.size})")) { showRadar = true }
                        if (runningTrip != null) DriverRunPill(runningTrip) { tripRideId = runningTrip.id }
                        DriverSearchingPill(homeMode = state.driverHomeModeOn, onlineMinutes = state.driverOnlineMinutes24h, areaOn = state.driverArea != null, outsideArea = state.driverArea != null && state.driverOutsideArea)
                        DriverFilterPanel(state, onSetRadius, onSetMinTripKm, onSetMinRating, mapTouches) { panelHeightPx = it }
                    }
                }

                // STATE A: OFFLINE — ICONIC BIG ROUND UBER "НА ЛИНИЮ" (GO) BUTTON + DEMAND CARD
                else -> {
                    DriverOfflineGo(state = state, onGoOnline = onToggleOnline) {
                        if (runningTrip != null) DriverRunPill(runningTrip) { tripRideId = runningTrip.id }
                    }
                }
            }
        }

        if (state.driverDeafMode && state.driverOnline && state.driverAcceptedOrder == null && currentOffer != null) {
            DriverOfferFlash(key = currentOffer.id)
        }

        DriverPreordersSidePanel(
            visible = showPreorders,
            state = state,
            onBook = onBookPreorder,
            onRelease = onReleasePreorder,
            onOpenIntercity = { id -> showPreorders = false; com.example.util.DriverNav.intercityOrderId = id },
            onOpenTrip = { ride ->
                showPreorders = false
                tripRideId = ride.id
            },
            onToggleAlertDay = onToggleAlertDay,
            onDismiss = { showPreorders = false }
        )

        tripRideId?.let { id -> state.driverHistory.firstOrNull { it.id == id } }?.let { anchor ->
            com.example.ui.components.DriverPageTheme {
                com.example.ui.screens.DriverTripScreen(
                state = state,
                anchor = anchor,
                onBook = onBookPreorder,
                onRelease = onReleasePreorder,
                onStartSingle = { ride ->
                    tripRideId = null
                    onStartPreorder(ride)
                },
                onStartTrip = onStartTrip,
                onStep = onTripStep,
                onDismiss = { tripRideId = null }
            )}
        }
    }

    if (showCancelReasons) {
        DriverCancelReasonsDialog(
            onPick = { reason ->
                showCancelReasons = false
                onCancelWithReason(reason)
            },
            onDismiss = { showCancelReasons = false }
        )
    }

    if (showRadar) {
        DriverRadarSheet(
            state = state,
            onTake = { o ->
                showRadar = false
                onTakeOrder(o)
            },
            onDismiss = { showRadar = false }
        )
    }

    state.driverRouteRequest?.let { req ->
        DriverRouteRequestDialog(req = req, oldPrice = state.driverAcceptedOrder?.grossFareSom, onAnswer = onAnswerRouteChange)
    }

    if (showLineSettings) {
        DriverLineSettingsSheet(
            state = state,
            onToggleTariff = onToggleTariff,
            onSelectCity = onSelectCity,
            onSetRadius = onSetRadius,
            onSetVoice = onSetVoice,
            onSetHome = onSetHome,
            onStartErrand = onStartErrand,
            onSearchPlaces = onSearchPlaces,
            onSetMinRating = onSetMinRating,
            onSetMinTripKm = onSetMinTripKm,
            onSetDeaf = onSetDeaf,
            onSetTakesDelivery = onSetTakesDelivery,
            onSetTakesPets = onSetTakesPets,
            onSetArea = onSetArea,
            onToggleHomeMode = onToggleHomeMode,
            onToggleLastOrder = onToggleLastOrder,
            onOpenIntercity = { showLineSettings = false; onOpenIntercityTrips() },
            // While waiting on the line these filters are in the panel under the map.
            showFilters = !waiting,
            onDismiss = { showLineSettings = false }
        )
    }
}

@Composable
private fun PulsingGoOnlineButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "go_pulse")
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "go_scale"
    )

    Box(contentAlignment = Alignment.Center) {
        // Outer Uber Blue Radar Halo
        Box(
            modifier = Modifier
                .size(102.dp)
                .scale(pulse)
                .clip(CircleShape)
                .background(UberBlue.copy(alpha = 0.24f))
        )
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = UberBlue,
            shadowElevation = 12.dp,
            modifier = modifier
                .size(86.dp)
                .border(3.dp, Color.White, CircleShape)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "GO",
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 24.sp,
                    letterSpacing = 1.sp
                )
                Text(
                    text = t("НА ЛИНИЮ", "ЛИНИЯГА"),
                    color = Color.White.copy(alpha = 0.9f),
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp
                )
            }
        }
    }
}

/** How long the driver has to take a new order. */
private const val OFFER_SECONDS = 10

/** The top row over the map (the city, the earnings, the settings) with the space around it. */
private val MAP_TOP_ROW = 66.dp
/** The seven round buttons of the waiting map in one column. */
private val IDLE_BUTTONS = 426.dp

/** The part of the "take" button whose time has run out. */
private val TakeSpent = Color(0xFF063D30)

/** Each step of an order has its own colour, so it is known without reading. */
private val SlideTake = Color(0xFF0F6E56)
private val SlideArrive = Color(0xFF185FA5)
private val SlideStart = Color(0xFF534AB7)
private val SlideFinish = Color(0xFF444444)

@Composable
internal fun DriverIncomingOfferSheet(
    order: DriverIncomingOrder,
    secondsLeft: Int,
    isOnTheWayHome: Boolean,
    autoAcceptOn: Boolean,
    needSom: Int?,
    onAccept: () -> Unit,
    onSkip: () -> Unit,
    onGoOffline: () -> Unit
) {
    // The green fill of the "take" button runs out with the time: when it is gone, so is the order.
    val left = remember(order.id) { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(order.id, secondsLeft) {
        left.animateTo(
            ((secondsLeft - 1f) / OFFER_SECONDS).coerceIn(0f, 1f),
            androidx.compose.animation.core.tween(1000, easing = androidx.compose.animation.core.LinearEasing)
        )
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 14.dp,
        modifier = Modifier.fillMaxWidth().testTag("driver_live_offer_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Not wanted: skip it at once, from the very top of the card.
            OutlinedButton(
                onClick = onSkip,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(46.dp).testTag("driver_skip_offer_button")
            ) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(t("Пропустить", "Өткөрүп жиберүү"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }

            if (order.serviceType == com.example.data.model.ServiceType.FOOD) Text(
                t("Есть доставка. Готовы принять и сделать этот заказ?", "Жеткирүү бар. Бул буйрутманы кабыл алып, аткарууга даярсызбы?"),
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = com.example.ui.theme.tealInk
            )
            // Header Badges: Tariff, Payment, Surge, Countdown Seconds
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primary) {
                        Text(
                            text = order.tariffName,
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Text(
                            text = when (order.paymentMethodLabel) {
                                "Наличные или QR" -> t("Наличные или QR", "Накталай же QR")
                                "Оплата по карте" -> t("Оплата по карте", "Карта менен төлөө")
                                else -> order.paymentMethodLabel
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    if (isOnTheWayHome) {
                        Surface(shape = RoundedCornerShape(8.dp), color = UberGreen) {
                            Text(
                                text = t("По пути", "Жолдо"),
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            OrderTags(order)

            // Huge Upfront Net Earnings + Trip Distance/Time (Uber Driver Signature)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = com.example.i18n.t("+${order.shownSom} сом", "+${order.shownSom} сом"),
                            fontFamily = JetBrainsMono,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Black,
                            color = UberGreen
                        )
                        if (order.surgeLabel != null) {
                            Surface(shape = RoundedCornerShape(6.dp), color = UberPurple) {
                                Text(
                                    text = order.surgeLabel,
                                    color = Color.White,
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        // Cash: the big sum is what the passenger hands over, the commission is taken from the driver's account.
                        text = if (order.shownSom > order.upfrontNetEarningsSom) t("Вам после комиссии ${order.upfrontNetEarningsSom} с • ${order.passengerName} ${com.example.data.model.ratingLabel(order.passengerRating, order.passengerTrips)}", "Комиссиядан кийин сизге ${order.upfrontNetEarningsSom} с • ${order.passengerName} ${com.example.data.model.ratingLabel(order.passengerRating, order.passengerTrips)}")
                        else t("Чистыми • Тариф ${order.grossFareSom} с • ${order.passengerName} ${com.example.data.model.ratingLabel(order.passengerRating, order.passengerTrips)}", "Таза • Тариф ${order.grossFareSom} с • ${order.passengerName} ${com.example.data.model.ratingLabel(order.passengerRating, order.passengerTrips)}"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                t("Всего около ${order.pickupEtaMin + order.durationMin} мин", "Баары болжол менен ${order.pickupEtaMin + order.durationMin} мүн"),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("offer_total_time")
            )

            // Clean Route A -> B Timeline
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.TripOrigin, contentDescription = null, tint = UberBlue, modifier = Modifier.size(14.dp))
                    Column {
                        Text(
                            text = t("Подача ${order.pickupEtaMin} мин (${order.pickupDistanceKm} км)", "Жетүү ${order.pickupEtaMin} мүн (${order.pickupDistanceKm} км)"),
                            style = MaterialTheme.typography.labelSmall,
                            color = UberBlue,
                            fontWeight = FontWeight.Bold
                        )
                        Text(order.pickupAddress, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Square, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
                    Column {
                        Text(
                            text = t("Поездка ${order.durationMin} мин (${order.distanceKm} км)", "Сапар ${order.durationMin} мүн (${order.distanceKm} км)"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(order.dropoffAddress, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            order.passengerWishes?.let { w -> DriverWishesNote(w) }

            // One big button: tap anywhere on it to take the order while the time lasts.
            val canTake = needSom == null && "accept" !in com.example.util.Busy
            Box(
                modifier = Modifier.fillMaxWidth().height(OrderSlideHeight).clip(RoundedCornerShape(16.dp))
                    .background(if (needSom == null) TakeSpent else Color.Gray)
                    .clickable(enabled = canTake, role = androidx.compose.ui.semantics.Role.Button, onClick = onAccept)
                    .testTag("driver_accept_${order.id}"),
                contentAlignment = Alignment.Center
            ) {
                if (needSom == null) Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(left.value).background(SlideTake))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if ("accept" in com.example.util.Busy) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        text = when {
                            "accept" in com.example.util.Busy -> t("ПРИНИМАЕМ…", "КАБЫЛ АЛУУДА…")
                            needSom != null -> t("НУЖНО $needSom СОМ НА СЧЁТУ", "ЭСЕПТЕ $needSom СОМ КЕРЕК")
                            autoAcceptOn -> t("АВТО", "АВТО")
                            else -> t("Успейте взять заказ · $secondsLeft с", "Буйрутманы алып калыңыз · $secondsLeft с")
                        },
                        color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black
                    )
                }
            }

        }
    }
}

/** The card of the accepted order: pull the handle down to see more of the map. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DriverActiveOrderExecutionSheet(
    order: DriverIncomingOrder,
    stage: DriverOrderStage,
    waitingSeconds: Int,
    unreadMessages: Int,
    sentPhrases: Set<String>,
    onQuickMessage: (String) -> Unit,
    onAdvanceStage: () -> Unit,
    onCancelOrder: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenElqr: () -> Unit,
    onOpenMeetGreet: () -> Unit,
    onHeight: (androidx.compose.ui.unit.Dp) -> Unit,
    /** How tall the card may get at most; what does not fit is reached by scrolling inside it. */
    room: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp.Infinity,
    onOpen: (Boolean) -> Unit = {},
    mapTouches: Int = 0,
    onHeightPx: (Int) -> Unit = {},
    onDeliveryPhoto: (android.net.Uri, () -> Unit) -> Unit = { _, done -> done() }
) {
    val context = LocalContext.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    // A delivery is handed over with a photo: the camera opens before the order can be finished.
    val advanceNow by androidx.compose.runtime.rememberUpdatedState(onAdvanceStage)
    val photoNow by androidx.compose.runtime.rememberUpdatedState(onDeliveryPhoto)
    val photoFile = remember { java.io.File(java.io.File(context.cacheDir, "delivery").apply { mkdirs() }, "delivery.jpg") }
    val photoUri = remember { runCatching { androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile) }.getOrDefault(android.net.Uri.EMPTY) }
    val takePhoto = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.TakePicture()) { taken ->
        if (taken) photoNow(photoUri) { advanceNow() }
    }
    val askCamera = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) takePhoto.launch(photoUri)
    }
    val needsPhoto = order.serviceType == com.example.data.model.ServiceType.FOOD && stage == DriverOrderStage.IN_TRIP
    val handOver = {
        if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) takePhoto.launch(photoUri)
        else askCamera.launch(android.Manifest.permission.CAMERA)
    }
    // Into the customer's hands only: the customer says the code from their screen, then the photo.
    var askCode by remember(order.id) { mutableStateOf(false) }
    if (askCode) DeliveryCodeDialog(order.passengerPin, onDismiss = { askCode = false }) { askCode = false; handOver() }
    var open by rememberSaveable(order.id, stage) { mutableStateOf(true) }
    LaunchedEffect(open) { onOpen(open) }
    var dragged by remember { mutableStateOf(0f) }
    // The panel lowers itself a few seconds after a new step starts; a touch on the handle lifts it again.
    LaunchedEffect(order.id, stage) { kotlinx.coroutines.delay(6000); open = false }
    val touchesAtStart = remember(order.id, stage) { mapTouches }
    LaunchedEffect(mapTouches) { if (mapTouches != touchesAtStart) open = false }
    var showNavigators by remember(order.id, stage) { mutableStateOf(false) }
    var showPhrases by remember(order.id, stage) { mutableStateOf(false) }
    val toPickup = stage != DriverOrderStage.IN_TRIP
    val navDestination = if (stage == DriverOrderStage.EN_ROUTE_TO_PICKUP) order.pickupPoint else order.dropoffPoint
    val navAddress = if (stage == DriverOrderStage.EN_ROUTE_TO_PICKUP) order.pickupAddress else order.dropoffAddress
    val freeLimit = if (!order.meetAndGreetSign.isNullOrBlank()) 45 * 60 else FREE_WAIT_SECONDS
    // The clock goes on also while the car stands: the arrival time must never be in the past.
    var clockTick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(20_000); clockTick++ } }
    val pickupClock = remember(order.pickupEtaMin, clockTick) { clockIn(order.pickupEtaMin) }
    val pickupNote = when (stage) {
        DriverOrderStage.EN_ROUTE_TO_PICKUP -> t("${order.pickupEtaMin} мин · ${order.pickupDistanceKm} км • к $pickupClock", "${order.pickupEtaMin} мүн · ${order.pickupDistanceKm} км • саат $pickupClock")
        DriverOrderStage.WAITING_AT_PICKUP -> String.format(Locale.US, "%02d:%02d", waitingSeconds / 60, waitingSeconds % 60)
        DriverOrderStage.IN_TRIP -> ""
    }
    // The arrival time is fixed when the trip starts, not moved with every redraw.
    val arrival = remember(order.id, stage) { clockIn(order.durationMin) }
    val dropoffNote = if (toPickup) t("потом ${order.durationMin} мин · ${order.distanceKm} км", "андан кийин ${order.durationMin} мүн · ${order.distanceKm} км")
    else t("${order.durationMin} мин · ${order.distanceKm} км • к $arrival", "${order.durationMin} мүн · ${order.distanceKm} км • саат $arrival")

    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = BottomSheetDefaults.ContainerColor,
        shadowElevation = 14.dp,
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { onHeight(with(density) { it.height.toDp() }); onHeightPx(it.height) }
            .testTag("driver_active_execution_card")
    ) {
        Column(Modifier.animateContentSize().padding(bottom = 20.dp)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { dragged += it },
                        onDragStarted = { dragged = 0f },
                        onDragStopped = { if (dragged < -6f) open = true else if (dragged > 6f) open = false }
                    )
                    .clickable { open = !open }
                    .testTag("driver_order_handle")
            ) {
                Box(Modifier.size(width = 32.dp, height = 4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant))
            }

            if (!open) Text(
                (if (toPickup) order.pickupAddress else order.dropoffAddress) + (if (toPickup && pickupNote.isNotBlank()) " • $pickupNote" else ""),
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clickable { open = true }.testTag("driver_order_summary")
            )
            if (open) Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // 136 dp: the handle, the slide and the space around them.
                    .heightIn(max = minOf((LocalConfiguration.current.screenHeightDp * 0.5f).dp, (room - 136.dp).coerceAtLeast(120.dp)))
                    .nestedScroll(rememberPullPanel { open = it })
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (stage == DriverOrderStage.IN_TRIP) {
                    // On the way with the passenger: nothing but the navigator, so the road stays visible.
                } else if (!open) {
                    // Closed: only where the driver is going now.
                    if (!toPickup) DriverPointRow(t("Б", "Б"), order.dropoffAddress, dropoffNote)
                } else {
                    DriverPointRow(t("А", "А"), order.pickupAddress, pickupNote)
                    DriverPointRow(t("Б", "Б"), order.dropoffAddress, dropoffNote)
                    DriverInfoRow(
                        Icons.Default.Payments,
                        when (order.paymentMethodLabel) {
                            "Наличные или QR" -> t("Наличные или QR", "Накталай же QR")
                            "Оплата по карте" -> t("Оплата по карте", "Карта менен төлөө")
                            else -> order.paymentMethodLabel
                        }
                    )
                    HorizontalDivider(Modifier.padding(start = 42.dp))
                    DriverInfoRow(Icons.Default.Person, order.passengerName, com.example.data.model.ratingLabel(order.passengerRating, order.passengerTrips))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = RoundedCornerShape(10.dp), color = com.example.ui.theme.tealInk.copy(alpha = 0.12f)) {
                            Text(order.tariffName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = com.example.ui.theme.tealInk, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                        }
                        Spacer(Modifier.weight(1f))
                        Text(t(com.example.i18n.t("+${order.shownSom} сом", "+${order.shownSom} сом"), com.example.i18n.t("+${order.shownSom} сом", "+${order.shownSom} сом")), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = UberGreen)
                    }
                }
                order.passengerWishes?.let { w -> DriverWishesNote(w) }

                Surface(
                    onClick = { com.example.util.DriverWorkPrefs.navigator(context).let { chosen ->
                            if (chosen.isEmpty()) showNavigators = !showNavigators
                            else ExternalMapNavigator.openTurnByTurnNavigation(context = context, destination = navDestination, label = navAddress, preferredProvider = chosen)
                        } },
                    shape = RoundedCornerShape(14.dp),
                    color = KgTurquoiseDark,
                    contentColor = Color.White,
                    modifier = Modifier.fillMaxWidth().testTag("driver_nav_row")
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Default.Navigation, contentDescription = null)
                        Column(Modifier.weight(1f)) {
                            Text(t("Навигатор", "Навигатор"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                t("до: ${navAddress.substringBefore(",")}", "чейин: ${navAddress.substringBefore(",")}"),
                                style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(if (showNavigators) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, contentDescription = null)
                    }
                }
                if (showNavigators) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("2GIS" to "2GIS", "YANDEX" to "Яндекс", "GOOGLE" to "Google").forEach { (prov, title) ->
                        OutlinedButton(
                            onClick = {
                                ExternalMapNavigator.openTurnByTurnNavigation(
                                    context = context,
                                    destination = navDestination,
                                    label = navAddress,
                                    preferredProvider = prov
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp),
                            modifier = Modifier.weight(1f).testTag("driver_nav_${prov.lowercase()}")
                        ) { Text(title, maxLines = 1) }
                    }
                }

            // Waiting Timer + Passenger 4-Digit PIN Verification during Stage 2
            if (stage == DriverOrderStage.WAITING_AT_PICKUP) {
                val freeLimit = if (!order.meetAndGreetSign.isNullOrBlank()) 45 * 60 else FREE_WAIT_SECONDS
                val left = (freeLimit - waitingSeconds).coerceAtLeast(0)
                val paidMin = ((waitingSeconds - freeLimit).coerceAtLeast(0) + 59) / 60
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (paidMin > 0) UberRed.copy(alpha = 0.14f) else UberGreen.copy(alpha = 0.14f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = if (paidMin > 0) t("Платное ожидание", "Акы төлөнүүчү күтүү") else t("Бесплатное ожидание", "Акысыз күтүү"),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (paidMin > 0) UberRed else UberGreen,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (paidMin > 0) com.example.i18n.t("+${paidMin * 8} сом", "+${paidMin * 8} сом") else String.format(Locale.US, "%02d:%02d", left / 60, left % 60),
                                fontFamily = JetBrainsMono,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                color = if (paidMin > 0) UberRed else UberGreen
                            )
                        }
                    }
                    if (order.serviceType != com.example.data.model.ServiceType.FOOD) Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(t("PIN сверка", "PIN текшерүү"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f))
                            Text(order.passengerPin, fontFamily = JetBrainsMono, fontSize = 18.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                }
            }

            // How the PIN check works, so both sides understand it the same way.
            if (stage == DriverOrderStage.WAITING_AT_PICKUP && order.serviceType != com.example.data.model.ServiceType.FOOD) {
                Text(
                    t("PIN-код помогает водителю и пассажиру убедиться, что они нашли друг друга", "PIN-код айдоочу менен жүргүнчүгө бири-бирин туура тапканын ырастоого жардам берет"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("pin_hint_driver")
                )
            }

                if (open) {
                    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                        Column {
                            // With no unread messages the ready phrases open first: one tap and it is sent.
                            DriverActionRow(Icons.Default.Chat, t("Сообщение", "Билдирүү"), tag = "driver_open_passenger_chat_button", badge = unreadMessages) {
                                if (unreadMessages > 0 || !toPickup) onOpenChat() else showPhrases = !showPhrases
                            }
                            if (showPhrases && toPickup) Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AssistChip(onClick = onOpenChat, label = { Text(t("Открыть чат", "Чатты ачуу")) }, modifier = Modifier.testTag("driver_open_chat_chip"))
                                driverQuickPhrases(waiting = stage != DriverOrderStage.EN_ROUTE_TO_PICKUP).forEach { phrase ->
                                    val sent = phrase in sentPhrases
                                    AssistChip(onClick = { if (!sent) onQuickMessage(phrase) }, label = { Text(if (sent) "✓ $phrase" else phrase) })
                                }
                            }
                            if (order.passengerPhone.isNotBlank()) {
                                DriverActionRow(Icons.Default.Call, t("Звонок", "Чалуу"), tag = "driver_call_passenger_button") {
                                    runCatching {
                                        context.startActivity(
                                            android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:${order.passengerPhone}"))
                                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                }
                            }
                            // ELQR payment needs online payments; passengers pay cash or by transfer now.
                            if (com.example.FeatureFlags.ONLINE_PAYMENTS) DriverActionRow(Icons.Default.QrCode2, "ELQR", tag = "driver_show_elqr_button", onClick = onOpenElqr)
                            if (!order.meetAndGreetSign.isNullOrBlank()) DriverActionRow(Icons.Default.Badge, t("Табличка", "Тактайча"), tag = "driver_meet_greet_button", onClick = onOpenMeetGreet)
                            // The only "cancel": inside the pulled-up panel, under the call. While the passenger still has free
                            // waiting time it is not offered; once the trip has started only the driver can stop it.
                            if (stage != DriverOrderStage.WAITING_AT_PICKUP || waitingSeconds >= freeLimit) {
                                DriverActionRow(
                                    Icons.Default.Close,
                                    if ("cancel" in com.example.util.Busy) t("Отменяем…", "Жокко чыгарылууда…") else t("Отменить заказ", "Буйрутманы жокко чыгаруу"),
                                    tag = "driver_cancel_order_button", color = UberRed
                                ) { if ("cancel" !in com.example.util.Busy) onCancelOrder() }
                            }
                        }
                    }
                }
            }

            val (ctaText, ctaColor) = when (stage) {
                DriverOrderStage.EN_ROUTE_TO_PICKUP -> t("На месте", "Жеттим") to SlideArrive
                DriverOrderStage.WAITING_AT_PICKUP -> t("Поехали", "Кеттик") to SlideStart
                DriverOrderStage.IN_TRIP -> t("Завершить (+${order.shownSom} с)", "Аяктоо (+${order.shownSom} с)") to SlideFinish
            }
            SwipeToConfirmSlider(
                text = ctaText,
                containerColor = ctaColor,
                onConfirmed = {
                    if (!needsPhoto) onAdvanceStage()
                    // An order without a code (made by an older app) goes straight to the photo.
                    else if (order.passengerPin.length == 4 && order.passengerPin.all { it.isDigit() }) askCode = true
                    else handOver()
                },
                busy = "stage" in com.example.util.Busy,
                autoSince = com.example.util.DriverNav.arrivingSince.takeIf { stage == DriverOrderStage.EN_ROUTE_TO_PICKUP },
                autoMs = com.example.util.DriverNav.ARRIVE_SLIDE_MS,
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp).testTag("driver_complete_order_button")
            )
        }
    }
}

/**
 * The pickup point on the way to the passenger, laid out as the owner drew it: a red hint over the
 * address, a red pin, and "Уточнить" under the pin. Both ask the passenger where exactly to wait.
 */
@Composable
internal fun DriverPickupBlock(address: String, note: String, sentPhrases: Set<String>, onSend: (String) -> Unit) {
    val question = t("Где вас ждать? Напишите, пожалуйста, ориентир.", "Сизди кайда күтөйүн? Белги болчу жерди жазып коюңузчу.")
    val sent = question in sentPhrases
    val ask = { if (!sent) onSend(question) }
    val red = Color(0xFFC62828)
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Default.TripOrigin, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (sent) t("✓ Спросили пассажира", "✓ Жүргүнчүдөн суралды") else t("Уточните, где ждёт пассажир", "Жүргүнчү кайда күтүп жатканын тактаңыз"),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (sent) UberGreen else red
                )
                Text(address, style = MaterialTheme.typography.bodyLarge, maxLines = 2)
                if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = ask, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.PushPin, contentDescription = t("Спросить, где ждать", "Кайда күтөрүн суроо"), tint = red, modifier = Modifier.size(24.dp))
                }
                Surface(
                    onClick = ask,
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.testTag("driver_ask_where_button")
                ) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(if (sent) Icons.Default.Check else Icons.Default.Place, contentDescription = null, modifier = Modifier.size(15.dp))
                        Text(if (sent) t("Спросили", "Суралды") else t("Уточнить", "Тактоо"), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** An address with its letter, and the time on the right. */
@Composable
private fun DriverPointRow(letter: String, address: String, note: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.size(28.dp).border(2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) { Text(letter, fontWeight = FontWeight.Bold) }
        Text(address, style = MaterialTheme.typography.bodyLarge, maxLines = 2, modifier = Modifier.weight(1f))
        if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun DriverInfoRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, note: String = "") {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.padding(horizontal = 2.dp).size(24.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun DriverActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    tag: String,
    badge: Int = 0,
    color: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).testTag(tag).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge, color = color, modifier = Modifier.weight(1f))
        if (badge > 0) Badge(containerColor = UberRed, contentColor = Color.White, modifier = Modifier.testTag("driver_chat_badge")) { Text("$badge") }
    }
}

/** The driver's map on Google Maps. */
@Composable
private fun GoogleDriverLayer(
    city: KgCity,
    pins: List<OsmPin>,
    line: List<GeoPoint>,
    lineColor: Int,
    fitTo: List<GeoPoint>,
    me: GeoPoint?,
    follow: GeoPoint?,
    showSurgeHeatmap: Boolean,
    darkTheme: Boolean,
    heat: List<GeoPoint>,
    locateTick: Int,
    locateZoom: Double,
    coveredTop: androidx.compose.ui.unit.Dp,
    creditBottom: androidx.compose.ui.unit.Dp,
    modifier: Modifier
) {
    val camState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng(city.center.lat, city.center.lng), 13.5f)
    }
    LaunchedEffect(city.name) {
        if (fitTo.isEmpty() && follow == null) camState.position = CameraPosition.fromLatLngZoom(LatLng(city.center.lat, city.center.lng), 13.5f)
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    // On a low phone the card may leave almost nothing: the map keeps a little room anyway.
    val freeHeight = size.height / density - coveredTop.value - creditBottom.value
    // The whole order (A and B) in view when it appears, in the free part of the map.
    LaunchedEffect(fitTo, size, coveredTop, creditBottom, follow == null) {
        if (follow != null || fitTo.size < 2) return@LaunchedEffect
        val stand = standFor(fitTo, size.width / density, freeHeight, side = 40f, top = 54f, bottom = 16f) ?: return@LaunchedEffect
        camState.animate(com.google.android.gms.maps.CameraUpdateFactory.newLatLngZoom(LatLng(stand.center.lat, stand.center.lng), stand.zoom.toFloat()), 600)
    }
    // The "my location" button: first tap finds the phone, the second zooms in.
    LaunchedEffect(locateTick) {
        val p = me
        if (locateTick > 0 && p != null) {
            camState.animate(com.google.android.gms.maps.CameraUpdateFactory.newLatLngZoom(LatLng(p.lat, p.lng), locateZoom.toFloat()), 700)
        }
    }
    // Navigation: the map stays on the driver.
    LaunchedEffect(follow, coveredTop, creditBottom) {
        val p = follow ?: return@LaunchedEffect
        camState.animate(com.google.android.gms.maps.CameraUpdateFactory.newLatLngZoom(LatLng(p.lat, p.lng), 17f), 600)
    }
    GoogleMap(
        modifier = modifier.onSizeChanged { size = it },
        cameraPositionState = camState,
        // What stands over the map: its middle and Google's name are in the part that is seen.
        contentPadding = if (freeHeight > 60f) PaddingValues(top = coveredTop, bottom = creditBottom) else PaddingValues(bottom = creditBottom),
        properties = MapProperties(isTrafficEnabled = true, mapStyleOptions = googleMapStyle(darkTheme)),
        uiSettings = MapUiSettings(zoomControlsEnabled = false, compassEnabled = false, mapToolbarEnabled = false)
    ) {
        if (showSurgeHeatmap) {
            city.activeSurgeZones.forEach { z ->
                Circle(
                    center = LatLng(z.center.lat, z.center.lng),
                    radius = z.radiusKm * 750.0,
                    fillColor = UberPurple.copy(alpha = 0.24f),
                    strokeColor = UberPurple,
                    strokeWidth = 2f
                )
            }
        }
        heat.forEach { h ->
            Circle(
                center = LatLng(h.lat, h.lng),
                radius = 350.0,
                fillColor = Color(0xFFFF9800).copy(alpha = 0.22f),
                strokeColor = Color.Transparent,
                strokeWidth = 0f
            )
        }
        if (line.size >= 2) Polyline(points = line.map { LatLng(it.lat, it.lng) }, color = Color(lineColor), width = 14f)
        pins.forEachIndexed { i, pin -> GooglePin(context, pin, i) }
    }
}

@Composable
private fun DriverNavigationMapSurface(
    city: KgCity,
    activeOrder: DriverIncomingOrder?,
    orderStage: DriverOrderStage,
    currentOffer: DriverIncomingOrder?,
    showSurgeHeatmap: Boolean,
    darkTheme: Boolean,
    offlineMode: Boolean,
    heat: List<GeoPoint> = emptyList(),
    navLine: List<GeoPoint> = emptyList(),
    driverPos: GeoPoint? = null,
    /** What covers the map: the card below, the top row and the turn above. */
    creditBottom: androidx.compose.ui.unit.Dp = 0.dp,
    coveredTop: androidx.compose.ui.unit.Dp = 0.dp,
    homeLine: List<GeoPoint> = emptyList(),
    home: GeoPoint? = null,
    me: GeoPoint? = null,
    locateTick: Int = 0,
    locateZoom: Double = 16.0,
    heading: Float? = null,
    headingFollow: GeoPoint? = null,
    modifier: Modifier = Modifier
) {
    val targetOrder = activeOrder ?: currentOffer
    // The same marks on both maps.
    val pins = buildList {
        if (targetOrder != null) {
            add(OsmPin(targetOrder.pickupPoint, "A", 0xFF0097A7.toInt(), t("Подача: ${targetOrder.pickupAddress}", "Отургузуу: ${targetOrder.pickupAddress}")))
            add(OsmPin(targetOrder.dropoffPoint, "B", 0xFF1F2D30.toInt(), t("Куда: ${targetOrder.dropoffAddress}", "Кайда: ${targetOrder.dropoffAddress}")))
        }
        if (driverPos != null) add(OsmPin(driverPos, "", 0xFF2962FF.toInt(), t("Вы здесь", "Сиз бул жердесиз"), small = true))
        if (targetOrder == null && home != null) {
            add(OsmPin(home, "Д", 0xFF2F7A5B.toInt(), t("Дом", "Үй")))
        }
        // The driver's own dot is always there once the phone has found where it is.
        if (driverPos == null && me != null) add(OsmPin(me, "", 0xFF2962FF.toInt(), t("Вы здесь", "Сиз бул жердесиз"), small = true))
    }
    val showHome = targetOrder == null && homeLine.size >= 2
    val homeWay = if (showHome) homeLine else emptyList()
    val line = if (navLine.size >= 2) navLine else if (targetOrder != null) listOf(targetOrder.pickupPoint, targetOrder.dropoffPoint) else homeLine
    val lineColor = if (orderStage == DriverOrderStage.IN_TRIP) 0xFF05944F.toInt() else if (showHome) 0xFF2F7A5B.toInt() else 0xFF0097A7.toInt()
    // The whole road home is shown once; later position updates do not move the map again.
    val fitTo = remember(targetOrder?.id, showHome, home) { targetOrder?.let { listOf(it.pickupPoint, it.dropoffPoint) } ?: homeWay }
    // A new order is shown whole, even to a driver whose map turns with the road.
    val follow = driverPos ?: headingFollow.takeIf { currentOffer == null }
    // The order is over or the offer is gone: the map comes back to the driver.
    var backTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(fitTo.isEmpty(), follow == null, me != null) {
        if (fitTo.isEmpty() && follow == null && me != null) {
            delay(400)
            backTick++
        }
    }
    // An offered order stays whole on the map, even when the phone has just found the driver.
    var placeTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(locateTick, backTick) { if (locateTick + backTick > 0 && currentOffer == null) placeTick++ }
    val hasValidMapsKey = remember {
        BuildConfig.MAPS_API_KEY.isNotBlank() &&
            !BuildConfig.MAPS_API_KEY.contains("YOUR_GOOGLE_MAPS_API_KEY")
    }
    val noRealMap = com.example.util.RealMap.shown.missing(offlineMode)
    if (hasValidMapsKey && !noRealMap) {
        GoogleDriverLayer(
            city = city, pins = pins, line = line, lineColor = lineColor, fitTo = fitTo, me = me, follow = follow,
            showSurgeHeatmap = showSurgeHeatmap, darkTheme = darkTheme, heat = heat, locateTick = placeTick, locateZoom = locateZoom,
            coveredTop = coveredTop, creditBottom = creditBottom, modifier = modifier
        )
    } else if (!noRealMap) {
        // Free real street map (OpenStreetMap) when there is no Google Maps key.
        OsmMapLayer(
            center = city.center,
            centerKey = city.name,
            pins = pins,
            // With navigation: the real road route with turns; otherwise a simple A→B line.
            route = line,
            routeColor = lineColor,
            darkTheme = darkTheme,
            fitTo = fitTo,
            bottomCovered = !showHome,
            onTap = null,
            modifier = modifier,
            heat = heat,
            follow = follow,
            heading = heading,
            creditBottom = creditBottom,
            recenterTick = placeTick,
            recenterTo = me,
            recenterZoom = locateZoom
        )
    } else {
        // High-Craft Uber Driver / Yandex Pro Vector Navigation Map Canvas
        val bgBase = if (darkTheme) Color(0xFF141820) else Color(0xFFEAF0F6)
        val roadMinor = if (darkTheme) Color(0xFF232B38) else Color(0xFFFFFFFF)
        val roadMajor = if (darkTheme) Color(0xFF2F3A4D) else Color(0xFFD6E0EC)
        val blockFill = if (darkTheme) Color(0xFF1A202B) else Color(0xFFDFE7F0)
        val parkFill = if (darkTheme) Color(0xFF172E26) else Color(0xFFCDEBD7)

        val pulseAnim = rememberInfiniteTransition(label = "driver_radar")
        val radarRadius by pulseAnim.animateFloat(
            initialValue = 18f,
            targetValue = 46f,
            animationSpec = infiniteRepeatable(tween(1500), RepeatMode.Restart),
            label = "radar"
        )

        Box(modifier = modifier.background(bgBase)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Urban blocks & parks (Ala-Too / Oak Park / Bishkek grid style)
                drawRect(color = parkFill, topLeft = Offset(w * 0.08f, h * 0.14f), size = androidx.compose.ui.geometry.Size(w * 0.28f, h * 0.16f))
                drawRect(color = blockFill, topLeft = Offset(w * 0.42f, h * 0.20f), size = androidx.compose.ui.geometry.Size(w * 0.48f, h * 0.18f))
                drawRect(color = parkFill, topLeft = Offset(w * 0.60f, h * 0.46f), size = androidx.compose.ui.geometry.Size(w * 0.30f, h * 0.14f))

                // Street grid
                for (i in 1..7) {
                    val y = h * i / 8f
                    drawLine(roadMinor, Offset(0f, y), Offset(w, y), strokeWidth = if (i == 3 || i == 5) 14f else 6f)
                }
                for (i in 1..5) {
                    val x = w * i / 6f
                    drawLine(roadMinor, Offset(x, 0f), Offset(x, h), strokeWidth = if (i == 2 || i == 4) 14f else 6f)
                }
                // Major avenue diagonal (Chui / Aitmatov style)
                drawLine(roadMajor, Offset(0f, h * 0.38f), Offset(w, h * 0.32f), strokeWidth = 20f)
                drawLine(roadMajor, Offset(w * 0.34f, 0f), Offset(w * 0.42f, h), strokeWidth = 18f)

                // Glowing Yandex Pro / Uber Purple Surge Demand Zones
                if (showSurgeHeatmap) {
                    val zoneOffsets = listOf(
                        Offset(w * 0.30f, h * 0.34f) to 110f,
                        Offset(w * 0.72f, h * 0.30f) to 95f,
                        Offset(w * 0.56f, h * 0.48f) to 85f
                    )
                    zoneOffsets.forEach { (center, rad) ->
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(UberPurple.copy(alpha = 0.44f), UberPurple.copy(alpha = 0.10f), Color.Transparent),
                                center = center,
                                radius = rad
                            ),
                            radius = rad,
                            center = center
                        )
                    }
                }

                // Active / Offer Route Line on Map
                val driverPos = Offset(w * 0.46f, h * 0.42f)
                val pickupPos = Offset(w * 0.28f, h * 0.28f)
                val dropoffPos = Offset(w * 0.78f, h * 0.34f)

                val focusOrder = activeOrder ?: currentOffer
                if (focusOrder != null) {
                    val routeColor = if (activeOrder != null && orderStage == DriverOrderStage.IN_TRIP) UberGreen else UberBlue
                    val path = Path().apply {
                        if (activeOrder != null && orderStage == DriverOrderStage.IN_TRIP) {
                            moveTo(driverPos.x, driverPos.y)
                            quadraticTo(w * 0.62f, h * 0.28f, dropoffPos.x, dropoffPos.y)
                        } else {
                            moveTo(driverPos.x, driverPos.y)
                            quadraticTo(w * 0.36f, h * 0.34f, pickupPos.x, pickupPos.y)
                            quadraticTo(w * 0.52f, h * 0.22f, dropoffPos.x, dropoffPos.y)
                        }
                    }
                    drawPath(path = path, color = routeColor, style = Stroke(width = 11f, cap = StrokeCap.Round))
                    drawCircle(color = UberBlue, radius = 12f, center = pickupPos)
                    drawCircle(color = Color.White, radius = 5f, center = pickupPos)
                    drawCircle(color = Color.Black, radius = 12f, center = dropoffPos)
                    drawCircle(color = UberGreen, radius = 5f, center = dropoffPos)
                }

                // Driver GPS Navigation Chevron Puck + Pulse
                drawCircle(
                    color = UberBlue.copy(alpha = (1f - radarRadius / 48f).coerceIn(0f, 0.35f)),
                    radius = radarRadius,
                    center = driverPos
                )
                drawCircle(color = Color.White, radius = 19f, center = driverPos)
                drawCircle(color = UberBlue, radius = 15f, center = driverPos)
                val arrow = Path().apply {
                    moveTo(driverPos.x, driverPos.y - 9f)
                    lineTo(driverPos.x + 7f, driverPos.y + 6f)
                    lineTo(driverPos.x, driverPos.y + 2f)
                    lineTo(driverPos.x - 7f, driverPos.y + 6f)
                    close()
                }
                drawPath(arrow, color = Color.White)
            }
        }
    }
}


/** Driver is on the line and waiting: nothing else on screen, so it is easy to use while driving. */
/** Round white button for the top bar. */
@Composable
private fun DriverShortcutButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean, tag: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = if (on) DriverGreen else Color.White, shadowElevation = 6.dp, modifier = Modifier.size(50.dp).testTag(tag)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, tint = if (on) Color.White else KgTurquoiseDark, modifier = Modifier.size(26.dp))
        }
    }
}

@Composable
private fun DriverRoundHudButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = Color.White, shadowElevation = 6.dp, modifier = modifier.size(46.dp)) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

/** The way back to «Мой рейс» while passengers of an intercity run are being carried. */
@Composable
private fun DriverRunPill(run: com.example.data.firebase.SharedRide, onOpen: () -> Unit) {
    Surface(onClick = onOpen, shape = RoundedCornerShape(22.dp), color = Color.White, shadowElevation = 4.dp, modifier = Modifier.padding(horizontal = 24.dp).testTag("driver_run_pill")) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.Route, contentDescription = null, tint = KgTurquoiseDark, modifier = Modifier.size(20.dp))
            Text(
                t("Мой рейс", "Менин рейсим") + " • " + com.example.data.model.SharedTrip.title(run),
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Color(0xFF263238),
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
            )
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF263238), modifier = Modifier.size(20.dp))
        }
    }
}

/** Offline: just the big round GO over the map and a small status line under it. */
@Composable
private fun DriverOfflineGo(state: KgTaxiUiState, onGoOnline: () -> Unit, underGo: @Composable () -> Unit = {}) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            onClick = onGoOnline,
            shape = CircleShape,
            color = com.example.ui.theme.KgTurquoise,
            shadowElevation = 10.dp,
            modifier = Modifier.size(104.dp).testTag("driver_online_toggle_button")
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("GO", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Black)
                Text(t("В путь", "Жолго"), color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
        underGo()
        Surface(shape = RoundedCornerShape(20.dp), color = Color.White, shadowElevation = 4.dp, modifier = Modifier.testTag("driver_offline_card")) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF9AA5A7)))
                Text(
                    t("Не на линии • ${state.selectedCity.name}", "Линияда эмес • ${state.selectedCity.name}"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF263238)
                )
            }
        }
        val rest = state.driverRestUntil?.takeIf { it > System.currentTimeMillis() }
        val limit = state.appConfig.debtLimitSom
        val warn = when {
            state.registration?.type == "driver" && (state.registration.photoCheckAt ?: Long.MAX_VALUE) < System.currentTimeMillis() - com.example.ui.PHOTO_CHECK_DAYS * 24 * 3600_000L ->
                t("Пройдите фотоконтроль во вкладке «Авто»", "«Унаа» бөлүмүндө фотоконтролдон өтүңүз")
            state.driverDocWarning != null -> state.driverDocWarning
            rest != null -> t("Отдых после 12 часов на линии до ", "Линияда 12 сааттан кийин эс алуу, чейин:") + java.text.SimpleDateFormat("HH:mm", Locale.US).format(java.util.Date(rest))
            state.appConfig.prepaid && state.driverBalance.accountSom <= 0 -> t("На счету ${state.driverBalance.accountSom} сом — пополните, чтобы нажать GO", "Эсепте ${state.driverBalance.accountSom} сом — GO басуу үчүн толуктаңыз")
            !state.appConfig.prepaid && limit > 0 && state.driverBalance.debtSom > limit -> t("Долг сервису ${state.driverBalance.debtSom} сом — оплатите, чтобы выйти на линию", "Кызматка карыз ${state.driverBalance.debtSom} сом — линияга чыгуу үчүн төлөңүз")
            else -> null
        }
        if (warn != null) {
            Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFFFF3E0), shadowElevation = 4.dp, modifier = Modifier.testTag("driver_offline_warning")) {
                Text(warn, color = Color(0xFFE65100), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
            }
        }
    }
}

/** Round calendar button on the right of the map with the number of free pre-orders. */
@Composable
private fun DriverPreordersFab(state: KgTaxiUiState, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val intercity by remember { com.example.data.firebase.RideRepository(context).observeOpenIntercityOrders() }.collectAsState(initial = emptyList<com.example.data.firebase.SharedRide>())
    val free = state.driverOpenPreorders.size + intercity.size
    val mine = state.driverBookedPreorders.size
    Box(modifier = modifier) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = Color.White,
            shadowElevation = 8.dp,
            modifier = Modifier.size(54.dp).testTag("driver_preorders_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Event, contentDescription = t("Предзаказы", "Алдын ала буйрутмалар"), tint = KgTurquoiseDark, modifier = Modifier.size(26.dp))
            }
        }
        val badge = free + mine
        if (badge > 0) {
            Surface(
                shape = CircleShape,
                color = UberRed,
                modifier = Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp).defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 5.dp)) {
                    Text("$badge", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private val weekDays get() = listOf(
    java.util.Calendar.MONDAY to t("Пн", "Дш"), java.util.Calendar.TUESDAY to t("Вт", "Шш"), java.util.Calendar.WEDNESDAY to t("Ср", "Шр"),
    java.util.Calendar.THURSDAY to t("Чт", "Бш"), java.util.Calendar.FRIDAY to t("Пт", "Жм"), java.util.Calendar.SATURDAY to t("Сб", "Иш"),
    java.util.Calendar.SUNDAY to t("Вс", "Жк")
)

/** Pre-orders slide in from the right: alert days, my pre-orders and free ones. */
@Composable
private fun DriverPreordersSidePanel(
    visible: Boolean,
    state: KgTaxiUiState,
    onBook: (String) -> Unit,
    onRelease: (String) -> Unit,
    onOpenIntercity: (String) -> Unit,
    onOpenTrip: (com.example.data.firebase.SharedRide) -> Unit,
    onToggleAlertDay: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    com.example.ui.components.DriverPageTheme {
    val context = LocalContext.current
    // 0 = city, 1 = intercity. Both show the free orders and mine, one under the other.
    var tab by remember { mutableIntStateOf(0) }
    val booked = state.driverBookedPreorders.filter { it.serviceType != "INTERCITY" }
    val interBooked = state.driverBookedPreorders.filter { it.serviceType == "INTERCITY" }
    val repo = remember { com.example.data.firebase.IntercityRepository(context) }
    val interOpen by remember { com.example.data.firebase.RideRepository(context).observeOpenIntercityOrders() }.collectAsState(initial = emptyList<com.example.data.firebase.SharedRide>())
    val myOffers = com.example.ui.screens.rememberMyOffers(interOpen, state.signedInUid, repo)
    var unfolded by remember { mutableStateOf<String?>(null) }
    if (visible) androidx.activity.compose.BackHandler(onBack = onDismiss)
    Box(modifier = Modifier.fillMaxSize()) {
        androidx.compose.animation.AnimatedVisibility(
            visible = visible,
            enter = androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f))
                    .clickable(onClick = onDismiss)
            )
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = visible,
            enter = androidx.compose.animation.slideInHorizontally { it },
            exit = androidx.compose.animation.slideOutHorizontally { it },
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 16.dp,
                modifier = Modifier.fillMaxHeight().fillMaxWidth(0.9f).testTag("driver_preorders_panel")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DriverPageTitle(t("Предзаказы", "Алдын ала буйрутмалар")) {
                        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = t("Закрыть", "Жабуу")) }
                    }

                    com.example.ui.screens.TwoTabs(
                        t("По городу", "Шаар ичинде") + " · ${state.driverOpenPreorders.size + booked.size}",
                        t("Межгород", "Шаар аралык") + " · ${interOpen.size + interBooked.size}",
                        tab, DriverGreen, padded = false
                    ) { tab = it }

                    if (tab == 0) {
                        com.example.data.model.SharedTrip.running(state.driverHistory)?.let { run ->
                            Button(
                                onClick = { onOpenTrip(run) },
                                colors = ButtonDefaults.buttonColors(containerColor = DriverGreen),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("preorder_running_trip")
                            ) { Text(t("Открыть текущий рейс", "Учурдагы рейсти ачуу"), fontWeight = FontWeight.Bold) }
                        }
                        PanelHeader(t("Свободные", "Бош") + " · ${state.driverOpenPreorders.size}")
                        if (state.driverOpenPreorders.isEmpty()) Text(t("Сейчас свободных нет", "Азыр бош буйрутма жок"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        state.driverOpenPreorders.forEach { r ->
                            if (unfolded != r.id) PreorderNotice(r) { unfolded = r.id }
                            else PreorderRow(r) {
                                Button(
                                    onClick = { onBook(r.id) }, enabled = "preorder:${r.id}" !in com.example.util.Busy,
                                    colors = ButtonDefaults.buttonColors(containerColor = DriverGreen),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("preorder_book_${r.id}")
                                ) { Text(t("Взять", "Алуу"), fontWeight = FontWeight.Bold) }
                            }
                        }
                        PanelDivider()
                        PanelHeader(t("Мои", "Меники") + " · ${booked.size}")
                        if (booked.isEmpty()) Text(t("Вы ещё не взяли предзаказ", "Сиз алдын ала буйрутма ала элексиз"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        booked.forEach { r ->
                            if (unfolded != r.id) PreorderNotice(r) { unfolded = r.id }
                            else PreorderRow(r) {
                                Button(
                                    onClick = { onOpenTrip(r) }, enabled = "preorder:${r.id}" !in com.example.util.Busy,
                                    colors = ButtonDefaults.buttonColors(containerColor = DriverGreen),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("preorder_start_${r.id}")
                                ) { Text(t("Открыть рейс", "Рейсти ачуу"), fontWeight = FontWeight.Bold) }
                                if (r.passengerPhone.isNotBlank()) {
                                    OutlinedIconButton(onClick = {
                                        runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${r.passengerPhone}"))) }
                                    }) { Icon(Icons.Default.Call, contentDescription = t("Позвонить пассажиру", "Жүргүнчүгө чалуу")) }
                                }
                                TextButton(enabled = "preorder:${r.id}" !in com.example.util.Busy, onClick = { onRelease(r.id) }) { Text(t("Отказаться", "Баш тартуу"), color = UberRed) }
                            }
                        }
                    } else {
                        PanelHeader(t("Свободные", "Бош") + " · ${interOpen.count { myOffers[it.id] == null }}")
                        val free = interOpen.filter { myOffers[it.id] == null }
                        if (free.isEmpty()) Text(t("Сейчас свободных нет", "Азыр бош буйрутма жок"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        free.forEach { r -> PreorderNotice(r) { onOpenIntercity(r.id) } }
                        PanelDivider()
                        val mineNotices = interBooked + interOpen.filter { myOffers[it.id] != null }
                        PanelHeader(t("Мои", "Меники") + " · ${mineNotices.size}")
                        if (mineNotices.isEmpty()) Text(t("Здесь будут заказы, где вы предложили цену.", "Баа сунуштаган буйрутмаларыңыз ушул жерде болот."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        mineNotices.forEach { r -> PreorderNotice(r) { onOpenIntercity(r.id) } }
                    }

                    // Alert days: a notification comes when a pre-order for one of these days appears.
                    DriverCard(
                        title = t("Уведомлять о новых предзаказах", "Жаңы алдын ала буйрутмалар тууралуу кабарлоо"),
                        subtitle = if (state.driverPreorderAlertDays.isEmpty()) t("Выберите дни недели", "Апта күндөрүн тандаңыз") else t("Пришлём уведомление на отмеченные дни", "Белгиленген күндөрү кабар жиберебиз")
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                            weekDays.forEach { (day, label) ->
                                val on = day in state.driverPreorderAlertDays
                                Surface(
                                    onClick = { onToggleAlertDay(day) },
                                    shape = CircleShape,
                                    color = if (on) DriverGreen else MaterialTheme.colorScheme.surface,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, if (on) DriverGreen else MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.weight(1f).aspectRatio(1f).testTag("preorder_alert_day_$day")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun PanelHeader(text: String) {
    Text(text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
}

/** The line between the free orders and mine. */
@Composable
private fun PanelDivider() {
    androidx.compose.material3.HorizontalDivider(thickness = 2.dp, color = DriverGreen, modifier = Modifier.padding(vertical = 4.dp).testTag("preorders_divider"))
}

/** One pre-order as a short notice: where, when, how much. A tap opens it. */
@Composable
private fun PreorderNotice(r: com.example.data.firebase.SharedRide, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().testTag("preorder_notice")) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${r.city} → ${r.dropoffAddress}", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(r.scheduledAtMillis?.let { com.example.util.formatDeparture(it) }, t("${r.priceSom} сом", "${r.priceSom} сом")).joinToString(" • "), style = MaterialTheme.typography.bodyMedium)
            }
            Text("›", fontSize = 22.sp, color = DriverGreenDark)
        }
    }
}

@Composable
private fun PreorderRow(r: com.example.data.firebase.SharedRide, actions: @Composable RowScope.() -> Unit) {
    DriverCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                r.scheduledAtMillis?.let { com.example.util.formatDeparture(it) }.orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text(t("${r.priceSom} сом", "${r.priceSom} сом"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = DriverGreenDark)
        }
        Text("${r.pickupAddress} → ${r.dropoffAddress}", style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            listOfNotNull(
                r.passengerName?.takeIf { it.isNotBlank() },
                if (r.serviceType == "INTERCITY") t("${r.seats ?: 1} мест.", "${r.seats ?: 1} орун") else r.tariffName
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            content = actions
        )
    }
}

/** "Which orders to take": pickup radius, trip length, passenger rating. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DriverOrderFilterCard(
    state: KgTaxiUiState,
    onSetRadius: (Int) -> Unit,
    onSetMinTripKm: (Int) -> Unit,
    onSetMinRating: (Double) -> Unit
) {
    DriverCard(title = t("Какие заказы брать", "Кайсы буйрутмаларды алуу")) {
        Text(t("Радиус подачи", "Отургузуу радиусу"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1 to "1 км", 3 to "3 км", 5 to "5 км", 10 to "10 км", 0 to t("Любой", "Баары")).forEach { (km, label) ->
                DriverChoiceChip(label, state.driverPickupRadiusKm == km, { onSetRadius(km) }, Modifier.testTag("line_radius_$km"))
            }
        }
        Text(t("Длина поездки", "Сапардын узундугу"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to t("Любая", "Каалагандай"), 3 to t("от 3 км", "3 кмден"), 5 to t("от 5 км", "5 кмден"), 10 to t("от 10 км", "10 кмден")).forEach { (km, label) ->
                DriverChoiceChip(label, state.driverMinTripKm == km, { onSetMinTripKm(km) }, Modifier.testTag("line_min_trip_$km"))
            }
        }
        Text(t("Рейтинг пассажира", "Жүргүнчүнүн рейтинги"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.0 to t("Любой", "Баары"), 4.0 to "4.0+", 4.5 to "4.5+", 4.8 to "4.8+").forEach { (v, label) ->
                DriverChoiceChip(label, state.driverMinPassengerRating == v, { onSetMinRating(v) })
            }
        }
        Text(t("Новые пассажиры без рейтинга видны всегда.", "Рейтинги жок жаңы жүргүнчүлөр дайыма көрүнөт."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Height of the closed panel: just the handle. */
private val FILTER_PEEK = 48.dp


/** Panel under "Ищем заказы": pull the handle up (or tap it) to choose which orders to take. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DriverFilterPanel(
    state: KgTaxiUiState,
    onSetRadius: (Int) -> Unit,
    onSetMinTripKm: (Int) -> Unit,
    onSetMinRating: (Double) -> Unit,
    mapTouches: Int = 0,
    onHeightPx: (Int) -> Unit = {}
) {
    var open by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(mapTouches) { open = false }
    var dragged by remember { mutableStateOf(0f) }
    androidx.activity.compose.BackHandler(enabled = open) { open = false }
    DriverPageTheme {
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = BottomSheetDefaults.ContainerColor,
            shadowElevation = 12.dp,
            modifier = Modifier.fillMaxWidth().onSizeChanged { onHeightPx(it.height) }
        ) {
            Column(Modifier.animateContentSize()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(FILTER_PEEK)
                        .draggable(
                            orientation = Orientation.Vertical,
                            state = rememberDraggableState { dragged += it },
                            onDragStarted = { dragged = 0f },
                            onDragStopped = { if (dragged < -6f) open = true else if (dragged > 6f) open = false }
                        )
                        .clickable(onClickLabel = t("Какие заказы брать", "Кайсы буйрутмаларды алуу")) { open = !open }
                        .testTag("driver_filter_handle")
                ) {
                    Box(Modifier.size(width = 32.dp, height = 4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant))
                }
                if (open) Column(
                    Modifier
                        .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.55f).dp)
                        .nestedScroll(rememberPullPanel { open = it })
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp)
                ) {
                    DriverOrderFilterCard(state, onSetRadius, onSetMinTripKm, onSetMinRating)
                }
            }
        }
    }
}

/** On the line with no order: one small line with a blinking green dot. */
@Composable
private fun DriverSearchingPill(homeMode: Boolean, onlineMinutes: Int, areaOn: Boolean = false, outsideArea: Boolean = false) {
    val blink = rememberInfiniteTransition(label = "searching")
    val dotAlpha by blink.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "searching_dot"
    )
    Surface(shape = RoundedCornerShape(22.dp), color = Color.White, shadowElevation = 4.dp, modifier = Modifier.testTag("driver_waiting_card")) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background((if (outsideArea) Color(0xFFE65100) else UberGreen).copy(alpha = dotAlpha)))
            val base = when {
                outsideArea -> t("Вы не в своём районе", "Сиз өз районуңузда эмессиз")
                homeMode -> t("Ищем заказы по пути домой", "Үйгө кетчү жолдогу буйрутмаларды издөөдөбүз")
                areaOn -> t("Ищем заказы в моём районе", "Өз районумдан буйрутма издөөдө")
                else -> t("Ищем заказы", "Буйрутма издеп жатабыз")
            }
            // The 12-hour limit is shown only when it is close.
            val rest = if (onlineMinutes >= 11 * 60) t(" • на линии ${onlineMinutes / 60} ч из 12", " • линияда ${onlineMinutes / 60} с / 12") else ""
            Text(base + rest, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Color(0xFF263238))
        }
    }
}


@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

private fun driverTariffName(id: String): String =
    KgGeoCatalog.taxiTariffs.firstOrNull { it.id == id }?.let { t(it.nameRu, it.nameKg) }
        ?: com.example.data.model.CarCatalog.tariffLabel(id)

/** Order settings, grouped: my tariffs, which orders, delivery, home, voice and screen. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun DriverLineSettingsSheet(
    state: KgTaxiUiState,
    onToggleTariff: (String) -> Unit,
    onSelectCity: (KgCity) -> Unit,
    onSetRadius: (Int) -> Unit = {},
    onSetVoice: (Boolean) -> Unit = {},
    onSetHome: (GeoPoint) -> Unit = {},
    onStartErrand: (GeoPoint) -> Unit = {},
    onSearchPlaces: suspend (String, String) -> List<com.example.data.model.KgPlace> = { _, _ -> emptyList() },
    onSetMinRating: (Double) -> Unit = {},
    onSetMinTripKm: (Int) -> Unit = {},
    onSetDeaf: (Boolean) -> Unit = {},
    onSetTakesDelivery: (Boolean) -> Unit = {},
    onSetTakesPets: (Boolean) -> Unit = {},
    onSetArea: (GeoPoint?, Int) -> Unit = { _, _ -> },
    onToggleHomeMode: () -> Unit = {},
    onToggleLastOrder: () -> Unit = {},
    onOpenIntercity: (() -> Unit)? = null,
    showFilters: Boolean = true,
    onDismiss: () -> Unit
) {
    com.example.ui.components.DriverPageTheme {
    var pickArea by remember { mutableStateOf(false) }
    if (pickArea) {
        val me = state.driverGpsPoint ?: state.pickupPoint
        DriverAreaDialog(
            area = state.driverArea,
            me = me,
            onSave = { p, km -> pickArea = false; onSetArea(p, km) },
            onOff = { pickArea = false; onSetArea(null, 0) },
            onDismiss = { pickArea = false }
        )
    }
    var pickHome by remember { mutableStateOf(false) }
    if (pickHome) {
        MapPointPickerDialog(
            title = t("Где ваш дом?", "Үйүңүз кайда?"),
            note = t("Ваш дом здесь", "Үйүңүз ушул жерде"),
            start = state.driverHomePoint ?: state.selectedCity.center,
            pinColor = DriverGreen,
            // Close the settings, so the route home is seen at once.
            onPicked = { p -> pickHome = false; onSetHome(p); onDismiss() },
            onDismiss = { pickHome = false }
        )
    }
    // Only the tariffs the owner approved for this driver. While the owner has not approved any,
    // show the main classes (plus whatever the driver already has on, so it can be switched off).
    val allowed = state.driverAllowedTariffs
    val mainTariffs = setOf("econom", "economy", "comfort", "comfort_plus", "minivan")
    val myTariffs = KgGeoCatalog.taxiTariffs.filter {
        it.id in com.example.FeatureFlags.ENABLED_TARIFF_IDS &&
            (if (allowed.isEmpty()) it.id in mainTariffs || it.id in state.driverEnabledTariffs else it.id in allowed)
    }
    // "Курьер" and the «Беру доставку» switch are one and the same choice.
    val courierOn = state.isCourier || state.driverTakesDelivery
    // Passenger-car extras make no sense for a truck or a courier on foot.
    val carDriver = allowed.isEmpty() || (allowed != setOf("courier") && !allowed.all { it.startsWith("cargo") || it == "tow" })
    // Courier is not in this list: the «Беру доставку» switch above is that choice.
    val openIds = (myTariffs.map { it.id } + listOfNotNull("hourly".takeIf { carDriver && myTariffs.none { it.id == "hourly" } })) - "courier"
    val closed = if (!carDriver) emptyList() else listOf(
        "sober_driver" to t("стаж от 5 лет и одобрение владельца", "5 жылдан ашык стаж жана ээсинин уруксаты"),
        "lady" to t("если водитель — женщина", "айдоочу аял болсо"),
        "child" to t("нужно детское кресло", "балдар отургучу керек"),
        "inva" to t("машина с подъёмником или пандусом", "көтөргүчү же пандусу бар унаа"),
        "econom_plus" to t("после проверки машины", "унаа текшерилгенден кийин"),
        "airport" to t("после проверки машины", "унаа текшерилгенден кийин"),
        "green_ev" to t("только для электромобиля", "электромобилге гана")
    ).filter { it.first !in openIds && it.first in com.example.FeatureFlags.ENABLED_TARIFF_IDS }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            DriverPageTitle(t("Настройки заказов", "Буйрутма жөндөөлөрү"))

            var askErrand by remember { mutableStateOf(false) }
            if (askErrand) ErrandDialog(
                city = state.selectedCity.name,
                start = state.driverGpsPoint ?: state.selectedCity.center,
                search = onSearchPlaces,
                onPick = { p -> askErrand = false; onStartErrand(p); onDismiss() },
                onDismiss = { askErrand = false }
            )
            DriverCard(gap = 0.dp) {
                DriverMenuRow(
                    Icons.Default.Work, t("Еду по делам", "Жумуш боюнча баратам"),
                    note = if (state.driverErrandOn) state.driverHomeAddress else t("Укажите адрес: заказы только в ту сторону", "Даректи көрсөтүңүз: ошол тарапка гана буйрутмалар"),
                    modifier = Modifier.testTag("line_errand"),
                    onClick = { askErrand = true },
                    trailing = { Switch(checked = state.driverErrandOn, onCheckedChange = { if (state.driverErrandOn) onToggleHomeMode() else askErrand = true }) }
                )
            }

            if (showFilters) DriverOrderFilterCard(state, onSetRadius, onSetMinTripKm, onSetMinRating)

            if (onOpenIntercity != null && com.example.FeatureFlags.REAL_RIDES) DriverCard(gap = 0.dp) {
                DriverMenuRow(
                    Icons.Default.Route, t("Мои межгород поездки", "Менин шаар аралык сапарларым"),
                    note = t("Опубликуйте маршрут и продавайте места", "Маршрут жарыялап, орундарды сатыңыз"),
                    modifier = Modifier.testTag("driver_intercity_button"),
                    onClick = onOpenIntercity
                )
            }

            DriverCard {
                if (state.isCourier) {
                    DriverMenuRow(Icons.Default.DeliveryDining, t("Доставка", "Жеткирүү"), note = t("Вы курьер — заказы еды и продуктов приходят всегда", "Сиз курьерсиз — тамак жана азык-түлүк буйрутмалары дайыма келет"))
                } else {
                    DriverMenuRow(
                        Icons.Default.DeliveryDining, t("Беру доставку", "Жеткирүү алам"),
                        note = t("Еда и продукты: купить по списку и привезти", "Тамак жана азык-түлүк: тизме боюнча сатып алып жеткирүү"),
                        trailing = { Switch(checked = state.driverTakesDelivery, onCheckedChange = onSetTakesDelivery, modifier = Modifier.testTag("line_takes_delivery")) }
                    )
                }
                HorizontalDivider()
                DriverMenuRow(
                    Icons.Default.MyLocation,
                    t("Мой район", "Менин районум"),
                    note = state.driverArea?.let { t("${it.km} км вокруг: ${it.address}", "${it.km} км айланасы: ${it.address}") } ?: t("Весь город", "Бүт шаар"),
                    modifier = Modifier.testTag("line_set_area"),
                    onClick = { pickArea = true }
                )
                HorizontalDivider()
                // One row for home: tap it to set the address, the switch takes only orders on the way there.
                DriverMenuRow(
                    Icons.Default.Home, t("Еду домой", "Үйгө баратам"),
                    note = when {
                        state.driverErrandOn -> t("Сейчас включено «По делам»", "Азыр «Жумуш боюнча» күйүк")
                        state.driverHomePoint == null -> t("Нажмите и укажите адрес дома", "Басып, үйдүн дарегин көрсөтүңүз")
                        !state.driverHomeModeOn && state.driverHomeUsesLeft <= 0 -> t("${state.driverHomeAddress}. Сегодня уже включали 2 раза.", "${state.driverHomeAddress}. Бүгүн 2 жолу күйгүздүңүз.")
                        else -> t("${state.driverHomeAddress}. Осталось раз: ${state.driverHomeUsesLeft}", "${state.driverHomeAddress}. Калганы: ${state.driverHomeUsesLeft}")
                    },
                    modifier = Modifier.testTag("line_set_home"),
                    onClick = { pickHome = true },
                    // Without a home address the switch asks for it, instead of silently staying off.
                    trailing = { Switch(checked = state.driverHomeModeOn && !state.driverErrandOn, enabled = state.driverHomeModeOn || state.driverHomeUsesLeft > 0, onCheckedChange = { if (state.driverHomePoint == null) pickHome = true else onToggleHomeMode() }, modifier = Modifier.testTag("driver_home_mode")) }
                )
                HorizontalDivider()
                DriverMenuRow(
                    Icons.Default.FlagCircle, t("Последний заказ", "Акыркы буйрутма"),
                    note = t("После него уйдёте с линии", "Андан кийин линиядан чыгасыз"),
                    trailing = { Switch(checked = state.driverLastOrder, onCheckedChange = { onToggleLastOrder() }, modifier = Modifier.testTag("driver_last_order_switch")) }
                )
                HorizontalDivider()
                DriverMenuRow(Icons.Default.LocationCity, t("Город", "Шаар"), note = t("По геолокации: ${state.selectedCity.name}", "Геолокация боюнча: ${state.selectedCity.name}"))
            }

            DriverCard(title = t("Звук и экран", "Үн жана экран")) {
                val soundContext = LocalContext.current
                var orderVibration by remember { mutableStateOf(com.example.util.DriverWorkPrefs.orderVibration(soundContext)) }
                DriverMenuRow(
                    Icons.Default.MusicNote, t("Мелодия нового заказа", "Жаңы буйрутманын обону"),
                    note = t("Выбрать мелодию и громкость в настройках телефона", "Обон жана үндү телефондун жөндөөлөрүнөн тандаңыз"),
                    onClick = { com.example.util.SoundAndNotificationManager.openNewOrderSoundSettings(soundContext) }
                )
                DriverMenuRow(
                    Icons.Default.Vibration, t("Вибрация нового заказа", "Жаңы буйрутмада дирилдөө"),
                    trailing = { Switch(checked = orderVibration, onCheckedChange = { orderVibration = it; com.example.util.DriverWorkPrefs.setOrderVibration(soundContext, it) }, modifier = Modifier.testTag("line_order_vibration")) }
                )
                DriverMenuRow(
                    Icons.Default.RecordVoiceOver, t("Голосовые подсказки", "Үн менен эскертүү"),
                    note = t("«Новый заказ, подача 5 минут, 250 сом»", "«Жаңы буйрутма, жетүү 5 мүнөт, 250 сом»"),
                    trailing = { Switch(checked = state.driverVoiceAnnounce && state.soundEnabled, onCheckedChange = onSetVoice, modifier = Modifier.testTag("line_voice")) }
                )
                DriverMenuRow(
                    Icons.Default.Hearing, t("Я плохо слышу", "Мен начар угам"),
                    note = t("Заказ мигает экраном, пассажиры пишут в чат", "Буйрутмада экран бүлбүлдөйт, жүргүнчүлөр чатка жазышат"),
                    trailing = { Switch(checked = state.driverDeafMode, onCheckedChange = onSetDeaf, modifier = Modifier.testTag("line_deaf")) }
                )
            }

            DriverCard(
                title = t("Мои тарифы", "Менин тарифтерим"),
                subtitle = t("Открытые можно включать и выключать", "Ачыктарын күйгүзүп-өчүрө аласыз"),
                gap = 0.dp
            ) {
                openIds.forEach { id ->
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(driverTariffName(id), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Switch(checked = id in state.driverEnabledTariffs, onCheckedChange = { onToggleTariff(id) }, modifier = Modifier.testTag("line_tariff_$id"))
                    }
                }
                if (!courierOn && openIds.none { it in state.driverEnabledTariffs }) Text(
                    t("Ни один тариф не включён — заказы не придут.", "Бир да тариф күйгүзүлгөн эмес — буйрутма келбейт."),
                    style = MaterialTheme.typography.bodySmall,
                    color = UberRed
                )
                if (closed.isNotEmpty()) {
                    Text(t("Пока закрыты", "Азырынча жабык"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                    closed.forEach { (id, why) ->
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("line_closed_$id"), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).alpha(0.6f)) {
                                Text(driverTariffName(id), style = MaterialTheme.typography.bodyLarge)
                                Text(why, style = MaterialTheme.typography.bodySmall)
                            }
                            // Closed until the condition above is met: the switch is off and cannot be moved.
                            Switch(checked = false, onCheckedChange = null, enabled = false)
                        }
                    }
                }
            }

            if (carDriver) DriverCard(gap = 0.dp) {
                DriverMenuRow(
                    Icons.Default.Pets, t("Беру с животными", "Жаныбар менен алам"),
                    note = t("Собаки и кошки в салоне", "Салондо ит жана мышык"),
                    trailing = { Switch(checked = state.driverTakesPets, onCheckedChange = onSetTakesPets, modifier = Modifier.testTag("line_takes_pets")) }
                )
            }

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = DriverGreen),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text(t("Готово", "Даяр"), fontWeight = FontWeight.Bold) }
        }
    }
    }
}


/** Round "demand" button: shows where passengers are waiting right now. */
@Composable
private fun DriverDemandFab(on: Boolean, count: Int, onClick: () -> Unit) {
    Box {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = if (on) Color(0xFFFF6D00) else Color.White,
            shadowElevation = 8.dp,
            modifier = Modifier.size(54.dp).testTag("driver_demand_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.LocalFireDepartment, contentDescription = t("Карта спроса", "Суроо-талап картасы"),
                    tint = if (on) Color.White else Color(0xFFFF6D00), modifier = Modifier.size(26.dp))
            }
        }
        if (count > 0) {
            Surface(
                shape = CircleShape,
                color = Color(0xFFFF6D00),
                border = androidx.compose.foundation.BorderStroke(2.dp, Color.White),
                modifier = Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp).defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 5.dp)) {
                    Text("$count", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Why the driver cancels an accepted order. The owner sees these reasons. */
@Composable
private fun DriverCancelReasonsDialog(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Почему отменяете?", "Эмне үчүн жокко чыгарасыз?")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DRIVER_CANCEL_REASONS.forEach { r ->
                    OutlinedButton(onClick = { onPick(r) }, modifier = Modifier.fillMaxWidth().testTag("cancel_reason_${r.hashCode()}")) {
                        Text(r, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Не отменять", "Жокко чыгарбоо")) } }
    )
}

/** Passenger wants another address (and maybe a stop): the driver sees all of it and answers yes or no. */
@Composable
private fun DriverRouteRequestDialog(req: RouteRequest, oldPrice: Int?, onAnswer: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        icon = { Icon(Icons.Default.AltRoute, contentDescription = null, tint = com.example.ui.theme.tealInk) },
        title = { Text(t("Пассажир хочет изменить маршрут", "Жүргүнчү маршрутту өзгөрткүсү келет")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!req.stopAddress.isNullOrBlank()) {
                    Text(t("Остановка по пути", "Жолдогу аялдама"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(req.stopAddress, fontWeight = FontWeight.SemiBold)
                }
                Text(t("Новый адрес", "Жаңы дарек"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(req.dropoffAddress, fontWeight = FontWeight.SemiBold)
                Text(t("Новая цена", "Жаңы баа"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    (if (oldPrice != null) "$oldPrice → " else "") + com.example.i18n.t("${req.priceSom} сом", "${req.priceSom} сом"),
                    fontSize = 22.sp, fontWeight = FontWeight.Black, color = com.example.ui.theme.tealInk
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onAnswer(true) },
                colors = ButtonDefaults.buttonColors(containerColor = KgTurquoise),
                modifier = Modifier.testTag("route_request_yes")
            ) { Text(t("Да, поеду", "Ооба, барам")) }
        },
        dismissButton = {
            TextButton(onClick = { onAnswer(false) }, modifier = Modifier.testTag("route_request_no")) { Text(t("Нет", "Жок")) }
        }
    )
}


/** Passenger's wishes and special needs, shown to the driver. */
private val ENTRANCE_TAG = Regex("Подъезд (\\d{1,3})")

/** What the driver should notice before taking the order, taken from the passenger's note. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OrderTags(order: DriverIncomingOrder) {
    val note = order.passengerWishes.orEmpty()
    fun has(word: String) = note.contains(word, ignoreCase = true)
    val tags = listOfNotNull(
        ENTRANCE_TAG.find(note)?.let { t("Подъезд ${it.groupValues[1]}", "${it.groupValues[1]}-подъезд") },
        t("Шлагбаум", "Шлагбаум").takeIf { has("шлагбаум") },
        t("Детское кресло", "Балдар отургучу").takeIf { has("детск") || has("балдар отургуч") },
        t("Багаж", "Жүк").takeIf { has("багаж") || has("жүгүм") },
        t("Есть остановки", "Аялдамалар бар").takeIf { has("Остановки:") },
        t("Новый пассажир", "Жаңы жүргүнчү").takeIf { order.passengerTrips == 0 }
    )
    if (tags.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.testTag("driver_order_tags")
    ) {
        tags.forEach { tag ->
            Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFFFF3C4)) {
                Text(
                    tag,
                    color = Color(0xFF5D4037),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun DriverWishesNote(text: String) {
    Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFFFFF8E1), modifier = Modifier.fillMaxWidth().testTag("driver_passenger_wishes")) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFFF9A825), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.bodySmall, color = Color(0xFF5D4037))
        }
    }
}


/** Open orders whose pickup is close to where the current trip ends (to take next). */
private fun nextOrdersNear(state: KgTaxiUiState, active: DriverIncomingOrder): List<DriverIncomingOrder> =
    if (!com.example.util.NextOrderPolicy.ready(state.driverNav?.remainingMin) ||
        state.driverOrderStage != DriverOrderStage.IN_TRIP
    ) emptyList()
    else state.driverRadarOrders.filter { it.id != active.id && KgGeoCatalog.straightKm(active.dropoffPoint, it.pickupPoint) <= 3.0 }
        .sortedBy { KgGeoCatalog.straightKm(active.dropoffPoint, it.pickupPoint) }

@Composable
private fun DriverRadarChip(label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(18.dp), color = UberBlue, shadowElevation = 4.dp, modifier = Modifier.testTag("driver_radar_chip")) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.FormatListBulleted, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White)
        }
    }
}

/** All open orders to choose from; during a trip — the ones near the drop-off, to take next. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DriverRadarSheet(state: KgTaxiUiState, onTake: (DriverIncomingOrder) -> Unit, onDismiss: () -> Unit) {
    val active = state.driverAcceptedOrder
    val list = if (active != null) nextOrdersNear(state, active) else state.driverRadarOrders.sortedBy { it.pickupDistanceKm }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(if (active != null) t("Следующий заказ рядом с высадкой", "Түшүрүүчү жерге жакын кийинки буйрутма") else t("Заказы рядом", "Жакынкы буйрутмалар"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
            if (active != null) Text(t("Заказ начнётся сразу после текущей поездки. Пассажир увидит, что вы приедете после неё.", "Буйрутма учурдагы сапардан кийин дароо башталат. Жүргүнчү сиз андан кийин келериңизди көрөт."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (list.isEmpty()) Text(t("Сейчас подходящих заказов нет.", "Азыр ылайыктуу буйрутма жок."), color = MaterialTheme.colorScheme.onSurfaceVariant)
            list.forEach { o ->
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(t("+${o.shownSom} сом", "+${o.shownSom} сом"), fontWeight = FontWeight.Black, color = UberGreen, modifier = Modifier.weight(1f))
                            Text(o.tariffName, style = MaterialTheme.typography.labelMedium)
                        }
                        Text(t("Подача ${o.pickupDistanceKm} км • ${o.passengerName} ${ratingLabel(o.passengerRating, o.passengerTrips)}", "Жетүү ${o.pickupDistanceKm} км • ${o.passengerName} ${ratingLabel(o.passengerRating, o.passengerTrips)}"), style = MaterialTheme.typography.bodySmall)
                        Text(o.pickupAddress, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("→ ${o.dropoffAddress}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(t("Поездка ${o.durationMin} мин • ${o.distanceKm} км", "Сапар ${o.durationMin} мүн • ${o.distanceKm} км"), style = MaterialTheme.typography.bodySmall)
                        o.passengerWishes?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color(0xFF8D6E00)) }
                        Button(
                            onClick = { onTake(o) },
                            colors = ButtonDefaults.buttonColors(containerColor = KgTurquoise),
                            modifier = Modifier.align(Alignment.End).testTag("radar_take_${o.id}")
                        ) { Text(if (active != null) t("Взять следующим", "Кийинкиге алуу") else t("Взять", "Алуу")) }
                    }
                }
            }
        }
    }
}


/** Visual alert for deaf drivers: the screen edge flashes when a new order comes. */
@Composable
private fun DriverOfferFlash(key: String) {
    var flashes by remember(key) { mutableIntStateOf(6) }
    LaunchedEffect(key) {
        while (flashes > 0) { delay(350); flashes-- }
    }
    if (flashes > 0 && flashes % 2 == 0) {
        Box(Modifier.fillMaxSize().border(10.dp, Color(0xFFFFC107)).testTag("driver_offer_flash"))
    }
}


/** The "you have arrived" banner goes away by itself after 2 seconds; manoeuvre banners stay. */
@Composable
internal fun DriverNavBannerAuto(nav: com.example.util.NavGuidance, stage: DriverOrderStage, short: Boolean = false, onHeight: (androidx.compose.ui.unit.Dp) -> Unit = {}) {
    var show by remember(nav.arrived, stage) { mutableStateOf(true) }
    LaunchedEffect(nav.arrived, stage) {
        if (nav.arrived) { kotlinx.coroutines.delay(2000); show = false }
    }
    if (!show) return
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { onHeight(0.dp) } }
    Box(Modifier.onSizeChanged { onHeight(with(density) { it.height.toDp() }) }) { DriverNavBanner(nav, stage, short) }
}

/** Navigation banner: arrow, "250 м", "Поверните направо", street, and km/min left; the short one is a single line with the first three. */
@Composable
private fun DriverNavBanner(nav: com.example.util.NavGuidance, stage: DriverOrderStage, short: Boolean) {
    val icon = when {
        nav.arrived -> Icons.Default.Flag
        nav.type == "roundabout" || nav.type == "rotary" -> Icons.Default.Loop
        nav.modifier == "uturn" -> Icons.Default.UTurnLeft
        nav.modifier.contains("left") -> Icons.Default.TurnLeft
        nav.modifier.contains("right") -> Icons.Default.TurnRight
        else -> Icons.Default.Straight
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = UberBlue,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth().testTag("driver_nav_banner")
    ) {
        if (short) Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(10.dp))
            if (!nav.arrived) Text(
                com.example.util.TurnByTurnNavigator.distanceLabel(nav.distanceM),
                color = Color.White, fontWeight = FontWeight.Black, fontSize = 20.sp, maxLines = 1, modifier = Modifier.padding(end = 10.dp)
            )
            Text(nav.instruction, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(40.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    if (!nav.arrived) Text(
                        com.example.util.TurnByTurnNavigator.distanceLabel(nav.distanceM),
                        color = Color.White, fontWeight = FontWeight.Black, fontSize = 24.sp
                    )
                    Text(nav.instruction, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
                    if (nav.street.isNotBlank() && !nav.arrived) Text(nav.street, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, maxLines = 1)
                }
            }
            Text(
                (if (stage == DriverOrderStage.IN_TRIP) t("До точки Б: ", "Б чекитине чейин:") else t("До пассажира: ", "Жүргүнчүгө чейин:")) +
                    String.format(java.util.Locale("ru"), "%.1f км", nav.remainingKm) + t(" • ${nav.remainingMin} мин", " • ${nav.remainingMin} мүн"),
                color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun DeliveryCodeDialog(code: String, onDismiss: () -> Unit, onRight: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Код получателя", "Алуучунун коду")) },
        text = {
            androidx.compose.material3.OutlinedTextField(
                value = typed,
                onValueChange = { v -> typed = v.filter { it.isDigit() }.take(4); wrong = false },
                label = { Text(t("4 цифры с телефона клиента", "Кардардын телефонундагы 4 сан")) },
                isError = wrong,
                supportingText = { if (wrong) Text(t("Код не подходит", "Код туура эмес")) },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.testTag("delivery_code")
            )
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { if (typed == code) onRight() else wrong = true }) { Text(t("Отдать заказ", "Буйрутманы берүү")) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(t("Назад", "Артка")) } }
    )
}

/** The clock time that many minutes from now. */
private fun clockIn(minutes: Int): String =
    java.text.SimpleDateFormat("HH:mm", Locale.US).format(java.util.Date(System.currentTimeMillis() + minutes * 60_000L))
