@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.ui.screens

import com.example.ui.components.inkGreen
import kotlinx.coroutines.launch
import com.example.i18n.tripsWordRu
import com.example.i18n.t
import com.example.ui.components.swipeSideways
import com.example.ui.components.DriverGreen
import com.example.ui.components.DriverGreenDark
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DriverShiftPass
import com.example.data.model.KgGeoCatalog
import com.example.i18n.KgStrings
import com.example.ui.KgTaxiUiState
import com.example.ui.commissionAt
import androidx.compose.ui.graphics.asImageBitmap
import com.example.ui.KgTaxiViewModel
import com.example.ui.components.DriverDestinationFilterCard
import com.example.ui.components.DriverFatigueAndCoffeeBreakCard
import com.example.ui.components.DriverHourlyDemandChartCard
import com.example.ui.components.DriverLineMapCockpit
import com.example.ui.components.DriverRatingsTipsAndPayoutSection
import com.example.ui.components.DriverShiftPassCard
import com.example.ui.components.DriverSidePassengerChatOverlay
import com.example.ui.components.ElqrPaymentDialog
import com.example.ui.components.MeetAndGreetPlacardDialog
import com.example.ui.components.BadgeKind
import com.example.ui.components.DriverBadge
import com.example.ui.components.DriverCaption
import com.example.ui.components.DriverCard
import com.example.ui.components.DriverChoiceChip
import com.example.ui.components.DriverEmptyState
import com.example.ui.components.DriverMenuRow
import com.example.ui.components.DriverPageTitle
import com.example.ui.theme.*
import androidx.compose.ui.text.style.TextOverflow
import java.util.Locale

private enum class DriverCabinTab(private val ru: String, private val kg: String) {
    LINE("Заказы", "Буйрутма"),
    INTERCITY("Межгород", "Шаар аралык"),
    EARNINGS("Деньги", "Акча"),
    VEHICLE("Авто", "Унаа"),
    PRO("Профиль", "Профиль");

    val label: String get() = t(ru, kg)
}

/** The tab's word in one line: on a narrow phone or with big letters it gets smaller, it is never cut. */
@Composable
private fun TabLabel(tab: DriverCabinTab) {
    val normal = androidx.compose.material3.LocalTextStyle.current.fontSize
    var size by remember(tab.label, normal) { mutableStateOf(normal) }
    Text(
        tab.label, fontSize = size, maxLines = 1, softWrap = false,
        onTextLayout = { if (it.didOverflowWidth && size.value > 7f) size = (size.value - 0.5f).sp }
    )
}

@Composable
fun DriverCabinScreen(
    strings: KgStrings,
    state: KgTaxiUiState,
    viewModel: KgTaxiViewModel,
    onRequestVoiceCommand: () -> Unit,
    modifier: Modifier = Modifier,
    openProfile: Boolean = false,
    onProfileOpened: () -> Unit = {},
    onSignOut: () -> Unit = {}
) {
    var activeTab by remember { mutableStateOf(DriverCabinTab.LINE) }
    // The phone's Back button returns to the orders map instead of closing the app.
    androidx.activity.compose.BackHandler(enabled = activeTab != DriverCabinTab.LINE) { activeTab = DriverCabinTab.LINE }
    // A tapped pre-order opens on the «Межгород» tab.
    androidx.compose.runtime.LaunchedEffect(com.example.util.DriverNav.intercityOrderId, com.example.util.DriverNav.myTrips) {
        if (com.example.util.DriverNav.intercityOrderId != null || com.example.util.DriverNav.myTrips) activeTab = DriverCabinTab.INTERCITY
    }
    // The name and the profile circle in the header open the driver's own profile.
    androidx.compose.runtime.LaunchedEffect(openProfile) {
        if (openProfile) {
            activeTab = DriverCabinTab.PRO
            onProfileOpened()
        }
    }
    var showDriverQrDialog by remember { mutableStateOf(false) }
    var showMeetGreetPlacard by remember { mutableStateOf(false) }
    var showDriverPassengerChat by remember { mutableStateOf(false) }
    // An order or a ride always brings the driver back to the map, whatever tab is open.
    val offerWaiting = state.driverOnline && !state.driverCoffeeBreakActive && state.driverIncomingOrders.isNotEmpty()
    androidx.compose.runtime.LaunchedEffect(offerWaiting, state.driverAcceptedOrder?.id) {
        if (offerWaiting || state.driverAcceptedOrder != null) activeTab = DriverCabinTab.LINE
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Main Tab Content Area
        val cabinContext = androidx.compose.ui.platform.LocalContext.current
        // A courier has no car: no "Межгород" and no "Авто".
        val courierOnly = com.example.util.CourierMode.isCourierOnly(
            state.driverAllowedTariffs,
            com.example.data.model.AppRole.DRIVER in state.allowedRoles,
            com.example.util.CourierMode.savedRole(cabinContext)
        )
        androidx.compose.runtime.LaunchedEffect(courierOnly, activeTab) {
            if (courierOnly && (activeTab == DriverCabinTab.INTERCITY || activeTab == DriverCabinTab.VEHICLE)) activeTab = DriverCabinTab.LINE
        }
        val tabOrder = if (courierOnly) listOf(DriverCabinTab.LINE, DriverCabinTab.EARNINGS, DriverCabinTab.PRO)
            else listOf(DriverCabinTab.LINE, DriverCabinTab.INTERCITY, DriverCabinTab.EARNINGS, DriverCabinTab.VEHICLE, DriverCabinTab.PRO)
        val at = tabOrder.indexOf(activeTab)
        // Not approved yet: the pages can be looked at and scrolled, but nothing can be pressed.
        val viewOnly = com.example.data.model.AppRole.DRIVER !in state.allowedRoles &&
            activeTab in listOf(DriverCabinTab.INTERCITY, DriverCabinTab.EARNINGS, DriverCabinTab.VEHICLE)
        Box(modifier = Modifier.weight(1f).fillMaxWidth().background(MaterialTheme.colorScheme.background)
            .then(if (viewOnly) Modifier.blockTaps() else Modifier)
            .swipeSideways(onRight = tabOrder.getOrNull(at - 1)?.let { { activeTab = it } }, onLeft = tabOrder.getOrNull(at + 1)?.let { { activeTab = it } })) {
            when (activeTab) {
                DriverCabinTab.LINE -> DriverLineMapCockpit(
                    strings = strings,
                    state = state,
                    onToggleOnline = viewModel::toggleDriverOnline,
                    onAcceptOrder = viewModel::acceptDriverOrder,
                    onSkipOrder = viewModel::skipDriverOrder,
                    onAdvanceStage = viewModel::advanceDriverOrderStage,
                    onDeliveryPhoto = viewModel::saveDeliveryPhoto,
                    onCancelAcceptedOrder = viewModel::cancelDriverAcceptedOrder,
                    onToggleSurgeMap = viewModel::toggleSurgeHeatmap,
                    onToggleAutoAccept = viewModel::toggleDriverAutoAccept,
                    onToggleHomeFilter = {
                        viewModel.setDriverHomeFilter(!state.driverHomeFilterEnabled, state.driverHomeTargetDistrict)
                    },
                    onToggleCoffeeBreak = viewModel::toggleDriverCoffeeBreak,
                    onAcceptBackToBack = viewModel::acceptBackToBackOrder,
                    onDeclineBackToBack = viewModel::declineBackToBackOrder,
                    onOpenDriverPassengerChat = { showDriverPassengerChat = true },
                    onSelectCity = viewModel::selectCity,
                    onOpenEarningsTab = { activeTab = DriverCabinTab.EARNINGS },
                    onOpenProTab = { activeTab = DriverCabinTab.PRO },
                    onOpenVoiceControl = onRequestVoiceCommand,
                    onOpenElqrDialog = { showDriverQrDialog = true },
                    onOpenMeetGreetPlacard = { showMeetGreetPlacard = true },
                    onTriggerSos = { viewModel.triggerEmergencySos(fromActiveRide = false, openDialer = false) },
                    onToggleTariff = viewModel::toggleDriverTariff,
                    onBookPreorder = viewModel::bookDriverPreorder,
                    onReleasePreorder = viewModel::releaseDriverPreorder,
                    onStartPreorder = viewModel::startDriverPreorder,
                    onOfferPreorder = viewModel::offerOnPreorder,
                    onStartTrip = viewModel::startDriverTrip,
                    onTripStep = viewModel::stepDriverTrip,
                    onToggleAlertDay = viewModel::toggleDriverPreorderAlertDay,
                    onCancelWithReason = viewModel::cancelDriverAcceptedOrderWithReason,
                    onToggleDemand = viewModel::toggleDriverDemandMap,
                    onToggleLastOrder = viewModel::toggleDriverLastOrder,
                    onToggleHomeMode = viewModel::toggleDriverHomeMode,
                    onAnswerRouteChange = viewModel::answerRouteChange,
                    onSetRadius = viewModel::setDriverPickupRadius,
                    onSetVoice = viewModel::setDriverVoice,
                    onSetHome = viewModel::setDriverHome,
                    onStartErrand = viewModel::startDriverErrand,
                    onSearchPlaces = viewModel::searchPlacesForPhoneOrder,
                    onSetMinRating = viewModel::setDriverMinPassengerRating,
                    onSetMinTripKm = viewModel::setDriverMinTripKm,
                    onSetDeaf = viewModel::setDriverDeafMode,
                    onSetTakesDelivery = viewModel::setDriverTakesDelivery,
                    onSetTakesPets = viewModel::setDriverTakesPets,
                    onSetArea = viewModel::setDriverArea,
                    onOpenIntercityTrips = { activeTab = DriverCabinTab.INTERCITY },
                    onTakeOrder = viewModel::acceptNextDriverOrder,
                    onLocateMe = viewModel::locateDriver,
                    onQuickMessage = viewModel::sendDriverSideChatMessage
                )

                DriverCabinTab.INTERCITY -> DriverIntercityScreen(
                    state = state,
                    viewModel = viewModel,
                    onDismiss = { activeTab = DriverCabinTab.LINE },
                    asTab = true
                )
                DriverCabinTab.EARNINGS -> DriverEarningsTabContent(
                    strings = strings,
                    state = state,
                    onSelectShiftPass = viewModel::purchaseDriverShiftPass,
                    onWithdrawEarnings = viewModel::withdrawDriverEarnings,
                    onSupport = { viewModel.sendSupportMessage(it, null) },
                    onReport = { text, rideId, topic -> viewModel.sendSupportMessage(text, rideId, topic) },
                    onRate = viewModel::ratePassengerFromHistory,
                    onTopupQr = viewModel::requestTopupQr,
                    onCloseQr = viewModel::closeTopupQr,
                    onPayout = viewModel::requestCardPayout,
                    onLoadAccountNo = viewModel::loadAccountNumber
                )

                DriverCabinTab.VEHICLE -> DriverVehicleAndDocsTabContent(
                    strings = strings,
                    state = state,
                    viewModel = viewModel
                )

                DriverCabinTab.PRO -> DriverProStatusTabContent(
                    state = state,
                    viewModel = viewModel,
                    onOpenMeetGreetPlacard = { showMeetGreetPlacard = true },
                    onOpenVehicleTab = { activeTab = DriverCabinTab.VEHICLE },
                    onSignOut = onSignOut
                )
            }
            if (viewOnly) Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF1F2D30).copy(alpha = 0.92f),
                modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp).testTag("driver_view_only_note")
            ) {
                Text(
                    t("Всё будет доступно после полной регистрации", "Баары толук каттоодон кийин жеткиликтүү болот"),
                    color = Color.White, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }

        // Authentic Uber Driver / Yandex Pro 4-Tab Bottom Navigation Bar
        // Stays while waiting on the line; hidden for an offer or a ride so nothing else is on screen.
        if (state.driverAcceptedOrder == null && !offerWaiting) {
        // It keeps clear of the phone's own bottom bar by itself, and its color reaches the edge of the screen.
        NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 6.dp) {
            NavigationBarItem(
                selected = activeTab == DriverCabinTab.LINE,
                onClick = { activeTab = DriverCabinTab.LINE },
                icon = { Icon(Icons.Default.Navigation, contentDescription = t("Заказы", "Буйрутмалар")) },
                label = { TabLabel(DriverCabinTab.LINE) },
                modifier = Modifier.testTag("driver_tab_line")
            )
            if (!courierOnly) NavigationBarItem(
                selected = activeTab == DriverCabinTab.INTERCITY,
                onClick = { activeTab = DriverCabinTab.INTERCITY },
                icon = { Icon(Icons.Default.Route, contentDescription = t("Межгород", "Шаар аралык")) },
                label = { TabLabel(DriverCabinTab.INTERCITY) },
                modifier = Modifier.testTag("driver_tab_intercity")
            )
            NavigationBarItem(
                selected = activeTab == DriverCabinTab.EARNINGS,
                onClick = { activeTab = DriverCabinTab.EARNINGS },
                icon = { Icon(Icons.Default.Payments, contentDescription = t("Деньги", "Акча")) },
                label = { TabLabel(DriverCabinTab.EARNINGS) },
                modifier = Modifier.testTag("driver_tab_earnings")
            )
            if (!courierOnly) NavigationBarItem(
                selected = activeTab == DriverCabinTab.VEHICLE,
                onClick = { activeTab = DriverCabinTab.VEHICLE },
                icon = { Icon(Icons.Default.DirectionsCar, contentDescription = t("Авто", "Унаа")) },
                label = { TabLabel(DriverCabinTab.VEHICLE) },
                modifier = Modifier.testTag("driver_tab_vehicle")
            )
            NavigationBarItem(
                selected = activeTab == DriverCabinTab.PRO,
                onClick = { activeTab = DriverCabinTab.PRO },
                icon = { Icon(Icons.Default.Person, contentDescription = t("Профиль", "Профиль")) },
                label = { TabLabel(DriverCabinTab.PRO) },
                modifier = Modifier.testTag("driver_tab_pro")
            )
        }
        }
    }

    // Post-Trip Rate Passenger Dialog (Uber Driver / Yandex Pro signature)
    val rateOrder = state.driverPendingPassengerRating
    if (rateOrder != null) {
        var passengerStars by remember(rateOrder.id) { mutableIntStateOf(5) }
        val reasons = remember(rateOrder.id) { mutableStateListOf<String>() }
        var blockChosen by remember(rateOrder.id) { mutableStateOf(false) }
        var favoriteChosen by remember(rateOrder.id) { mutableStateOf(false) }
        var blockButtonVisible by remember(rateOrder.id) { mutableStateOf(false) }
        // After a low mark the "never again" button shows for four seconds.
        LaunchedEffect(passengerStars) {
            if (passengerStars < 5 && !blockChosen) {
                blockButtonVisible = true
                kotlinx.coroutines.delay(4_000)
                blockButtonVisible = false
            } else blockButtonVisible = false
        }
        // Every mark has its own list of what could have gone wrong.
        val reasonList = when (passengerStars) {
            1 -> listOf(t("Угрозы или оскорбления", "Коркутуу же сөгүү"), t("Нетрезвый", "Мас"), t("Отказался платить", "Төлөөдөн баш тартты"), t("Испортил машину", "Машинаны бузду"), t("Другое", "Башка"))
            2 -> listOf(t("Грубое поведение", "Орой мамиле"), t("Испачкал салон", "Салонду булгады"), t("Скандалил", "Урушту чыгарды"), t("Спорил о цене", "Баа боюнча талашты"), t("Другое", "Башка"))
            3 -> listOf(t("Долго не выходил", "Көпкө чыккан жок"), t("Менял маршрут в пути", "Жолдо маршрутту өзгөрттү"), t("Шумели в салоне", "Салондо ызы-чуу болду"), t("Неточный адрес", "Дареги так эмес"), t("Другое", "Башка"))
            4 -> listOf(t("Немного задержался", "Бир аз кечикти"), t("Громко разговаривал", "Катуу сүйлөштү"), t("Оставил мусор", "Таштанды калтырды"), t("Другое", "Башка"))
            else -> emptyList()
        }
        AlertDialog(
            onDismissRequest = { viewModel.submitDriverPassengerRating(5) },
            title = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(t("Поездка завершена!", "Сапар аяктады!"), fontWeight = FontWeight.Black)
                    Text(
                        text = "+${rateOrder.upfrontNetEarningsSom} ${strings.currencySom}",
                        fontFamily = JetBrainsMono,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Black,
                        color = UberGreen
                    )
                }
            },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(t("Оцените пассажира: ${rateOrder.passengerName}", "Жүргүнчүнү баалаңыз: ${rateOrder.passengerName}"), style = MaterialTheme.typography.bodyMedium)
                    Text(t("Оценка влияет на рейтинг пассажира. Ваше имя он не увидит, только общий счёт.", "Баа жүргүнчүнүн рейтингине таасир этет. Атыңызды көрбөйт, жалпы эсепти гана көрөт."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.Center) {
                        (1..5).forEach { s ->
                            IconButton(onClick = { passengerStars = s; reasons.clear() }) {
                                Icon(
                                    Icons.Default.Star,
                                    contentDescription = "$s stars",
                                    tint = if (s <= passengerStars) UberAmber else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }
                    if (passengerStars == 5) {
                        if (favoriteChosen) {
                            Text(t("★ Пассажир в любимых: его заказы будут первыми", "★ Жүргүнчү сүйүктүүлөрдө: анын буйрутмалары биринчи"), color = UberGreen, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                        } else {
                            OutlinedButton(onClick = { favoriteChosen = true }, modifier = Modifier.fillMaxWidth().testTag("driver_favorite_passenger")) {
                                Text(t("☆ В любимые пассажиры", "☆ Сүйүктүү жүргүнчүлөргө"))
                            }
                        }
                    }
                    if (passengerStars < 5) {
                        Text(t("Что не так? Можно выбрать несколько:", "Эмне болду? Бир нечечесин тандасаңыз болот:"), style = MaterialTheme.typography.bodySmall)
                        androidx.compose.foundation.layout.FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            reasonList.forEach { r ->
                                FilterChip(
                                    selected = r in reasons,
                                    onClick = { if (r in reasons) reasons.remove(r) else reasons.add(r) },
                                    label = { Text(r) }
                                )
                            }
                        }
                        if (blockChosen) {
                            Text(t("✓ Этот пассажир больше не будет вам назначаться", "✓ Бул жүргүнчү сизге экинчи дайындалбайт"), color = UberGreen, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                        } else if (blockButtonVisible) {
                            OutlinedButton(
                                onClick = { blockChosen = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = com.example.ui.theme.UberRed),
                                modifier = Modifier.fillMaxWidth().testTag("driver_block_passenger")
                            ) { Text(t("Больше не назначать этого пассажира", "Бул жүргүнчүнү экинчи дайындабоо")) }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.submitDriverPassengerRating(passengerStars, reasons.toList(), blockChosen, favoriteChosen && passengerStars == 5) },
                    modifier = Modifier.fillMaxWidth().testTag("driver_rate_passenger_submit")
                ) {
                    Text(t("Оценить и продолжить работу", "Баалап, иштей берүү"), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        viewModel.submitDriverPassengerRating(passengerStars, reasons.toList(), blockChosen, favoriteChosen && passengerStars == 5)
                        if (state.driverOnline) viewModel.toggleDriverOnline()
                    },
                    modifier = Modifier.fillMaxWidth().testTag("driver_rate_passenger_and_offline")
                ) {
                    Text(t("Оценить и уйти с линии", "Баалап, линиядан чыгуу"), color = com.example.ui.theme.UberRed)
                }
            }
        )
    }

    if (showDriverQrDialog && state.driverAcceptedOrder != null) {
        val ord = state.driverAcceptedOrder
        ElqrPaymentDialog(
            title = t("Приём оплаты ELQR (Водитель)", "ELQR төлөмүн кабыл алуу (Айдоочу)"),
            amountSom = ord.grossFareSom,
            referenceCode = ord.id.takeLast(6),
            onConfirmPaid = {
                viewModel.markElqrPaymentDone(ord.grossFareSom, "Приём ELQR • ${ord.passengerName}")
                showDriverQrDialog = false
            },
            onDismiss = { showDriverQrDialog = false }
        )
    }

    if (showMeetGreetPlacard) {
        // The name comes from the order; without one the driver types it. Never a made-up guest.
        val orderSign = state.driverAcceptedOrder?.meetAndGreetSign?.takeIf { it.isNotBlank() }
        var typed by remember { mutableStateOf("") }
        var confirmed by remember { mutableStateOf(false) }
        if (orderSign != null || confirmed) {
            MeetAndGreetPlacardDialog(
                guestName = orderSign ?: typed.trim(),
                flightLabel = null,
                onDismiss = { showMeetGreetPlacard = false }
            )
        } else {
            AlertDialog(
                onDismissRequest = { showMeetGreetPlacard = false },
                title = { Text(t("Кого встречаете?", "Кимди тососуз?")) },
                text = {
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it.take(40) },
                        label = { Text(t("Имя пассажира", "Жүргүнчүнүн аты")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("placard_name_field")
                    )
                },
                confirmButton = {
                    TextButton(onClick = { confirmed = true }, enabled = typed.isNotBlank()) { Text(t("Показать табличку", "Тактайчаны көрсөтүү")) }
                },
                dismissButton = {
                    TextButton(onClick = { showMeetGreetPlacard = false }) { Text(t("Отмена", "Жокко чыгаруу")) }
                }
            )
        }
    }

    val activeOrderForChat = state.driverAcceptedOrder
    if (showDriverPassengerChat && activeOrderForChat != null) {
        androidx.compose.runtime.LaunchedEffect(state.driverActiveOrderMessages.size) { viewModel.markDriverChatSeen() }
        DriverSidePassengerChatOverlay(
            passengerName = activeOrderForChat.passengerName,
            messages = state.driverActiveOrderMessages,
            translateTargetLang = state.chatTranslateTargetLang,
            isTranslating = state.chatTranslating,
            onSelectTranslateLang = viewModel::setChatTranslateLang,
            onTranslateAll = viewModel::translateDriverSideChat,
            onSendDriverMessage = viewModel::sendDriverSideChatMessage,
            onDismiss = { showDriverPassengerChat = false },
            translate = viewModel::translateChatText
        )
    }
}

/**
 * Деньги: what I earned (period hero), what I owe, the daily goal, then the trip history by day.
 */
@Composable
private fun DriverEarningsTabContent(
    strings: KgStrings,
    state: KgTaxiUiState,
    onSelectShiftPass: (DriverShiftPass) -> Unit,
    onWithdrawEarnings: (bankName: String, targetAccount: String, amountSom: Int) -> Unit,
    onSupport: (String) -> Unit,
    onReport: (String, String, String) -> Unit,
    onRate: (String, Int) -> Unit,
    onTopupQr: (Int) -> Unit,
    onCloseQr: () -> Unit,
    onPayout: (Int, String) -> Unit,
    onLoadAccountNo: () -> Unit = {}
) {
    com.example.ui.components.DriverPageTheme(darkCards = true) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DriverPageTitle(t("Деньги", "Акча"))
        if (com.example.data.model.DemoExamples.ON && state.driverHistory.isEmpty()) Text(
            t("Это пример: ваших поездок пока нет. Здесь будет ваш заработок.", "Бул мисал: сапарларыңыз азырынча жок. Бул жерде кирешеңиз болот."),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("driver_money_example")
        )
        DriverEarningsHero(state)
        DriverAccountCard(state = state, onSupport = onSupport, onTopupQr = onTopupQr, onCloseQr = onCloseQr, onPayout = onPayout, onLoadAccountNo = onLoadAccountNo)
        DriverGoalCard(state = state)
        com.example.ui.components.DriverSummaryCard(state)
        com.example.ui.components.DriverBestTimesCard(state)
        com.example.ui.components.DriverExpensesCard(state)
        com.example.ui.components.DriverCarRemindersCard()
        DriverHistorySection(state = state, onReport = onReport, onRate = onRate)

        // Commission-free shift purchase (needs real payments)
        if (com.example.FeatureFlags.DRIVER_SHIFT_PASSES) DriverShiftPassCard(
            activePass = state.driverShiftPass,
            onSelectPass = onSelectShiftPass
        )
        // Demand forecast is invented data until there is real order history.
        if (com.example.FeatureFlags.SURGE_PRICING) {
            val hourlyForecast = remember(state.selectedCity.name) { KgGeoCatalog.hourlyDemandForecast(state.selectedCity) }
            DriverHourlyDemandChartCard(city = state.selectedCity, forecast = hourlyForecast)
        }
        // Passengers pay the driver directly (cash / transfer), so there is nothing to withdraw yet.
        if (com.example.FeatureFlags.ONLINE_PAYMENTS) DriverRatingsTipsAndPayoutSection(
            availableBalanceSom = state.driverTodayEarningsSom,
            tips = emptyList(),
            payouts = state.driverPayouts,
            onWithdrawEarnings = onWithdrawEarnings
        )
    }
    }
}

private fun startOfDay(millis: Long, field: Int? = null): Long = java.util.Calendar.getInstance().apply {
    timeInMillis = millis
    if (field == java.util.Calendar.WEEK_OF_YEAR) { firstDayOfWeek = java.util.Calendar.MONDAY; set(java.util.Calendar.DAY_OF_WEEK, java.util.Calendar.MONDAY) }
    if (field == java.util.Calendar.MONTH) set(java.util.Calendar.DAY_OF_MONTH, 1)
    set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
    set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
}.timeInMillis

/** Turquoise card on top: net income (after commission) for the chosen period, with a 7-day chart. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DriverEarningsHero(state: KgTaxiUiState) {
    var period by remember { mutableStateOf(EarningsPeriod.WEEK) }
    var pickedDay by remember { mutableStateOf<Long?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    val commission = state.ownerBankConfig.commissionPercent
    val now = System.currentTimeMillis()
    val (from, to) = when (period) {
        EarningsPeriod.DAY -> startOfDay(now) to Long.MAX_VALUE
        EarningsPeriod.WEEK -> startOfDay(now, java.util.Calendar.WEEK_OF_YEAR) to Long.MAX_VALUE
        EarningsPeriod.MONTH -> startOfDay(now, java.util.Calendar.MONTH) to Long.MAX_VALUE
        EarningsPeriod.DATE -> (pickedDay ?: startOfDay(now)).let { it to it + 24 * 60 * 60 * 1000L }
    }
    val trips = com.example.data.model.DemoExamples.rides(state.driverHistory).filter {
        it.status == com.example.data.firebase.RideStatus.COMPLETED && it.createdAtMillis >= from && it.createdAtMillis < to
    }
    val gross = trips.sumOf { it.priceSom }
    val net = trips.sumOf { com.example.util.OwnerPayoutGatewayClient.calculateOrderSplit(it.priceSom, state.commissionAt(it.createdAtMillis)).driverNetSom }
    val title = when (period) {
        EarningsPeriod.DAY -> t("Сегодня, чистыми", "Бүгүн, таза")
        EarningsPeriod.WEEK -> t("С понедельника, чистыми", "Дүйшөмбүдөн бери, таза")
        EarningsPeriod.MONTH -> t("С 1-го числа, чистыми", "1-числодон бери, таза")
        EarningsPeriod.DATE -> java.text.SimpleDateFormat("d MMMM yyyy", Locale("ru")).format(java.util.Date(from))
    }
    val onHero = Color.White
    Surface(shape = RoundedCornerShape(22.dp), color = DriverGreenDark, modifier = Modifier.fillMaxWidth().testTag("driver_earnings_periods")) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EarningsPeriod.values().forEach { p ->
                    val on = period == p
                    Surface(
                        onClick = { period = p; if (p == EarningsPeriod.DATE) showPicker = true },
                        shape = RoundedCornerShape(50),
                        color = if (on) onHero else onHero.copy(alpha = 0.14f),
                        modifier = Modifier.testTag("earnings_period_${p.name}")
                    ) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (p == EarningsPeriod.DATE) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = if (on) DriverGreenDark else onHero, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(p.label, style = MaterialTheme.typography.labelLarge, color = if (on) DriverGreenDark else onHero)
                        }
                    }
                }
            }
            // The picked date is the only period that its button does not name.
            if (period == EarningsPeriod.DATE) Text(title, style = MaterialTheme.typography.bodySmall, color = onHero.copy(alpha = 0.8f))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("$net ${t("сом", "сом")}", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = onHero, maxLines = 1)
                Text(
                    buildList {
                        add(t("${trips.size} ${tripsWordRu(trips.size)}", "${trips.size} сапар"))
                        if (period == EarningsPeriod.DAY && state.driverShiftHours > 0) add(t("${state.driverShiftHours} ч на линии", "${state.driverShiftHours} с линияда"))
                        if (gross > net) add(t("комиссия ${gross - net} сом", "комиссия ${gross - net} сом"))
                    }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = onHero.copy(alpha = 0.85f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
            }
            // Bars for the chosen period: hours of a day, days of the week, days of the month.
            val cal = java.util.Calendar.getInstance()
            fun netOf(r: com.example.data.firebase.SharedRide) =
                com.example.util.OwnerPayoutGatewayClient.calculateOrderSplit(r.priceSom, state.commissionAt(r.createdAtMillis)).driverNetSom
            val weekNames = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
            val weekFrom = startOfDay(now, java.util.Calendar.WEEK_OF_YEAR)
            val weekTrips = com.example.data.model.DemoExamples.rides(state.driverHistory).filter {
                it.status == com.example.data.firebase.RideStatus.COMPLETED && it.createdAtMillis >= weekFrom
            }
            val byDays = period == EarningsPeriod.DAY || period == EarningsPeriod.WEEK
            val buckets: List<Pair<String, Int>>
            val nowIdx: Int
            when {
                byDays -> {
                    buckets = weekNames.mapIndexed { i, d ->
                        d to weekTrips.filter { cal.timeInMillis = it.createdAtMillis; (cal.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7 == i }.sumOf { netOf(it) }
                    }
                    nowIdx = (java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7
                }
                period == EarningsPeriod.MONTH -> {
                    // Five bars: days 1–7, 8–14, 15–21, 22–28, 29 to the end of the month.
                    val days = java.util.Calendar.getInstance().getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
                    val ranges = listOf(1..7, 8..14, 15..21, 22..28, 29..days).filter { !it.isEmpty() }
                    buckets = ranges.map { r -> (if (r.first == r.last) "${r.first}" else "${r.first}–${r.last}") to trips.filter { cal.timeInMillis = it.createdAtMillis; cal.get(java.util.Calendar.DAY_OF_MONTH) in r }.sumOf { netOf(it) } }
                    val today = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_MONTH)
                    nowIdx = ranges.indexOfFirst { today in it }
                }
                else -> {
                    buckets = (0..23).map { h -> String.format(Locale.US, "%02d", h) to trips.filter { cal.timeInMillis = it.createdAtMillis; cal.get(java.util.Calendar.HOUR_OF_DAY) == h }.sumOf { netOf(it) } }
                    nowIdx = -1
                }
            }
            var selected by remember(period, pickedDay) { mutableStateOf<Int?>(null) }
            val maxV = buckets.maxOf { it.second }
            val bestIdx = if (maxV > 0) buckets.indexOfFirst { it.second == maxV } else -1
            Row(Modifier.fillMaxWidth().height(if (buckets.size <= 7) 76.dp else 60.dp).testTag("earnings_chart"), horizontalArrangement = Arrangement.spacedBy(if (buckets.size > 12) 2.dp else 6.dp), verticalAlignment = Alignment.Bottom) {
                buckets.forEachIndexed { i, (_, v) ->
                    val frac = if (maxV > 0) (v.toFloat() / maxV).coerceIn(0.05f, 1f) else 0.05f
                    Box(
                        Modifier.weight(1f).fillMaxHeight(),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            // The sum stands right on its bar, without a tap.
                            if (buckets.size <= 7 && v > 0) Text(
                                "$v", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false,
                                color = if (i == bestIdx) Color(0xFFFFD54F) else onHero.copy(alpha = 0.85f),
                                modifier = Modifier.wrapContentWidth(unbounded = true)
                            )
                            Box(
                                Modifier.fillMaxWidth().height(56.dp * frac)
                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                    .background(
                                        when {
                                            selected == i -> onHero
                                            i == bestIdx -> Color(0xFFFFD54F)
                                            i == nowIdx -> onHero
                                            else -> onHero.copy(alpha = if (v > 0) 0.45f else 0.2f)
                                        }
                                    )
                            )
                        }
                        // Whole column is the tap target, not only the bar.
                        Box(Modifier.fillMaxSize().clickable { selected = if (selected == i) null else i })
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (buckets.size > 12) 2.dp else 6.dp)) {
                buckets.forEachIndexed { i, (label, _) ->
                    val show = when {
                        buckets.size == 7 -> true
                        period == EarningsPeriod.MONTH -> true
                        else -> i % 6 == 0 || i == 23
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (show) Text(
                            if (buckets.size == 7) t(label, WEEK_DAYS_KG[label] ?: label) else label,
                            style = MaterialTheme.typography.labelSmall, color = onHero.copy(alpha = 0.8f), maxLines = 1, softWrap = false,
                            modifier = Modifier.wrapContentWidth(unbounded = true)
                        )
                    }
                }
            }
            // With the sums on the bars this line is needed only for the hours of a date, or an empty period.
            if (buckets.size > 7 || bestIdx < 0) Text(
                selected?.let { buckets[it].let { (l, v) -> (if (period == EarningsPeriod.DATE) "$l:00" else l) + " — $v " + t("сом", "сом") } }
                    ?: if (bestIdx >= 0) t("Лучшее: ", "Эң жакшысы: ") + buckets[bestIdx].first.let { d -> t(d, WEEK_DAYS_KG[d] ?: d) } + (if (period == EarningsPeriod.DATE) ":00" else "") + " — ${buckets[bestIdx].second} " + t("сом", "сом")
                    else t("Пока нет поездок за этот период", "Бул мезгилде сапар жок"),
                style = MaterialTheme.typography.bodySmall, color = onHero.copy(alpha = 0.85f)
            )
        }
    }
    if (showPicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = pickedDay ?: now)
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    // The picker gives UTC midnight; turn it into the local start of that day.
                    pickerState.selectedDateMillis?.let { utc ->
                        val u = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = utc }
                        pickedDay = java.util.Calendar.getInstance().apply {
                            clear(); set(u.get(java.util.Calendar.YEAR), u.get(java.util.Calendar.MONTH), u.get(java.util.Calendar.DAY_OF_MONTH))
                        }.timeInMillis
                    }
                    showPicker = false
                }) { Text(t("Готово", "Даяр")) }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text(t("Отмена", "Жокко чыгаруу")) } }
        ) { DatePicker(state = pickerState) }
    }
}

private enum class HistoryFilter { ALL, DONE, CANCELLED }

/** Trip history: filter, grouped by day, 20 at a time. */
@Composable
private fun RideDetailsDialog(ride: com.example.data.firebase.SharedRide, commission: Int, onReport: (text: String, rideId: String, topic: String) -> Unit, onRate: (String, Int) -> Unit, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var reportKind by remember { mutableStateOf<String?>(null) }
    val split = com.example.util.OwnerPayoutGatewayClient.calculateOrderSplit(ride.priceSom, commission)
    val done = ride.status == com.example.data.firebase.RideStatus.COMPLETED
    val cancelled = ride.status == com.example.data.firebase.RideStatus.CANCELLED
    @Composable
    fun line(label: String, value: String, color: Color = MaterialTheme.colorScheme.onSurface, bold: Boolean = false) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(110.dp))
            Text(value, style = MaterialTheme.typography.bodyMedium, color = color, fontWeight = if (bold) FontWeight.Bold else null, modifier = Modifier.weight(1f))
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text(t("Закрыть", "Жабуу"), color = inkGreen()) } },
        title = { Text(t("Детали поездки", "Сапардын чоо-жайы")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState()).testTag("driver_ride_details")) {
                rideTimes(ride).forEach { (name, value) -> line(name, value) }
                line(t("Откуда", "Кайдан"), ride.pickupAddress.ifBlank { "—" })
                ride.stopAddress?.takeIf { it.isNotBlank() }?.let { line(t("Остановка", "Аялдама"), it) }
                line(t("Куда", "Кайда"), ride.dropoffAddress.ifBlank { "—" })
                line(
                    t("Статус", "Абалы"),
                    when {
                        done -> t("Выполнен", "Аткарылды")
                        cancelled -> t("Отменён", "Жокко чыкты") + (ride.cancelReason?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")
                        else -> t("В работе", "Аткарылууда")
                    },
                    color = if (cancelled) UberRed else MaterialTheme.colorScheme.onSurface
                )
                ride.tariffName?.takeIf { it.isNotBlank() }?.let { line(t("Тариф", "Тариф"), it) }
                line(t("Оплата", "Төлөм"), when (ride.paymentMethod) {
                    "CARD" -> t("Картой в приложении", "Тиркемеде карта менен")
                    "TRANSFER" -> t("На вашу карту", "Картаңызга")
                    else -> t("Наличные или перевод", "Накталай же которуу")
                })
                line(t("Пассажир", "Жүргүнчү"), ride.passengerName.ifBlank { "—" })
                ride.comment?.takeIf { it.isNotBlank() }?.let { line(t("Комментарий", "Комментарий"), it) }
                ride.driverRating?.let { line(t("Вам поставили", "Сизге коюлду"), "★".repeat(it) + "☆".repeat((5 - it).coerceAtLeast(0))) }
                HorizontalDivider()
                if (ride.waitingFeeSom > 0) line(t("В том числе ожидание", "Анын ичинде күтүү"), "${ride.waitingFeeSom} сом")
                line(t("Цена", "Баасы"), "${ride.priceSom} сом")
                if (done) {
                    line(t("Комиссия", "Комиссия"), "−${ride.priceSom - split.driverNetSom} сом ($commission%)")
                    line(t("Вам", "Сизге"), "${split.driverNetSom} сом", color = inkGreen(), bold = true)
                }
                if (!com.example.data.model.DemoExamples.isDemo(ride.id)) {
                    HorizontalDivider()
                    if (done) {
                        var given by remember { mutableStateOf(ride.passengerRating ?: 0) }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text(if (ride.passengerRating != null) t("Вы оценили пассажира", "Жүргүнчүнү бааладыңыз") else t("Оценить пассажира", "Жүргүнчүнү баалоо"), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            (1..5).forEach { n ->
                                Text(
                                    if (n <= given) "★" else "☆",
                                    fontSize = 28.sp,
                                    color = inkGreen(),
                                    modifier = Modifier.clickable(enabled = ride.passengerRating == null && given == 0) { given = n; onRate(ride.id, n) }.padding(2.dp).testTag("driver_rate_$n")
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        val recent = System.currentTimeMillis() - ride.createdAtMillis < 24 * 3600_000L
                        if (ride.passengerPhone.isNotBlank() && recent) {
                            OutlinedButton(
                                onClick = { runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + ride.passengerPhone))) } },
                                modifier = Modifier.weight(1f).testTag("driver_ride_call")
                            ) { Text(t("Позвонить", "Чалуу")) }
                        }
                        if (done) {
                            OutlinedButton(
                                onClick = {
                                    val text = buildString {
                                        appendLine("KG Taxi · " + t("квитанция", "квитанция"))
                                        appendLine(ride.pickupAddress + " → " + ride.dropoffAddress)
                                        appendLine(t("Цена: ", "Баасы: ") + ride.priceSom + " " + t("сом", "сом"))
                                        appendLine(t("Комиссия: ", "Комиссия: ") + (ride.priceSom - split.driverNetSom) + " " + t("сом", "сом"))
                                        appendLine(t("Вам: ", "Сизге: ") + split.driverNetSom + " " + t("сом", "сом"))
                                        append(t("Заказ № ", "Буйрутма № ") + ride.id.take(8))
                                    }
                                    runCatching {
                                        context.startActivity(android.content.Intent.createChooser(
                                            android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text), null))
                                    }
                                },
                                modifier = Modifier.weight(1f).testTag("driver_ride_receipt")
                            ) { Text(t("Квитанция", "Квитанция")) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { reportKind = "complaint" }, modifier = Modifier.weight(1f).testTag("driver_ride_complain")) { Text(t("Пожаловаться", "Даттануу"), maxLines = 1) }
                        if (done) OutlinedButton(onClick = { reportKind = "payment" }, modifier = Modifier.weight(1f).testTag("driver_ride_payment")) { Text(t("Проблема с оплатой", "Төлөм көйгөйү"), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
                    }
                    reportKind?.let { kind ->
                        var note by remember(kind) { mutableStateOf("") }
                        Text(if (kind == "payment") t("Что случилось с оплатой?", "Төлөм менен эмне болду?") else t("Что случилось в поездке?", "Сапарда эмне болду?"), style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(note, { note = it.take(300) }, modifier = Modifier.fillMaxWidth().testTag("driver_ride_report_text"))
                        Button(
                            onClick = {
                                val head = if (kind == "payment") t("Проблема с оплатой", "Төлөм көйгөйү") else t("Жалоба на пассажира", "Жүргүнчүгө даттануу")
                                onReport("$head. ${ride.pickupAddress} → ${ride.dropoffAddress}. $note", ride.id, if (kind == "payment") "Оплата" else "Жалоба")
                                reportKind = null
                                onClose()
                            },
                            enabled = note.trim().length >= 5,
                            modifier = Modifier.fillMaxWidth().testTag("driver_ride_report_send")
                        ) { Text(t("Отправить в поддержку", "Колдоого жөнөтүү")) }
                    }
                }
            }
        }
    )
}

@Composable
private fun DriverHistorySection(state: KgTaxiUiState, onReport: (String, String, String) -> Unit, onRate: (String, Int) -> Unit) {
    var filter by remember { mutableStateOf(HistoryFilter.ALL) }
    var limit by remember { mutableIntStateOf(20) }
    val commission = state.ownerBankConfig.commissionPercent
    var opened by remember { mutableStateOf<com.example.data.firebase.SharedRide?>(null) }
    opened?.let { RideDetailsDialog(it, state.commissionAt(it.createdAtMillis), onReport, onRate) { opened = null } }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        Text(t("История поездок", "Сапарлар тарыхы"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        DriverChoiceChip(t("Все", "Баары"), filter == HistoryFilter.ALL, { filter = HistoryFilter.ALL; limit = 20 })
        DriverChoiceChip(t("Выполненные", "Аткарылган"), filter == HistoryFilter.DONE, { filter = HistoryFilter.DONE; limit = 20 })
        DriverChoiceChip(t("Отменённые", "Жокко чыккан"), filter == HistoryFilter.CANCELLED, { filter = HistoryFilter.CANCELLED; limit = 20 })
    }
    val history = com.example.data.model.DemoExamples.rides(state.driverHistory)
    val list = history.filter {
        when (filter) {
            HistoryFilter.ALL -> true
            HistoryFilter.DONE -> it.status == com.example.data.firebase.RideStatus.COMPLETED
            HistoryFilter.CANCELLED -> it.status == com.example.data.firebase.RideStatus.CANCELLED
        }
    }
    if (list.isEmpty()) {
        DriverEmptyState(
            Icons.Default.Receipt,
            if (history.isEmpty()) t("Поездок пока нет", "Азырынча сапар жок") else t("Ничего не найдено", "Эч нерсе табылган жок"),
            if (history.isEmpty()) t("Выйдите на линию — здесь появится каждая поездка и сколько вы получили.", "Линияга чыгыңыз — ар бир сапар жана канча алганыңыз ушул жерде көрүнөт.")
            else t("Попробуйте другой фильтр.", "Башка чыпканы тандаңыз.")
        )
        return
    }
    val today = startOfDay(System.currentTimeMillis())
    val dayFmt = remember { java.text.SimpleDateFormat("d MMMM", Locale("ru")) }
    val timeFmt = remember { java.text.SimpleDateFormat("HH:mm", Locale.US) }
    // Days are folded by default; tap a day to see its trips.
    var openDays by remember { mutableStateOf(setOf<Long>()) }
    list.take(limit).groupBy { if (it.createdAtMillis > 0) startOfDay(it.createdAtMillis) else 0L }.forEach { (day, rides) ->
        val dayNet = rides.filter { it.status == com.example.data.firebase.RideStatus.COMPLETED }
            .sumOf { com.example.util.OwnerPayoutGatewayClient.calculateOrderSplit(it.priceSom, commission).driverNetSom }
        val dayOpen = day in openDays
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { openDays = if (dayOpen) openDays - day else openDays + day }.padding(vertical = 4.dp).testTag("driver_history_day_$day")
        ) {
            DriverCaption(
                when {
                    day == 0L -> "—"
                    day == today -> t("Сегодня", "Бүгүн")
                    day == today - 24 * 3600_000L -> t("Вчера", "Кечээ")
                    else -> dayFmt.format(java.util.Date(day))
                },
                Modifier.weight(1f)
            )
            Text(
                (if (dayNet > 0) "+$dayNet сом • " else "") + t("${rides.size} ${tripsWordRu(rides.size)}", "${rides.size} сапар"),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Icon(if (dayOpen) androidx.compose.material.icons.Icons.Default.ExpandLess else androidx.compose.material.icons.Icons.Default.ExpandMore, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (dayOpen) DriverCard {
            rides.forEachIndexed { i, ride ->
                if (i > 0) HorizontalDivider()
                val done = ride.status == com.example.data.firebase.RideStatus.COMPLETED
                val cancelled = ride.status == com.example.data.firebase.RideStatus.CANCELLED
                val netSom = com.example.util.OwnerPayoutGatewayClient.calculateOrderSplit(ride.priceSom, commission).driverNetSom
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(enabled = !com.example.data.model.DemoExamples.isDemo(ride.id)) { opened = ride }.padding(vertical = 4.dp).testTag("driver_history_${ride.id}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${ride.pickupAddress} → ${ride.dropoffAddress}",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (cancelled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            listOfNotNull(
                                if (ride.createdAtMillis > 0) timeFmt.format(java.util.Date(ride.createdAtMillis)) else null,
                                when {
                                    cancelled -> t("отменён", "жокко чыкты")
                                    done -> t("${ride.priceSom} сом, комиссия ${ride.priceSom - netSom}", "${ride.priceSom} сом, комиссия ${ride.priceSom - netSom}")
                                    else -> t("в работе", "аткарылууда")
                                }
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (cancelled) com.example.ui.components.driverDanger() else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        if (done) "+$netSom" else "0",
                        fontWeight = FontWeight.SemiBold,
                        color = if (done) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
    if (list.size > limit) {
        OutlinedButton(onClick = { limit += 20 }, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().testTag("driver_history_more")) {
            Text(t("Показать ещё", "Дагы көрсөтүү"))
        }
    }
}

/** Авто: documents first (what can stop you working), then the fuel calculator folded. */
@Composable
private fun DriverVehicleAndDocsTabContent(
    strings: KgStrings,
    state: KgTaxiUiState,
    viewModel: KgTaxiViewModel,
) {
    com.example.ui.components.DriverPageTheme(darkCards = true) {
    var photoCheckOpen by remember { mutableStateOf(false) }
    val overdue = state.registration?.type == "driver" && viewModel.photoCheckOverdue()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DriverPageTitle(t("Авто", "Унаа"))
        if (state.driverCar.isNotBlank() || state.driverPlate.isNotBlank()) {
            DriverCarCard(state, viewModel)
        }
        if (overdue) {
            DriverCard(color = Color(0xFFFCEBEB), modifier = Modifier.testTag("driver_photo_check_card")) {
                Text(t("Фотоконтроль просрочен", "Фотоконтролдун мөөнөтү өттү"), fontWeight = FontWeight.Bold, color = Color(0xFF791F1F))
                Text(t("Пока не пройдёте, выйти на линию нельзя. Это займёт 2 минуты.", "Өтмөйүнчө линияга чыгууга болбойт. 2 мүнөт гана кетет."), style = MaterialTheme.typography.bodySmall, color = Color(0xFF791F1F))
                Button(
                    onClick = { photoCheckOpen = true },
                    colors = ButtonDefaults.buttonColors(containerColor = UberRed, contentColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("driver_photo_check_open")
                ) { Text(t("Пройти фотоконтроль", "Фотоконтролдон өтүү"), fontWeight = FontWeight.Bold) }
            }
        }
        DriverDocsCard(state = state, viewModel = viewModel)

        DriverFuelCalculatorCard(strings = strings, state = state, viewModel = viewModel)

        var trainingOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        com.example.ui.components.DriverCard(gap = 0.dp) {
            DriverMenuRow(Icons.Default.School, t("Обучение", "Окутуу"), note = t("Как пользоваться приложением", "Тиркемени кантип колдонуу керек"),
                modifier = Modifier.testTag("driver_training"), onClick = { trainingOpen = true })
        }
        if (trainingOpen) DriverTrainingPage(onClose = { trainingOpen = false })
    }
    if (photoCheckOpen) DriverPhotoControlPage(state = state, viewModel = viewModel, onClose = { photoCheckOpen = false })
    }
}

/** The driver's car: its photo from the photo check, name, number and days until the next check. */
@Composable
private fun DriverCarCard(state: KgTaxiUiState, viewModel: KgTaxiViewModel) {
    val camera = com.example.ui.components.rememberFrameCamera { viewModel.uploadDriverDocPhoto(com.example.data.firebase.RegPhoto.CAR_FRONT, it) }
    val gallery = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) viewModel.uploadDriverDocPhoto(com.example.data.firebase.RegPhoto.CAR_FRONT, uri) }
    var choosing by remember { mutableStateOf(false) }
    val busy = state.driverDocSending == com.example.data.firebase.RegPhoto.CAR_FRONT.id
    // Read again after a new photo is sent.
    val photo by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, state.driverPhotoCheckSending, state.driverDocPhotos, state.driverDocSending) {
        val data = viewModel.driverCarPhoto()
        value = data?.let { com.example.util.PhotoDecode.sampledAsync(it, 900) }
    }
    if (choosing) com.example.ui.components.PhotoActionsDialog(
        title = t("Фото машины", "Унаанын сүрөтү"),
        onCamera = { camera(com.example.data.firebase.RegPhoto.CAR_FRONT) },
        onGallery = { gallery.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onDelete = if (photo != null) ({ viewModel.deleteDriverPhoto(com.example.data.firebase.RegPhoto.CAR_FRONT) }) else null,
        onDismiss = { choosing = false }
    )
    val daysLeft = state.registration?.takeIf { it.type == "driver" }?.photoCheckAt?.let {
        Math.floorDiv(it + com.example.ui.PHOTO_CHECK_DAYS * 24 * 3600_000L - System.currentTimeMillis(), 24 * 3600_000L).toInt()
    }
    Surface(shape = RoundedCornerShape(20.dp), color = DriverGreenDark, modifier = Modifier.fillMaxWidth().testTag("driver_car_card")) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            // A small square photo; a tap takes a new one.
            Box(
                Modifier.size(96.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.18f))
                    .clickable(enabled = !busy) { choosing = true }.testTag("driver_car_photo"),
                contentAlignment = Alignment.Center
            ) {
                val image = photo
                if (busy) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(28.dp))
                else if (image != null) androidx.compose.foundation.Image(
                    image, contentDescription = null, modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                ) else Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = Color.White, modifier = Modifier.size(44.dp))
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(5.dp).size(30.dp)
                        .background(Color.Black.copy(alpha = 0.65f), androidx.compose.foundation.shape.CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = t("Заменить фото", "Сүрөттү алмаштыруу"), tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(state.driverCar.ifBlank { t("Машина", "Унаа") }, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                if (state.driverPlate.isNotBlank()) PlateBadge(state.driverPlate)
                if (viewModel.photoCheckOverdue()) DriverBadge(t("Фотоконтроль просрочен", "Фотоконтролдун мөөнөтү өттү"), BadgeKind.BAD)
                else if (daysLeft != null && daysLeft >= 0) DriverBadge(t("Фотоконтроль: $daysLeft дн.", "Фотоконтроль: $daysLeft күн"), BadgeKind.OK)
            }
        }
    }
}

/** White number plate with a black border, like the real one. */
@Composable
private fun PlateBadge(plate: String) {
    Surface(shape = RoundedCornerShape(6.dp), color = Color.White, border = androidx.compose.foundation.BorderStroke(1.5.dp, Color.Black)) {
        Text(plate, fontWeight = FontWeight.Bold, color = Color.Black, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

private fun driverPriorityPoints(viewModel: KgTaxiViewModel): Int = com.example.util.DriverPriority.points(viewModel.driverPriorityEarned())

/** Photo check tiles and document photos. */
@Composable
private fun DriverDocsCard(state: KgTaxiUiState, viewModel: KgTaxiViewModel) {
    LaunchedEffect(Unit) { viewModel.loadDriverDocPhotos() }
    DriverCard(
        title = if (state.registration?.type == "driver") t("Фотоконтроль", "Фотоконтроль") else t("Документы", "Документтер"),
        gap = 0.dp
    ) {
        if (state.registration?.type == "driver") {
            Spacer(Modifier.height(4.dp))
            PhotoControlTiles(state, viewModel)
            Spacer(Modifier.height(8.dp))
        }
        listOf(
            com.example.data.firebase.RegPhoto.TECH_PASSPORT to t("Техпаспорт авто", "Унаанын техпаспорту"),
            com.example.data.firebase.RegPhoto.INSURANCE to t("Полис ОСАГО (фото)", "ОСАГО полиси (сүрөт)"),
            com.example.data.firebase.RegPhoto.TAXI_LICENSE to t("Лицензия такси", "Такси лицензиясы")
        ).forEach { (kind, title) ->
            HorizontalDivider()
            DriverDocPhotoRow(kind, title, state, viewModel)
        }
        HorizontalDivider()
        DriverPayQrRow()
        state.driverDocuments.forEach { doc ->
            HorizontalDivider()
            DriverMenuRow(
                Icons.Default.Description, doc.title,
                note = doc.number,
                trailing = {
                    DriverBadge(
                        if (doc.daysRemaining < 0) t("истёк", "бүттү") else t("ещё ${doc.daysRemaining} дн.", "${doc.daysRemaining} күн калды"),
                        when { doc.daysRemaining < 0 -> BadgeKind.BAD; doc.daysRemaining <= com.example.util.DocExpiry.WARN_DAYS -> BadgeKind.WARN; else -> BadgeKind.OK }
                    )
                },
                onClick = if (doc.daysRemaining <= 30) ({ viewModel.renewDriverDocument(doc.id) }) else null
            )
        }
    }
}

/** The driver's own bank QR (a screenshot from the bank app): passengers scan it to pay by transfer. */
@Composable
private fun DriverPayQrRow() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val repo = remember { com.example.data.firebase.PayQrRepository(context) }
    val uid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
    var have by remember { mutableStateOf<Boolean?>(null) }
    var busy by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(uid) { have = uid?.let { repo.fetch(it) != null } ?: false }
    val gallery = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val ok = repo.save(uri)
                if (ok) have = true
                busy = false
                android.widget.Toast.makeText(context, if (ok) t("QR сохранён", "QR сакталды") else t("Не удалось сохранить QR. Проверьте интернет.", "QR сакталган жок. Интернетти текшериңиз."), android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }
    if (choosing) AlertDialog(
        onDismissRequest = { choosing = false },
        title = { Text(t("QR для оплаты", "Төлөм үчүн QR")) },
        text = { Text(t("Загрузите скриншот QR из вашего банковского приложения (MBank, O!Деньги и др.). Пассажир отсканирует его, чтобы заплатить вам. Это не QR лицевого счёта.", "Банк тиркемеңиздеги QR скриншотун жүктөңүз (MBank, O!Деньги ж.б.). Жүргүнчү сизге төлөө үчүн аны сканерлейт. Бул жеке эсептин QR эмес.")) },
        confirmButton = { TextButton(onClick = { choosing = false; gallery.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text(if (have == true) t("Заменить", "Алмаштыруу") else t("Выбрать из галереи", "Галереядан тандоо")) } },
        dismissButton = {
            Row {
                if (have == true) TextButton(onClick = { choosing = false; scope.launch { if (repo.delete()) have = false } }) { Text(t("Удалить", "Өчүрүү")) }
                TextButton(onClick = { choosing = false }) { Text(t("Закрыть", "Жабуу")) }
            }
        }
    )
    DriverMenuRow(
        Icons.Default.Description, t("QR для оплаты", "Төлөм үчүн QR"),
        note = if (have == true) t("Загружен. Пассажиры видят его в заказе", "Жүктөлдү. Жүргүнчүлөр аны буйрутмада көрөт") else t("Загрузите QR из банка: пассажир заплатит вам переводом", "Банктан QR жүктөңүз: жүргүнчү сизге которуу менен төлөйт"),
        trailing = { DriverBadge(if (busy) t("отправка…", "жөнөтүлүүдө…") else if (have == true) t("добавлен", "кошулду") else t("добавить", "кошуу"), if (have == true) BadgeKind.OK else BadgeKind.WARN) },
        modifier = Modifier.testTag("driver_pay_qr"),
        onClick = { if (!busy) choosing = true }
    )
}

/** One document: a photo from the camera or the gallery; the taxi park checks it. */
@Composable
private fun DriverDocPhotoRow(kind: com.example.data.firebase.RegPhoto, title: String, state: KgTaxiUiState, viewModel: KgTaxiViewModel) {
    val camera = com.example.ui.components.rememberFrameCamera { viewModel.uploadDriverDocPhoto(kind, it) }
    val sent = kind.id in state.driverDocPhotos
    val busy = state.driverDocSending == kind.id
    val gallery = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) viewModel.uploadDriverDocPhoto(kind, uri) }
    var choosing by remember { mutableStateOf(false) }
    if (choosing) com.example.ui.components.PhotoActionsDialog(
        title = title,
        onCamera = { camera(kind) },
        onGallery = { gallery.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onDelete = if (sent) ({ viewModel.deleteDriverPhoto(kind) }) else null,
        onDismiss = { choosing = false }
    )
    DriverMenuRow(
        Icons.Default.Description, title,
        note = if (kind.id in com.example.util.DriverPriority.DOCS && !sent) t("По желанию: +${com.example.util.DriverPriority.POINTS[kind.id]} баллов приоритета", "Каалооңуз боюнча: артыкчылыкка +${com.example.util.DriverPriority.POINTS[kind.id]} балл")
            else if (sent) t("Отправлено. Нажмите, чтобы заменить или удалить", "Жөнөтүлдү. Алмаштыруу же өчүрүү үчүн басыңыз") else t("Нажмите: камера или галерея", "Басыңыз: камера же галерея"),
        trailing = { DriverBadge(if (busy) t("отправка…", "жөнөтүлүүдө…") else if (sent) t("добавлен", "кошулду") else t("добавить", "кошуу"), if (sent) BadgeKind.OK else BadgeKind.WARN) },
        modifier = Modifier.testTag("doc_photo_${kind.id}"),
        onClick = { if (!busy) choosing = true }
    )
}

/** Fuel cost and the net profit of the shift; folded by default because it is used rarely. */
@Composable
private fun DriverFuelCalculatorCard(strings: KgStrings, state: KgTaxiUiState, viewModel: KgTaxiViewModel) {
    var open by remember { mutableStateOf(false) }
    val distVal = state.fuelDistanceKm.toDoubleOrNull() ?: 0.0
    val consVal = state.fuelConsumptionPer100.toDoubleOrNull() ?: 0.0
    val priceVal = state.fuelPriceSom.toDoubleOrNull() ?: 0.0
    val litersNeeded = (distVal / 100.0) * consVal
    val totalFuelSom = (litersNeeded * priceVal).toInt()
    val grossShift = state.driverTodayEarningsSom
    val commissionRate = state.ownerBankConfig.commissionPercent / 100.0
    val commissionSom = if (state.driverShiftPass != DriverShiftPass.NONE) state.driverShiftPass.costSom else (grossShift * commissionRate).toInt()
    val netShiftProfit = (grossShift - commissionSom - totalFuelSom).coerceAtLeast(0)
    val netPerHour = if (state.driverShiftHours > 0) (netShiftProfit / state.driverShiftHours).toInt() else 0
    DriverCard {
        Surface(onClick = { open = !open }, color = Color.Transparent, modifier = Modifier.fillMaxWidth().testTag("fuel_calc_toggle")) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                Icon(Icons.Default.LocalGasStation, contentDescription = null, tint = com.example.ui.components.driverAccent())
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(t("Топливо и прибыль", "Күйүүчү май жана пайда"), fontWeight = FontWeight.Bold)
                    Text(t("Сколько остаётся после бензина", "Бензинден кийин канча калат"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
            }
        }
        if (open) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(state.fuelDistanceKm, { viewModel.updateFuelInputs(it, state.fuelConsumptionPer100, state.fuelPriceSom) }, label = { Text("Км") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(state.fuelConsumptionPer100, { viewModel.updateFuelInputs(state.fuelDistanceKm, it, state.fuelPriceSom) }, label = { Text(t("Л/100км", "Л/100км")) }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(state.fuelPriceSom, { viewModel.updateFuelInputs(state.fuelDistanceKm, state.fuelConsumptionPer100, it) }, label = { Text(t("Сом/л", "Сом/л")) }, singleLine = true, modifier = Modifier.weight(1f))
            }
            BalanceLine(t("Бензин", "Бензин"), t("${String.format(Locale.US, "%.1f", litersNeeded)} л · $totalFuelSom сом", "${String.format(Locale.US, "%.1f", litersNeeded)} л · $totalFuelSom сом"))
            BalanceLine(t("Выручка за смену", "Нөөмөттүн түшүмү"), "$grossShift сом")
            BalanceLine(t("Комиссия", "Комиссия"), "−$commissionSom сом")
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Чистыми", "Таза"), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text(t("$netShiftProfit сом", "$netShiftProfit сом"), fontWeight = FontWeight.Bold, color = com.example.ui.components.driverAccent())
                    if (netPerHour > 0) Text(t("~$netPerHour сом/час", "~$netPerHour сом/саат"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Looks only: a press on the page is swallowed before it reaches a button; scrolling still works. */
private fun Modifier.blockTaps(): Modifier = this.pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            event.changes.forEach { if (it.changedToUp()) it.consume() }
        }
    }
}

/** Профиль: who I am, how well I work, then a short menu. */
@Composable
private fun DriverProStatusTabContent(
    state: KgTaxiUiState,
    viewModel: KgTaxiViewModel,
    onOpenMeetGreetPlacard: () -> Unit,
    onOpenVehicleTab: () -> Unit,
    onSignOut: () -> Unit
) {
    com.example.ui.components.DriverPageTheme(darkCards = true) {
    var settingsOpen by remember { mutableStateOf(false) }
    var helpOpen by remember { mutableStateOf(false) }
    var appOpen by remember { mutableStateOf(false) }
    var ratingOpen by remember { mutableStateOf(false) }
    var diagnosticsOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // Which tab of "Уровень и приоритет" is open, or null.
    var rankTab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // Not fully registered yet (not approved): the profile shows only the phone number.
    if (com.example.data.model.AppRole.DRIVER !in state.allowedRoles) {
        val phoneShown = state.profile.phone.ifBlank {
            com.example.util.RegistrationDraft.load(ctx)["phone"].orEmpty()
        }.ifBlank { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.phoneNumber.orEmpty() }
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(shape = RoundedCornerShape(22.dp), color = DriverGreenDark, modifier = Modifier.fillMaxWidth().testTag("driver_profile_phone_only")) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(t("Ваш номер телефона", "Телефон номериңиз"), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall)
                    Text(phoneShown.ifBlank { "—" }, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
            if (state.isSignedIn) DriverAccountExit(state, viewModel, onSignOut)
        }
        return@DriverPageTheme
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Driver card: name, rating, car with its number plate.
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = DriverGreenDark,
            modifier = Modifier.fillMaxWidth().testTag("driver_profile_card")
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    com.example.ui.components.DriverFaceAvatar(state.profile.displayName.trim().take(1).uppercase().ifBlank { "K" })
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            state.profile.displayName.ifBlank { t("Водитель KG Taxi", "KG Taxi айдоочусу") },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            t("Водитель · ${state.selectedCity.name}", "Айдоочу · ${state.selectedCity.name}"),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        state.driverCar.ifBlank { t("Машина не указана", "Унаа көрсөтүлгөн эмес") },
                        color = Color.White,
                        modifier = Modifier.weight(1f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    if (state.driverPlate.isNotBlank()) PlateBadge(state.driverPlate)
                }
                com.example.ui.components.RatingBadge(
                    stars = state.driverHistory.mapNotNull { it.driverRating },
                    praise = emptyList(),
                    notes = emptyList(),
                    modifier = Modifier.testTag("driver_rating_badge"),
                    onOpen = { ratingOpen = true }
                )
            }
        }

        // Level and priority as two squares; each opens the shared page on its own tab.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val rank = levelStatus(state)
            ProfileRankCard(Icons.Default.WorkspacePremium, levelName(rank.level), t("${rank.points} из ${rank.needed}", "${rank.needed} ичинен ${rank.points}"),
                Modifier.weight(1f).testTag("profile_level_tile")) { rankTab = "level" }
            val points = driverPriorityPoints(viewModel)
            ProfileRankCard(Icons.Default.Bolt, t("$points из ${com.example.util.DriverPriority.MAX}", "${com.example.util.DriverPriority.MAX} ичинен $points"), t("приоритет", "артыкчылык"),
                Modifier.weight(1f).testTag("profile_priority")) { rankTab = "priority" }
        }
        DriverQualityCard(state = state)

        var documentsCheck by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(Unit) { viewModel.loadDriverDocPhotos() }
        DriverCard(gap = 0.dp) {
            DriverMenuRow(
                Icons.Default.WorkspacePremium, t("Уровень и приоритет", "Деңгээл жана артыкчылык"),
                note = t("Чем больше баллов, тем раньше приходит заказ", "Балл канчалык көп болсо, буйрутма ошончолук эрте келет"),
                trailing = { DriverBadge("${levelName(levelStatus(state).level)} · ${driverPriorityPoints(viewModel)}", BadgeKind.OK) },
                modifier = Modifier.testTag("driver_level"),
                onClick = { rankTab = "priority" }
            )
            HorizontalDivider()
            val problems = driverProblemCount(viewModel)
            DriverMenuRow(
                Icons.Default.Troubleshoot, t("Диагностика", "Диагностика"),
                note = t("Что мешает выйти на линию", "Линияга чыгууга эмне тоскоол"),
                trailing = { DriverBadge(if (problems == 0) t("всё хорошо", "баары жакшы") else "$problems", if (problems == 0) BadgeKind.OK else BadgeKind.BAD) },
                modifier = Modifier.testTag("driver_diagnostics"),
                onClick = { diagnosticsOpen = true }
            )
            HorizontalDivider()
            val sent = com.example.data.firebase.RegPhoto.PHOTO_CHECK
                .filterNot { it in com.example.data.firebase.RegPhoto.PHOTO_CHECK_OPTIONAL }
                .all { it.id in state.driverDocPhotos } && !viewModel.photoCheckOverdue()
            DriverMenuRow(
                Icons.Default.PhotoCamera, t("Фотоконтроль", "Фотоконтроль"),
                note = t("Селфи, паспорт, права и машина", "Селфи, паспорт, күбөлүк жана унаа"),
                trailing = { DriverBadge(if (state.driverPhotoCheckSending) t("отправка…", "жөнөтүлүүдө…") else if (sent) t("отправлен", "жөнөтүлдү") else t("пройти", "өтүү"), if (sent) BadgeKind.OK else BadgeKind.WARN) },
                modifier = Modifier.testTag("driver_documents_check"),
                onClick = { documentsCheck = true }
            )
        }
        if (documentsCheck) DriverPhotoControlPage(state = state, viewModel = viewModel, onClose = { documentsCheck = false })

        DriverCard(gap = 0.dp) {
            // Language, theme, sound and the pages about the app.
            DriverMenuRow(Icons.Default.Settings, t("Настройки", "Жөндөөлөр"),
                modifier = Modifier.testTag("profile_app_settings"), onClick = { appOpen = true })
            HorizontalDivider()
            DriverMenuRow(Icons.Default.Tune, t("Настройки заказов", "Буйрутма жөндөөлөрү"),
                modifier = Modifier.testTag("profile_open_settings"), onClick = { settingsOpen = true })
            HorizontalDivider()
            // A courier has no car: no "Documents and car" row.
            if (!com.example.util.CourierMode.isCourierOnly(state.driverAllowedTariffs, true, null)) {
                DriverMenuRow(Icons.Default.Description, t("Документы и авто", "Документтер жана унаа"),
                    onClick = onOpenVehicleTab)
                HorizontalDivider()
            }
            DriverMenuRow(Icons.Default.FlightLand, t("Табличка в аэропорту", "Аэропорттогу тактайча"),
                modifier = Modifier.testTag("driver_open_vip_placard_button"), onClick = onOpenMeetGreetPlacard)
            HorizontalDivider()
            DriverMenuRow(Icons.Default.PersonAdd, t("Пригласить друга", "Досту чакыруу"), onClick = {
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_TEXT, t("KG Taxi: заказывай такси или работай водителем — регистрация прямо в приложении. Скачать: https://mramantur-site.vercel.app/", "KG Taxi: такси чакыр же айдоочу бол — каттоо түз эле тиркемеде. Жүктөө: https://mramantur-site.vercel.app/"))
                }
                ctx.startActivity(android.content.Intent.createChooser(send, t("Пригласить друга", "Досту чакыруу")))
            })
            HorizontalDivider()
            DriverMenuRow(Icons.Default.HelpOutline, t("Помощь и поддержка", "Жардам жана колдоо"),
                modifier = Modifier.testTag("profile_open_help"), onClick = { helpOpen = true })
        }

        if (state.isSignedIn) DriverAccountExit(state, viewModel, onSignOut)
    }

    if (diagnosticsOpen) DriverDiagnosticsPage(state = state, viewModel = viewModel, onClose = { diagnosticsOpen = false })
    if (appOpen) DriverSettingsPage(state = state, viewModel = viewModel, onClose = { appOpen = false })
    if (ratingOpen) DriverRatingPage(
        marks = state.driverHistory.mapNotNull { ride -> ride.driverRating?.let { it to ride.driverTags.map { tag -> com.example.ui.components.rateTagLabel(tag) } } },
        onClose = { ratingOpen = false }
    )
    rankTab?.let { tab -> DriverRankPage(state = state, viewModel = viewModel, startOnPriority = tab == "priority", onClose = { rankTab = null }) }
    if (settingsOpen) {
        com.example.ui.components.DriverLineSettingsSheet(
            state = state,
            onToggleTariff = viewModel::toggleDriverTariff,
            onSelectCity = viewModel::selectCity,
            onSetRadius = viewModel::setDriverPickupRadius,
            onSetVoice = viewModel::setDriverVoice,
            onSetHome = viewModel::setDriverHome,
            onStartErrand = viewModel::startDriverErrand,
            onSearchPlaces = viewModel::searchPlacesForPhoneOrder,
            onSetMinRating = viewModel::setDriverMinPassengerRating,
            onSetMinTripKm = viewModel::setDriverMinTripKm,
            onSetDeaf = viewModel::setDriverDeafMode,
            onSetTakesDelivery = viewModel::setDriverTakesDelivery,
            onSetTakesPets = viewModel::setDriverTakesPets,
            onSetArea = viewModel::setDriverArea,
            onToggleHomeMode = viewModel::toggleDriverHomeMode,
            onToggleLastOrder = viewModel::toggleDriverLastOrder,
            onDismiss = { settingsOpen = false }
        )
    }
    if (helpOpen) {
        val hidden = com.example.ui.components.dialogHiddenBottom()
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { helpOpen = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().padding(bottom = hidden).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DriverPageTitle(t("Помощь", "Жардам")) {
                        IconButton(onClick = { helpOpen = false }) { Icon(Icons.Default.Close, contentDescription = t("Закрыть", "Жабуу")) }
                    }
                    DriverHelpCard(sending = state.supportSending, onSend = { viewModel.sendSupportMessage(it, null) })
                }
            }
        }
    }
    }
}




private val WEEK_DAYS_KG = mapOf("Пн" to "Дш", "Вт" to "Шш", "Ср" to "Шр", "Чт" to "Бш", "Пт" to "Жм", "Сб" to "Иш", "Вс" to "Жк")

private enum class EarningsPeriod(private val ru: String, private val kg: String) {
    DAY("День", "Күн"), WEEK("Неделя", "Апта"), MONTH("Месяц", "Ай"), DATE("Дата", "Күнү");

    val label: String get() = t(ru, kg)
}



/** Sign out and delete the account, at the bottom of the driver's profile. */
@Composable
private fun DriverAccountExit(state: KgTaxiUiState, viewModel: KgTaxiViewModel, onSignOut: () -> Unit) {
    var deleting by remember { mutableStateOf(false) }
    OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth().testTag("driver_sign_out_button")) {
        Text(t("Выйти из аккаунта", "Аккаунттан чыгуу"))
    }
    TextButton(onClick = { deleting = true }, modifier = Modifier.fillMaxWidth().testTag("driver_delete_account_button")) {
        Text(t("Удалить аккаунт", "Аккаунтту өчүрүү"), color = Color(0xFFC62828))
    }
    if (deleting) DeleteAccountDialog(state, viewModel) { deleting = false }
}

/** Daily goal from the owner: N trips today gives a bonus (counted against the commission). */
@Composable
private fun DriverGoalCard(state: KgTaxiUiState) {
    val goal = state.appConfig.goalTrips
    val bonus = state.appConfig.goalBonusSom
    if (goal <= 0 || bonus <= 0) return
    val done = state.driverQuestTripsDone
    Surface(shape = RoundedCornerShape(18.dp), color = Color(0xFFFFF8E1), contentColor = Color(0xFF5D4037), modifier = Modifier.fillMaxWidth().testTag("driver_goal_card")) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = Color(0xFFF9A825))
                Spacer(Modifier.width(8.dp))
                Text(t("Цель дня: $goal ${tripsWordRu(goal)} → +$bonus сом", "Күндүк максат: $goal сапар → +$bonus сом"), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            }
            LinearProgressIndicator(
                progress = { (done.toFloat() / goal).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = Color(0xFFF9A825)
            )
            Text(
                if (done >= goal) t("Цель выполнена! Бонус $bonus сом зачтён в счёт комиссии.", "Максат аткарылды! $bonus сом бонус комиссиянын эсебине кошулду.")
                else t("Сделано $done из $goal. Осталось ${goal - done}.", "$done/$goal аткарылды. ${goal - done} калды."),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

/** What the driver owes the service (commission from cash trips); details fold away. */
@Composable
private fun DriverBalanceCard(state: KgTaxiUiState, onSupport: (String) -> Unit) {
    val b = state.driverBalance
    val debt = b.debtSom
    var details by remember { mutableStateOf(false) }
    var askedPay by remember { mutableStateOf(false) }
    DriverCard(
        modifier = Modifier.testTag("driver_balance_card"),
        border = if (debt > 0) androidx.compose.foundation.BorderStroke(1.dp, UberRed.copy(alpha = 0.6f)) else null
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        debt > 0 -> t("Долг сервису", "Кызматка карыз")
                        debt < 0 -> t("Сервис должен вам", "Кызмат сизге карыз")
                        else -> t("Расчёт с сервисом", "Кызмат менен эсептешүү")
                    },
                    fontWeight = FontWeight.Bold
                )
                if (debt == 0) Text(t("Долга нет — всё оплачено", "Карыз жок — баары төлөндү"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (debt != 0) Text(
                com.example.i18n.t("${kotlin.math.abs(debt)} сом", "${kotlin.math.abs(debt)} сом"),
                fontSize = 22.sp, fontWeight = FontWeight.Bold,
                color = if (debt > 0) com.example.ui.components.driverDanger() else com.example.ui.components.driverAccent()
            )
            else DriverBadge(t("Оплачено", "Төлөндү"), BadgeKind.OK)
        }
        val limit = state.appConfig.debtLimitSom
        if (debt > 0 && limit > 0) Text(
            if (debt <= limit && debt * 10 >= limit * 7) t("Скоро лимит: ещё ${limit - debt} сом долга — и выйти на линию будет нельзя. Оплатите сейчас.", "Лимитке аз калды: дагы ${limit - debt} сом кошулса, линияга чыгууга болбойт. Азыр төлөңүз.")
            else if (debt > limit) t("Долг больше $limit сом — выйти на линию нельзя, пока не оплатите.", "Карыз $limit сомдон ашты — төлөмөйүнчө линияга чыгууга болбойт.")
            else t("Если долг станет больше $limit сом, выйти на линию будет нельзя.", "Карыз $limit сомдон ашса, линияга чыгууга болбойт."),
            style = MaterialTheme.typography.bodySmall,
            color = if (debt * 10 >= limit * 7) com.example.ui.components.driverDanger() else MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (debt > 0 && state.appConfig.payPhone.isNotBlank()) PayCommission(
            state.appConfig.payPhone, state.appConfig.payName, state.profile.displayName,
            t("Комиссия KG Taxi: $debt сом. Водитель: ${state.profile.displayName}. Чек прикрепляю.", "KG Taxi комиссиясы: $debt сом. Айдоочу: ${state.profile.displayName}. Чекти тиркеп жатам.")
        )
        else if (debt > 0) {
            Text(
                t("Номер для оплаты ещё не указан. Напишите в поддержку — подскажем, куда перевести, и отметим оплату.", "Төлөм номери азырынча көрсөтүлгөн эмес. Колдоо кызматына жазыңыз — кайда которууну айтып, төлөмдү белгилейбиз."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
                onClick = {
                    onSupport(t("Мой долг по комиссии $debt сом. Подскажите номер, куда перевести.", "Комиссия боюнча карызым $debt сом. Кайда которууну айтып бериңизчи."))
                    askedPay = true
                },
                enabled = !askedPay,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("driver_ask_pay_number")
            ) {
                Icon(if (askedPay) Icons.Default.Check else Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (askedPay) t("Отправлено — ответим в поддержке", "Жөнөтүлдү — колдоодо жооп беребиз") else t("Спросить, куда платить", "Кайда төлөөнү суроо"))
            }
        }
        TextButton(onClick = { details = !details }, contentPadding = PaddingValues(0.dp), modifier = Modifier.testTag("driver_balance_details")) {
            Text(if (details) t("Скрыть подробности", "Майда-чүйдөсүн жашыруу") else t("Как посчитано", "Кантип эсептелди"), color = com.example.ui.components.driverAccent())
            Icon(if (details) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null, tint = com.example.ui.components.driverAccent())
        }
        if (details) {
            BalanceLine(t("Комиссия с поездок за наличные", "Накталай сапарлардын комиссиясы"), "${b.commissionSom} сом")
            if (b.intercityCommissionSom > 0) BalanceLine(t("Комиссия с мест в межгороде", "Шаар аралык орундардын комиссиясы"), "${b.intercityCommissionSom} сом")
            if (b.taxSom > 0) BalanceLine(t("Налог и Соцфонд государству", "Мамлекетке салык жана Соцфонд"), "${b.taxSom} сом")
            if (b.parkSom > 0) BalanceLine(t("Доля таксопарка", "Таксопарктын үлүшү"), "${b.parkSom} сом")
            if (b.cardPayoutSom > 0) BalanceLine(t("Вам за поездки по карте", "Карта менен төлөнгөн сапарлар үчүн сизге"), "−${b.cardPayoutSom} сом")
            if (b.bonusSom > 0) BalanceLine(t("Бонусы за цели (${b.bonusDays} дн.)", "Максат бонустары (${b.bonusDays} күн)"), "−${b.bonusSom} сом")
            BalanceLine(t("Уже оплачено", "Буга чейин төлөндү"), "−${b.paidSom} сом")
        }
    }
}

/** Prepaid mode: what is left on the account and how to top it up. */
@Composable
private fun DriverAccountCard(
    state: KgTaxiUiState,
    onSupport: (String) -> Unit,
    onTopupQr: (Int) -> Unit,
    onCloseQr: () -> Unit,
    onPayout: (Int, String) -> Unit,
    onLoadAccountNo: () -> Unit = {}
) {
    val b = state.driverBalance
    val account = b.accountSom
    var details by remember { mutableStateOf(false) }
    var asked by remember { mutableStateOf(false) }
    DriverCard(
        modifier = Modifier.testTag("driver_account_card"),
        border = if (account <= 0) androidx.compose.foundation.BorderStroke(1.dp, UberRed.copy(alpha = 0.6f)) else null
    ) {
        val doneTrips = state.driverHistory.count { it.status == com.example.data.firebase.RideStatus.COMPLETED }
        val avgCommission = if (doneTrips >= 3 && b.commissionSom > 0) b.commissionSom / doneTrips else 0
        val context = androidx.compose.ui.platform.LocalContext.current
        val number = state.driverAccountNo
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                var copied by remember { mutableStateOf(false) }
                Text(t("Лицевой счёт", "Жеке эсеп"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (number.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(number.chunked(3).joinToString(" "), fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = com.example.ui.components.driverAccent(), modifier = Modifier.testTag("driver_account_number"))
                        androidx.compose.material3.IconButton(onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(number)); copied = true }, modifier = Modifier.testTag("copy_account_number")) {
                            Icon(if (copied) Icons.Default.Check else Icons.Default.ContentCopy, contentDescription = if (copied) t("Скопировано", "Көчүрүлдү") else t("Скопировать", "Көчүрүү"), tint = com.example.ui.components.driverAccent(), modifier = Modifier.size(18.dp))
                        }
                    }
                } else {
                    LaunchedEffect(Unit) { onLoadAccountNo() }
                    Text(t("загружается…", "жүктөлүүдө…"), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = onLoadAccountNo, modifier = Modifier.testTag("reload_account_number")) { Text(t("Обновить", "Жаңыртуу"), color = com.example.ui.components.driverAccent()) }
                }
                Text(t("Остаток на счёте", "Эсептеги калдык"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    com.example.i18n.t("$account сом", "$account сом"),
                    fontSize = 28.sp, fontWeight = FontWeight.Bold,
                    color = if (account <= 0) com.example.ui.components.driverDanger() else com.example.ui.components.driverAccent()
                )
            }
            run {
                val link = state.qrTopupLink
                Box(
                    Modifier.size(132.dp).clip(RoundedCornerShape(10.dp)).background(Color.White)
                        .clickable(enabled = link != null) { runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(link))) } }
                        .testTag("account_qr_box"),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        state.qrTopupBusy -> CircularProgressIndicator(modifier = Modifier.size(28.dp), color = Color(0xFF2E9E8F))
                        link != null -> androidx.compose.foundation.Image(remember(link) { topupQrBitmap(link) }, contentDescription = "QR", modifier = Modifier.fillMaxSize().padding(4.dp))
                        else -> Text(if (state.qrTopupOn) t("QR пока недоступен", "QR азырынча жеткиликсиз") else t("QR появится после подключения оплаты", "QR төлөм кошулгандан кийин чыгат"), color = Color(0xFF444444), fontSize = 11.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(6.dp))
                    }
                }
            }
        }
        if (state.driverAccountNo.isNotEmpty() && !state.qrTopupOn) Text(
            t("Пишите номер счёта в комментарии к переводу.", "Которууда комментарийге эсеп номерин жазыңыз."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        run {
            // One permanent QR for the account number: no sums to pick. It appears by itself.
            LaunchedEffect(state.qrTopupOn, state.driverAccountNo, state.qrTopupLink) {
                if (state.qrTopupOn && state.driverAccountNo.isNotEmpty() && state.qrTopupLink == null && !state.qrTopupBusy) onTopupQr(0)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    val link = state.qrTopupLink
                    if (link != null) runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(link))) }
                    else if (state.qrTopupOn) onTopupQr(0)
                    else android.widget.Toast.makeText(context, t("QR пока не подключён. Переведите на номер счёта ${state.driverAccountNo} и напишите его в комментарии.", "QR азырынча кошула элек. Эсеп номерине которуп, комментарийге жазыңыз."), android.widget.Toast.LENGTH_LONG).show()
                },
                enabled = !state.qrTopupBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).testTag("topup_open_bank")
            ) { Text(if (state.qrTopupLink != null) t("Открыть в банке", "Банкта ачуу") else t("Как пополнить", "Кантип толуктоо"), maxLines = 1) }
            OutlinedButton(
                onClick = { details = !details },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).testTag("driver_balance_details")
            ) { Text(if (details) t("Скрыть", "Жашыруу") else t("История", "Тарых"), maxLines = 1) }
            }
        }
        // Only money that came by card can be taken out, and part of the account stays for tomorrow.
        // The server makes the final count.
        val canTake = minOf(state.driverBalance.accountSom - state.payoutKeepSom, state.driverBalance.cardPayoutSom)
        if (state.payoutOn && canTake >= 100) {
            var asking by remember { mutableStateOf(false) }
            OutlinedButton(
                onClick = { asking = true },
                enabled = !state.payoutBusy,
                modifier = Modifier.fillMaxWidth().testTag("withdraw_to_card")
            ) { Text(t("Вывести на карту", "Картага чыгаруу")) }
            Text(
                t("${state.payoutKeepSom} сом всегда остаются на счёте, чтобы завтра сразу работать.",
                    "Эртең дароо иштеш үчүн ${state.payoutKeepSom} сом ар дайым эсепте калат."),
                style = MaterialTheme.typography.bodySmall
            )
            if (asking) PayoutDialog(canTake, onClose = { asking = false }) { sum, phone ->
                asking = false
                onPayout(sum, phone)
            }
        }
        if (state.appConfig.payPhone.isNotBlank()) PayCommission(
            state.appConfig.payPhone, state.appConfig.payName, state.profile.displayName,
            t(
                "Пополнение счёта KG Taxi ${if (number.isEmpty()) "" else "№ $number. "}Водитель: ${state.profile.displayName}. Чек прикрепляю.",
                "KG Taxi эсебин толуктоо ${if (number.isEmpty()) "" else "№ $number. "}Айдоочу: ${state.profile.displayName}. Чекти тиркеп жатам."
            )
        )
        if (details) {
            BalanceLine(t("Вы пополнили", "Сиз толуктадыңыз"), "${b.paidSom} сом")
            if (b.cardPayoutSom > 0) BalanceLine(t("Вам за поездки по карте", "Карта менен төлөнгөн сапарлар үчүн сизге"), "+${b.cardPayoutSom} сом")
            if (b.bonusSom > 0) BalanceLine(t("Бонусы за цели (${b.bonusDays} дн.)", "Максат бонустары (${b.bonusDays} күн)"), "+${b.bonusSom} сом")
            BalanceLine(t("Комиссия с поездок", "Сапарлардын комиссиясы"), "−${b.commissionSom} сом")
            if (b.intercityCommissionSom > 0) BalanceLine(t("Комиссия с мест в межгороде", "Шаар аралык орундардын комиссиясы"), "−${b.intercityCommissionSom} сом")
            if (b.taxSom > 0) BalanceLine(t("Налог и Соцфонд государству", "Мамлекетке салык жана Соцфонд"), "−${b.taxSom} сом")
            if (b.parkSom > 0) BalanceLine(t("Доля таксопарка", "Таксопарктын үлүшү"), "−${b.parkSom} сом")
        }
    }
}

private fun topupQrBitmap(link: String): androidx.compose.ui.graphics.ImageBitmap {
    val size = 600
    val dots = com.google.zxing.qrcode.QRCodeWriter().encode(link, com.google.zxing.BarcodeFormat.QR_CODE, size, size)
    val pixels = IntArray(size * size) { if (dots[it % size, it / size]) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
    return android.graphics.Bitmap.createBitmap(pixels, size, size, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}

/**
 * The bank's QR for this account. The driver's own phone cannot scan its own screen,
 * so the main button opens the same payment in the bank app.
 */
@Composable
private fun TopupQrDialog(link: String, accountNo: String, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val picture = remember(link) {
        val size = 600
        val dots = com.google.zxing.qrcode.QRCodeWriter().encode(link, com.google.zxing.BarcodeFormat.QR_CODE, size, size)
        val pixels = IntArray(size * size) { if (dots[it % size, it / size]) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
        android.graphics.Bitmap.createBitmap(pixels, size, size, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        title = { Text(t("Лицевой счёт $accountNo", "Жеке эсеп $accountNo")) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.foundation.Image(picture, contentDescription = "QR", modifier = Modifier.size(220.dp))
                Text(t("Деньги зачислятся сами.", "Акча өзү эсепке түшөт."), style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = {
            Button(
                onClick = { runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(link))) } },
                modifier = Modifier.testTag("topup_open_bank")
            ) { Text(t("Открыть в банке", "Банкта ачуу")) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(t("Закрыть", "Жабуу")) } }
    )
}

/** How much and to which phone number the driver's card is linked. */
@Composable
private fun PayoutDialog(maxSom: Int, onClose: () -> Unit, onSend: (Int, String) -> Unit) {
    var sum by remember { mutableStateOf(maxSom.toString()) }
    var digits by remember { mutableStateOf("") }
    val amount = sum.toIntOrNull() ?: 0
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        title = { Text(t("Вывести на карту", "Картага чыгаруу")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    value = sum,
                    onValueChange = { v -> sum = v.filter { it.isDigit() }.take(6) },
                    label = { Text(t("Сумма, от 100 сом", "Сумма, 100 сомдон")) },
                    singleLine = true
                )
                androidx.compose.material3.OutlinedTextField(
                    value = digits,
                    onValueChange = { v -> digits = v.filter { it.isDigit() }.take(9) },
                    prefix = { Text("+996 ") },
                    label = { Text(t("Телефон вашей карты", "Картаңыздын телефону")) },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSend(amount, "+996$digits") },
                enabled = amount in 100..maxSom && digits.length == 9,
                modifier = Modifier.testTag("withdraw_send")
            ) { Text(t("Отправить", "Жөнөтүү")) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(t("Отмена", "Жокко чыгаруу")) } }
    )
}

/** The owner's number to send money to, and a ready message for the receipt. */
@Composable
private fun PayCommission(phone: String, name: String, driverName: String, message: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    BalanceLine(t("Куда перевести (MBank)", "Кайда которуу (MBank)"), phone)
    if (name.isNotBlank()) BalanceLine(t("Получатель", "Алуучу"), name)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(phone)); copied = true },
            modifier = Modifier.weight(1f).testTag("copy_pay_phone")
        ) { Text(if (copied) t("Скопировано", "Көчүрүлдү") else t("Скопировать номер", "Номерди көчүрүү")) }
        Button(
            onClick = {
                val link = "https://wa.me/" + phone.filter { it.isDigit() } + "?text=" + android.net.Uri.encode(message)
                runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(link))) }
            },
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
            modifier = Modifier.weight(1f).testTag("send_pay_receipt")
        ) { Text(t("Отправить чек", "Чек жөнөтүү")) }
    }
}

@Composable
private fun BalanceLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

private val driverFaq get() = listOf(
    t("Как выйти на линию?", "Линияга кантип чыгам?") to t("На вкладке «Заказы» нажмите большую кнопку GO. Чтобы уйти — «Уйти с линии» или включите «Последний заказ».", "«Буйрутмалар» бөлүмүндө чоң GO баскычын басыңыз. Чыгуу үчүн — «Линиядан чыгуу» же «Акыркы буйрутма»."),
    t("Почему нет заказов?", "Эмне үчүн буйрутма жок?") to t("Проверьте тарифы и радиус подачи в настройках (кнопка справа вверху). Включите карту спроса — там видно, где ждут машину.", "Жөндөөлөрдөн тарифтерди жана радиусту текшериңиз (жогорку оң баскыч). Суроо-талап картасын күйгүзүңүз — унаа кайда күтүлүп жатканы көрүнөт."),
    t("Как работает «Домой»?", "«Үйгө» кантип иштейт?") to t("Укажите дом в настройках. Включайте «Домой» до 2 раз в день — будут приходить заказы в сторону дома.", "Жөндөөлөрдө үйүңүздү көрсөтүңүз. «Үйгө» режимин күнүнө 2 жолуга чейин күйгүзсөңүз, үй тарапка буйрутмалар келет."),
    t("Почему нельзя выйти на линию?", "Эмне үчүн линияга чыга албайм?") to t("После 12 часов на линии нужен отдых 6 часов. Также нельзя выйти, если на лицевом счёте пусто или долг по комиссии больше лимита.", "Линияда 12 сааттан кийин 6 саат эс алуу керек. Жеке эсеп бош болсо же комиссия карызы чектен ашса да чыгууга болбойт."),
    t("Как платить комиссию?", "Комиссияны кантип төлөйм?") to t("Всё видно во вкладке «Деньги». Если там «Лицевой счёт», пополняйте его заранее: комиссия списывается сама после каждой поездки. Если там долг — переведите его владельцу сервиса.", "Баары «Акча» бөлүмүндө көрүнөт. «Жеке эсеп» болсо, аны алдын ала толуктаңыз: комиссия ар бир сапардан кийин өзү алынат. Карыз болсо — кызмат ээсине которуңуз."),
    t("Пассажир хочет изменить маршрут", "Жүргүнчү маршрутту өзгөрткүсү келет") to t("Появится окно с новым адресом и ценой. Нажмите «Да, поеду» или «Нет» — без вашего согласия маршрут не меняется.", "Жаңы дарек жана баа менен терезе чыгат. «Ооба, барам» же «Жок» басыңыз — макулдугуңузсуз маршрут өзгөрбөйт."),
    t("Что делать при ДТП или опасности?", "Кырсыкта же коркунучта эмне кылуу керек?") to t("Нажмите SOS в поездке. При отмене заказа выберите причину — так мы быстрее разберёмся.", "Сапар учурунда SOS басыңыз. Буйрутманы жокко чыгарганда себебин тандаңыз — ошондо тезирээк аныктайбыз.")
)

/** FAQ for drivers and a message to support. */
@Composable
private fun DriverHelpCard(sending: Boolean, onSend: (String) -> Unit) {
    var open by remember { mutableStateOf<Int?>(null) }
    var write by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().testTag("driver_help_card")) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.HelpOutline, contentDescription = null, tint = inkGreen())
                Spacer(Modifier.width(8.dp))
                Text(t("Помощь водителю", "Айдоочуга жардам"), fontWeight = FontWeight.Bold)
            }
            driverFaq.forEachIndexed { i, (q, a) ->
                Surface(onClick = { open = if (open == i) null else i }, color = Color.Transparent, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(q, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Icon(if (open == i) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
                        }
                        if (open == i) Text(a, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            OutlinedButton(onClick = { write = true }, modifier = Modifier.fillMaxWidth().testTag("driver_help_write")) {
                Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(t("Написать в поддержку", "Колдоо кызматына жазуу"))
            }
        }
    }
    if (write) {
        AlertDialog(
            onDismissRequest = { write = false },
            title = { Text(t("Написать в поддержку", "Колдоо кызматына жазуу")) },
            text = {
                OutlinedTextField(value = text, onValueChange = { text = it.take(1000) }, label = { Text(t("Опишите вопрос", "Сурооңузду жазыңыз")) }, minLines = 4, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = { Button(onClick = { onSend(text); text = ""; write = false }, enabled = text.isNotBlank() && !sending) { Text(t("Отправить", "Жөнөтүү")) } },
            dismissButton = { TextButton(onClick = { write = false }) { Text(t("Отмена", "Жокко чыгаруу")) } }
        )
    }
}


/** Photo check every 30 days: the car from all sides, the interior and the driver's face. */
@Composable
internal fun DriverPhotoCheckDialog(
    state: KgTaxiUiState,
    viewModel: KgTaxiViewModel,
    onClose: () -> Unit,
    steps: List<com.example.data.firebase.RegPhoto> = com.example.data.firebase.RegPhoto.PHOTO_CHECK
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // Saved, so that steps already taken survive if the phone restarts the screen for the camera.
    val photos = androidx.compose.runtime.saveable.rememberSaveable(
        saver = androidx.compose.runtime.saveable.listSaver<androidx.compose.runtime.snapshots.SnapshotStateMap<com.example.data.firebase.RegPhoto, android.net.Uri>, String>(
            save = { map -> map.map { "${it.key.name}|${it.value}" } },
            restore = { list ->
                mutableStateMapOf<com.example.data.firebase.RegPhoto, android.net.Uri>().apply {
                    list.forEach { put(com.example.data.firebase.RegPhoto.valueOf(it.substringBefore('|')), android.net.Uri.parse(it.substringAfter('|'))) }
                }
            }
        )
    ) { mutableStateMapOf<com.example.data.firebase.RegPhoto, android.net.Uri>() }
    var step by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    var faceData by remember { mutableStateOf<String?>(null) }
    var faceProblem by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val kind = steps[step]
    val face = com.example.data.firebase.RegPhoto.DRIVER_FACE
    val optional = kind in com.example.data.firebase.RegPhoto.PHOTO_CHECK_OPTIONAL
    val done = if (kind == face) faceData != null else kind in photos
    val complete = (face !in steps || faceData != null) && steps.all { it in photos || it in com.example.data.firebase.RegPhoto.PHOTO_CHECK_OPTIONAL }
    fun checkFace(uri: android.net.Uri) {
        faceData = null
        faceProblem = null
        checking = true
        scope.launch {
            when (val result = com.example.util.checkFacePhoto(context.applicationContext, uri)) {
                is com.example.util.FaceResult.Ok -> faceData = result.data
                is com.example.util.FaceResult.Bad -> faceProblem = result.reason
            }
            checking = false
        }
    }
    fun taken(k: com.example.data.firebase.RegPhoto, uri: android.net.Uri) {
        photos[k] = uri
        if (k == face) checkFace(uri) else if (step < steps.lastIndex) step++
    }
    // After a restart the face photo is still there, but its check has to be run again.
    LaunchedEffect(Unit) { photos[face]?.let { if (faceData == null && !checking) checkFace(it) } }
    val hidden = com.example.ui.components.dialogHiddenBottom()
    androidx.compose.ui.window.Dialog(
        onDismissRequest = { if (!state.driverPhotoCheckSending) onClose() },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(bottom = hidden)) {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose, enabled = !state.driverPhotoCheckSending) { Icon(Icons.Default.Close, contentDescription = t("Закрыть", "Жабуу")) }
                    Text(t("Фотоконтроль", "Фотоконтроль"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(t("Шаг ${step + 1} из ${steps.size}", "${steps.size} кадамдын ${step + 1}-кадамы"), modifier = Modifier.padding(end = 12.dp).testTag("photo_check_step"))
                }
                LinearProgressIndicator(progress = { (step + 1f) / steps.size }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), color = DriverGreen)
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        when {
                            kind == face -> t("Только ваше лицо: прямо в камеру, без очков и головного убора, на светлом месте.", "Жүзүңүз гана: камерага түз, көз айнексиз жана баш кийимсиз, жарык жерде.")
                            kind in com.example.data.firebase.RegPhoto.CAR -> t("Снимите машину прямо сейчас: номер должен быть виден спереди и сзади.", "Унааны азыр тартыңыз: номер алдынан жана артынан көрүнүшү керек.")
                            optional -> t("Снимите документ целиком. Этот шаг можно пропустить.", "Документти толук тартыңыз. Бул кадамды өткөрүп жиберсе болот.")
                            else -> t("Снимите документ целиком: все буквы должны читаться.", "Документти толук тартыңыз: бардык тамгалар окулушу керек.")
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    androidx.compose.runtime.key(kind) { PhotoSlot(kind, photos[kind]) { taken(kind, it) } }
                    if (kind == face) {
                        if (checking) Text(t("Проверяем фото…", "Сүрөт текшерилүүдө…"), fontWeight = FontWeight.SemiBold)
                        faceProblem?.let { Text(it, color = UberRed, fontWeight = FontWeight.SemiBold) }
                        if (faceData != null) Text(t("Проверка пройдена.", "Текшерүүдөн өттү."), color = inkGreen(), fontWeight = FontWeight.SemiBold)
                    }
                }
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (step > 0) OutlinedButton(onClick = { step-- }, enabled = !checking, modifier = Modifier.height(52.dp)) { Text(t("Назад", "Артка")) }
                    val last = step == steps.lastIndex
                    Button(
                        onClick = {
                            if (!last) step++
                            else {
                                viewModel.submitDriverPhotoCheck(photos.toMap(), faceData, full = steps == com.example.data.firebase.RegPhoto.PHOTO_CHECK)
                                onClose()
                            }
                        },
                        enabled = !state.driverPhotoCheckSending && !checking && if (last) complete else done || optional,
                        colors = ButtonDefaults.buttonColors(containerColor = DriverGreen),
                        modifier = Modifier.weight(1f).height(52.dp).testTag("driver_photo_check_send")
                    ) {
                        Text(
                            if (last) t("Отправить на проверку", "Текшерүүгө жөнөтүү") else if (!done && optional) t("Пропустить", "Өткөрүп жиберүү") else t("Далее", "Кийинки"),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}


/** Level or priority on the profile, in the same green card as the trip tiles under it. */
@Composable
private fun ProfileRankCard(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String, label: String, modifier: Modifier, onClick: () -> Unit) {
    com.example.ui.components.DriverCard(modifier = modifier.clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick), gap = 2.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp))
            Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Trips, cancellations and acceptance (last 100 orders) as three tiles. */
@Composable
private fun DriverQualityCard(state: KgTaxiUiState) {
    val trips = state.driverHistory.count { it.status == com.example.data.firebase.RideStatus.COMPLETED }
    val rate = state.driverCancelRatePercent
    Column(Modifier.fillMaxWidth().testTag("driver_quality_card"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QualityTile(t(tripsWordRu(trips), "сапар"), "$trips", Modifier.weight(1f))
            QualityTile(t("отмен", "жокко чыгаруу"), "$rate%", Modifier.weight(1f), if (rate > 10) com.example.ui.components.driverDanger() else null)
            QualityTile(t("принято", "кабыл алынды"), state.driverAcceptancePercent?.let { "$it%" } ?: "—", Modifier.weight(1f))
        }
        if (rate > 10) Text(
            t("Много отмен. Отменяйте только по серьёзной причине — пассажиры ждут. Держите меньше 10%.", "Жокко чыгаруу көп. Олуттуу себеп болгондо гана жокко чыгарыңыз — жүргүнчүлөр күтүшөт. 10%дан аз кармаңыз."),
            style = MaterialTheme.typography.bodySmall,
            color = com.example.ui.components.driverDanger()
        )
    }
}

@Composable
private fun QualityTile(label: String, value: String, modifier: Modifier, color: Color? = null) {
    // A dark green card like the others on the profile.
    com.example.ui.components.DriverCard(modifier = modifier, gap = 2.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            val shown = if (color != null) com.example.ui.components.driverDanger() else MaterialTheme.colorScheme.onSurface
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = shown)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
