@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.ui.screens

import com.example.i18n.t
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
    EARNINGS("Деньги", "Акча"),
    VEHICLE("Авто", "Унаа"),
    PRO("Профиль", "Профиль");

    val label: String get() = t(ru, kg)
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
    var showIntercityTrips by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (showIntercityTrips) {
        DriverIntercityScreen(state = state, viewModel = viewModel, onDismiss = { showIntercityTrips = false })
    }
    var activeTab by remember { mutableStateOf(DriverCabinTab.LINE) }
    // The phone's Back button returns to the orders map instead of closing the app.
    androidx.activity.compose.BackHandler(enabled = activeTab != DriverCabinTab.LINE) { activeTab = DriverCabinTab.LINE }
    // The name and the profile circle in the header open the driver's own profile.
    androidx.compose.runtime.LaunchedEffect(openProfile) {
        if (openProfile) {
            activeTab = DriverCabinTab.PRO
            onProfileOpened()
        }
    }
    var showAddMaintDialog by remember { mutableStateOf(false) }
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
        Box(modifier = Modifier.weight(1f).fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
            when (activeTab) {
                DriverCabinTab.LINE -> DriverLineMapCockpit(
                    strings = strings,
                    state = state,
                    onToggleOnline = viewModel::toggleDriverOnline,
                    onAcceptOrder = viewModel::acceptDriverOrder,
                    onSkipOrder = viewModel::skipDriverOrder,
                    onAdvanceStage = viewModel::advanceDriverOrderStage,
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
                    onTriggerSos = { viewModel.triggerEmergencySos(fromActiveRide = false) },
                    onToggleTariff = viewModel::toggleDriverTariff,
                    onBookPreorder = viewModel::bookDriverPreorder,
                    onReleasePreorder = viewModel::releaseDriverPreorder,
                    onStartPreorder = viewModel::startDriverPreorder,
                    onToggleAlertDay = viewModel::toggleDriverPreorderAlertDay,
                    onCancelWithReason = viewModel::cancelDriverAcceptedOrderWithReason,
                    onToggleDemand = viewModel::toggleDriverDemandMap,
                    onToggleLastOrder = viewModel::toggleDriverLastOrder,
                    onToggleHomeMode = viewModel::toggleDriverHomeMode,
                    onAnswerRouteChange = viewModel::answerRouteChange,
                    onSetRadius = viewModel::setDriverPickupRadius,
                    onSetVoice = viewModel::setDriverVoice,
                    onSetNightMap = viewModel::setDriverNightMap,
                    onSetHome = viewModel::setDriverHome,
                    onSetMinRating = viewModel::setDriverMinPassengerRating,
                    onSetMinTripKm = viewModel::setDriverMinTripKm,
                    onSetDeaf = viewModel::setDriverDeafMode,
                    onSetTakesDelivery = viewModel::setDriverTakesDelivery,
                    onSetTakesPets = viewModel::setDriverTakesPets,
                    onSetArea = viewModel::setDriverArea,
                    onOpenIntercityTrips = { showIntercityTrips = true },
                    onTakeOrder = viewModel::acceptNextDriverOrder,
                    onQuickMessage = viewModel::sendDriverSideChatMessage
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
                    viewModel = viewModel,
                    onOpenAddMaintenance = { showAddMaintDialog = true }
                )

                DriverCabinTab.PRO -> DriverProStatusTabContent(
                    state = state,
                    viewModel = viewModel,
                    onOpenMeetGreetPlacard = { showMeetGreetPlacard = true },
                    onOpenVehicleTab = { activeTab = DriverCabinTab.VEHICLE },
                    onSignOut = onSignOut
                )
            }
        }

        // Authentic Uber Driver / Yandex Pro 4-Tab Bottom Navigation Bar
        // Stays while waiting on the line; hidden for an offer or a ride so nothing else is on screen.
        if (state.driverAcceptedOrder == null && !offerWaiting) {
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.navigationBarsPadding()
        ) {
            NavigationBarItem(
                selected = activeTab == DriverCabinTab.LINE,
                onClick = { activeTab = DriverCabinTab.LINE },
                icon = { Icon(Icons.Default.Navigation, contentDescription = t("Заказы", "Буйрутмалар")) },
                label = { Text(DriverCabinTab.LINE.label) },
                modifier = Modifier.testTag("driver_tab_line")
            )
            NavigationBarItem(
                selected = activeTab == DriverCabinTab.EARNINGS,
                onClick = { activeTab = DriverCabinTab.EARNINGS },
                icon = { Icon(Icons.Default.Payments, contentDescription = t("Деньги", "Акча")) },
                label = { Text(DriverCabinTab.EARNINGS.label) },
                modifier = Modifier.testTag("driver_tab_earnings")
            )
            NavigationBarItem(
                selected = activeTab == DriverCabinTab.VEHICLE,
                onClick = { activeTab = DriverCabinTab.VEHICLE },
                icon = { Icon(Icons.Default.DirectionsCar, contentDescription = t("Авто", "Унаа")) },
                label = { Text(DriverCabinTab.VEHICLE.label) },
                modifier = Modifier.testTag("driver_tab_vehicle")
            )
            NavigationBarItem(
                selected = activeTab == DriverCabinTab.PRO,
                onClick = { activeTab = DriverCabinTab.PRO },
                icon = { Icon(Icons.Default.Person, contentDescription = t("Профиль", "Профиль")) },
                label = { Text(DriverCabinTab.PRO.label) },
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
                    Text(t("Оценка влияет только на рейтинг пассажира. Ему она не показывается.", "Баа жүргүнчүнүн рейтингине гана таасир этет. Ага көрсөтүлбөйт."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    onClick = { viewModel.submitDriverPassengerRating(passengerStars, reasons.toList(), blockChosen) },
                    modifier = Modifier.fillMaxWidth().testTag("driver_rate_passenger_submit")
                ) {
                    Text(t("Оценить и продолжить работу", "Баалап, иштей берүү"), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        viewModel.submitDriverPassengerRating(passengerStars, reasons.toList(), blockChosen)
                        if (state.driverOnline) viewModel.toggleDriverOnline()
                    },
                    modifier = Modifier.fillMaxWidth().testTag("driver_rate_passenger_and_offline")
                ) {
                    Text(t("Оценить и уйти с линии", "Баалап, линиядан чыгуу"), color = com.example.ui.theme.UberRed)
                }
            }
        )
    }

    if (showAddMaintDialog) {
        var vehicle by remember { mutableStateOf(state.driverCar) }
        var service by remember { mutableStateOf("") }
        var dueKm by remember { mutableStateOf("") }
        var currKm by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddMaintDialog = false },
            title = { Text(t("Новое напоминание ТО", "Жаңы техтейлөө эскертмеси")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = vehicle, onValueChange = { vehicle = it }, label = { Text(t("Автомобиль", "Унаа")) })
                    OutlinedTextField(value = service, onValueChange = { service = it }, label = { Text(t("Что сделать", "Эмне кылуу керек")) }, placeholder = { Text(t("Например: замена масла", "Мисалы: май алмаштыруу")) })
                    OutlinedTextField(value = currKm, onValueChange = { currKm = it.filter(Char::isDigit) }, label = { Text(t("Текущий пробег (км)", "Учурдагы жүрүш (км)")) })
                    OutlinedTextField(value = dueKm, onValueChange = { dueKm = it.filter(Char::isDigit) }, label = { Text(t("Сделать при пробеге (км)", "Кайсы жүрүштө жасоо (км)")) })
                }
            },
            confirmButton = {
                Button(enabled = service.isNotBlank() && dueKm.toIntOrNull() != null && currKm.toIntOrNull() != null, onClick = {
                    viewModel.addMaintenanceLog(
                        vehicle = vehicle,
                        service = service,
                        dueKm = dueKm.toIntOrNull() ?: 0,
                        currentKm = currKm.toIntOrNull() ?: 0,
                        liters = state.fuelConsumptionPer100.toDoubleOrNull() ?: 8.5
                    )
                    showAddMaintDialog = false
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showAddMaintDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showDriverQrDialog && state.driverAcceptedOrder != null) {
        val ord = state.driverAcceptedOrder
        ElqrPaymentDialog(
            title = "Приём оплаты ELQR (Водитель)",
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
            onDismiss = { showDriverPassengerChat = false }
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
            tips = state.driverTips,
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
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
            Column {
                Text(title, style = MaterialTheme.typography.bodySmall, color = onHero.copy(alpha = 0.8f))
                Text("$net ${t("сом", "сом")}", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = onHero)
                Text(
                    buildList {
                        add(t("${trips.size} поездок", "${trips.size} сапар"))
                        if (period == EarningsPeriod.DAY && state.driverShiftHours > 0) add(t("${state.driverShiftHours} ч на линии", "${state.driverShiftHours} с линияда"))
                        if (gross > net) add(t("комиссия ${gross - net} сом", "комиссия ${gross - net} сом"))
                        if (period == EarningsPeriod.MONTH) {
                            val monthRanges = listOf(1..7, 8..14, 15..21, 22..28, 29..31)
                            val perWeek = trips.groupBy { r -> monthRanges.indexOfFirst { java.util.Calendar.getInstance().apply { timeInMillis = r.createdAtMillis }.get(java.util.Calendar.DAY_OF_MONTH) in it } }
                                .mapValues { (_, v) -> v.sumOf { r -> com.example.util.OwnerPayoutGatewayClient.calculateOrderSplit(r.priceSom, state.commissionAt(r.createdAtMillis)).driverNetSom } }
                            perWeek.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.let { (idx, _) -> add(t("лучшая неделя ${idx + 1}-я", "эң жакшы жума ${idx + 1}")) }
                        }
                        if (period == EarningsPeriod.WEEK) {
                            val perDay = trips.groupBy { java.util.Calendar.getInstance().apply { timeInMillis = it.createdAtMillis }.get(java.util.Calendar.DAY_OF_WEEK) }
                                .mapValues { (_, v) -> v.sumOf { r -> com.example.util.OwnerPayoutGatewayClient.calculateOrderSplit(r.priceSom, state.commissionAt(r.createdAtMillis)).driverNetSom } }
                            perDay.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.let { (dow, _) ->
                                val n = listOf("Вс", "Пн", "Вт", "Ср", "Чт", "Пт", "Сб")[dow - 1]
                                add(t("лучший день $n", "эң жакшы күн ${WEEK_DAYS_KG[n] ?: n}"))
                            }
                        }
                    }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = onHero.copy(alpha = 0.85f)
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
            Row(Modifier.fillMaxWidth().height(96.dp).testTag("earnings_chart"), horizontalArrangement = Arrangement.spacedBy(if (buckets.size > 12) 2.dp else 6.dp), verticalAlignment = Alignment.Bottom) {
                buckets.forEachIndexed { i, (_, v) ->
                    val frac = if (maxV > 0) (v.toFloat() / maxV).coerceIn(0.05f, 1f) else 0.05f
                    Box(
                        Modifier.weight(1f).fillMaxHeight(),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(
                            Modifier.fillMaxWidth().fillMaxHeight(frac)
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
            Text(
                selected?.let { buckets[it].let { (l, v) -> (if (period == EarningsPeriod.DATE) "$l:00" else l) + " — $v " + t("сом", "сом") } }
                    ?: if (bestIdx >= 0) t("Лучшее: ", "Эң жакшысы: ") + buckets[bestIdx].first + (if (period == EarningsPeriod.DATE) ":00" else "") + " — ${buckets[bestIdx].second} " + t("сом", "сом")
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
        confirmButton = { TextButton(onClick = onClose) { Text(t("Закрыть", "Жабуу"), color = DriverGreenDark) } },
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
                    line(t("Вам", "Сизге"), "${split.driverNetSom} сом", color = DriverGreenDark, bold = true)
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
                                    color = DriverGreenDark,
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
                (if (dayNet > 0) "+$dayNet сом • " else "") + t("${rides.size} поездок", "${rides.size} сапар"),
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

/** Авто: documents first (what can stop you working), then maintenance, then the fuel calculator folded. */
@Composable
private fun DriverVehicleAndDocsTabContent(
    strings: KgStrings,
    state: KgTaxiUiState,
    viewModel: KgTaxiViewModel,
    onOpenAddMaintenance: () -> Unit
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
            // Green card on top, the same look as on "Деньги" and "Профиль".
            DriverCard(color = DriverGreenDark, gap = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Surface(shape = androidx.compose.foundation.shape.CircleShape, color = Color.White.copy(alpha = 0.18f), modifier = Modifier.size(56.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(state.driverCar.ifBlank { t("Машина", "Унаа") }, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(t("Ваша машина", "Сиздин унааңыз"), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (state.driverPlate.isNotBlank()) Box(Modifier.padding(bottom = 4.dp)) { PlateBadge(state.driverPlate) }
            }
        }
        if (overdue) {
            DriverCard(color = Color(0xFFFCEBEB), modifier = Modifier.testTag("driver_photo_check_card")) {
                Text(t("Фотоконтроль просрочен", "Фотоконтролдун мөөнөтү өттү"), fontWeight = FontWeight.Bold, color = Color(0xFF791F1F))
                Text(t("Пока не пройдёте, выйти на линию нельзя. Это займёт 2 минуты.", "Өтмөйүнчө линияга чыгууга болбойт. 2 мүнөт гана кетет."), style = MaterialTheme.typography.bodySmall, color = Color(0xFF791F1F))
                Button(
                    onClick = { photoCheckOpen = true },
                    colors = ButtonDefaults.buttonColors(containerColor = UberRed),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("driver_photo_check_open")
                ) { Text(t("Пройти фотоконтроль", "Фотоконтролдон өтүү"), fontWeight = FontWeight.Bold) }
            }
        }
        DriverDocsCard(state = state, viewModel = viewModel, onOpenPhotoCheck = { photoCheckOpen = true })

        // Maintenance reminders
        DriverCard(
            title = strings.maintenance,
            action = {
                TextButton(onClick = onOpenAddMaintenance, modifier = Modifier.testTag("add_maintenance_button")) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = com.example.ui.components.driverAccent(), modifier = Modifier.size(18.dp))
                    Text(t("ТО", "ТТ"), color = com.example.ui.components.driverAccent())
                }
            }
        ) {
            if (state.maintenanceLogs.isEmpty()) {
                Text(t("Добавьте замену масла, колодок и другое — напомним по пробегу.", "Май, колодка алмаштырууну кошуңуз — жүрүш боюнча эскертебиз."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            state.maintenanceLogs.forEachIndexed { i, item ->
                if (i > 0) HorizontalDivider()
                val leftKm = item.dueMileageKm - item.currentMileageKm
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(item.serviceTitle, style = MaterialTheme.typography.bodyMedium)
                        Text(item.vehicleName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    when {
                        item.completed -> DriverBadge(t("сделано", "аткарылды"), BadgeKind.OK)
                        leftKm <= 0 -> DriverBadge(t("пора", "убагы келди"), BadgeKind.BAD)
                        leftKm <= 1500 -> DriverBadge(t("через $leftKm км", "$leftKm кмден кийин"), BadgeKind.WARN)
                        else -> DriverBadge(t("через $leftKm км", "$leftKm кмден кийин"), BadgeKind.NONE)
                    }
                    Checkbox(checked = item.completed, onCheckedChange = { viewModel.toggleMaintenanceComplete(item) })
                }
            }
        }

        DriverFuelCalculatorCard(strings = strings, state = state, viewModel = viewModel)
    }
    if (photoCheckOpen) DriverPhotoCheckDialog(state = state, viewModel = viewModel, onClose = { photoCheckOpen = false })
    }
}

/** White number plate with a black border, like the real one. */
@Composable
private fun PlateBadge(plate: String) {
    Surface(shape = RoundedCornerShape(6.dp), color = Color.White, border = androidx.compose.foundation.BorderStroke(1.5.dp, Color.Black)) {
        Text(plate, fontWeight = FontWeight.Bold, color = Color.Black, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

private fun docBadge(until: Long?): Pair<String, BadgeKind> {
    if (until == null) return t("указать", "көрсөтүү") to BadgeKind.NONE
    val days = Math.floorDiv(until - System.currentTimeMillis(), 24 * 3600_000L).toInt()
    val date = java.text.SimpleDateFormat("dd.MM.yyyy", Locale.US).format(java.util.Date(until))
    return when {
        days < 0 -> t("истёк $date", "$date бүттү") to BadgeKind.BAD
        days <= com.example.util.DocExpiry.WARN_DAYS -> t("ещё $days дн.", "$days күн калды") to BadgeKind.WARN
        else -> t("до $date", "$date чейин") to BadgeKind.OK
    }
}

/** ОСАГО, техосмотр and photo check in one list with coloured status pills. Tap a row to change it. */
@Composable
private fun DriverDocsCard(state: KgTaxiUiState, viewModel: KgTaxiViewModel, onOpenPhotoCheck: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    fun pick(kind: String, current: Long?) {
        val cal = java.util.Calendar.getInstance().apply { if (current != null) timeInMillis = current }
        android.app.DatePickerDialog(
            context,
            { _, y, m, d -> viewModel.setDriverDocDate(kind, java.util.Calendar.getInstance().apply { set(y, m, d, 23, 59, 0) }.timeInMillis) },
            cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH)
        ).show()
    }
    LaunchedEffect(Unit) { viewModel.loadDriverDocPhotos() }
    DriverCard(
        title = t("Документы", "Документтер"),
        subtitle = t("Напомним за ${com.example.util.DocExpiry.WARN_DAYS} дней до окончания", "Бүтөрүнө ${com.example.util.DocExpiry.WARN_DAYS} күн калганда эскертебиз")
    ,
        gap = 0.dp
    ) {
        val (osagoText, osagoKind) = docBadge(state.osagoUntilMillis)
        DriverMenuRow(
            Icons.Default.Shield, t("ОСАГО", "ОСАГО"),
            trailing = { DriverBadge(osagoText, osagoKind) },
            modifier = Modifier.testTag("doc_date_osago"),
            onClick = { pick("osago", state.osagoUntilMillis) }
        )
        HorizontalDivider()
        val (inspText, inspKind) = docBadge(state.inspectionUntilMillis)
        DriverMenuRow(
            Icons.Default.FactCheck, t("Техосмотр", "Техкароо"),
            trailing = { DriverBadge(inspText, inspKind) },
            modifier = Modifier.testTag("doc_date_inspection"),
            onClick = { pick("inspection", state.inspectionUntilMillis) }
        )
        val reg = state.registration
        if (reg?.type == "driver") {
            HorizontalDivider()
            val at = reg.photoCheckAt
            val next = at?.plus(com.example.ui.PHOTO_CHECK_DAYS * 24 * 3600_000L)
            val (photoText, photoKind) = when {
                viewModel.photoCheckOverdue() -> t("просрочен", "мөөнөтү өттү") to BadgeKind.BAD
                next == null -> t("раз в 30 дней", "30 күндө бир") to BadgeKind.NONE
                else -> {
                    val days = Math.floorDiv(next - System.currentTimeMillis(), 24 * 3600_000L).toInt()
                    t("ещё $days дн.", "$days күн калды") to (if (days <= 5) BadgeKind.WARN else BadgeKind.OK)
                }
            }
            DriverMenuRow(
                Icons.Default.PhotoCamera, t("Фотоконтроль", "Фотоконтроль"),
                note = t("Машина, салон и ваше лицо", "Унаа, салон жана жүзүңүз"),
                trailing = { DriverBadge(photoText, photoKind) },
                onClick = onOpenPhotoCheck
            )
        }
        listOf(
            com.example.data.firebase.RegPhoto.TECH_PASSPORT to t("Техпаспорт авто", "Унаанын техпаспорту"),
            com.example.data.firebase.RegPhoto.INSURANCE to t("Полис ОСАГО (фото)", "ОСАГО полиси (сүрөт)"),
            com.example.data.firebase.RegPhoto.TAXI_LICENSE to t("Лицензия такси (если есть)", "Такси лицензиясы (бар болсо)")
        ).forEach { (kind, title) ->
            HorizontalDivider()
            DriverDocPhotoRow(kind, title, state, viewModel)
        }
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

/** One document: the driver takes a photo with the camera; the taxi park checks it. */
@Composable
private fun DriverDocPhotoRow(kind: com.example.data.firebase.RegPhoto, title: String, state: KgTaxiUiState, viewModel: KgTaxiViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var pending by remember { mutableStateOf<android.net.Uri?>(null) }
    val camera = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.TakePicture()) { ok ->
        val u = pending
        if (ok && u != null) viewModel.uploadDriverDocPhoto(kind, u)
    }
    val sent = kind.id in state.driverDocPhotos
    val busy = state.driverDocSending == kind.id
    DriverMenuRow(
        Icons.Default.Description, title,
        note = if (sent) t("Отправлено. Нажмите, чтобы переснять", "Жөнөтүлдү. Кайра тартуу үчүн басыңыз") else t("Нажмите, чтобы снять камерой", "Камера менен тартуу үчүн басыңыз"),
        trailing = { DriverBadge(if (busy) t("отправка…", "жөнөтүлүүдө…") else if (sent) t("добавлен", "кошулду") else t("добавить", "кошуу"), if (sent) BadgeKind.OK else BadgeKind.WARN) },
        modifier = Modifier.testTag("doc_photo_${kind.id}"),
        onClick = {
            val dir = java.io.File(context.cacheDir, "reg_photos").apply { mkdirs() }
            val file = java.io.File(dir, "${kind.id}_${System.currentTimeMillis()}.jpg")
            val u = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pending = u
            runCatching { camera.launch(u) }
        }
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
                    Text("$netShiftProfit сом", fontWeight = FontWeight.Bold, color = com.example.ui.components.driverAccent())
                    if (netPerHour > 0) Text(t("~$netPerHour сом/час", "~$netPerHour сом/саат"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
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
    val ctx = androidx.compose.ui.platform.LocalContext.current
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
                    Surface(shape = androidx.compose.foundation.shape.CircleShape, color = Color.White.copy(alpha = 0.18f), modifier = Modifier.size(52.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                state.profile.displayName.trim().take(1).uppercase().ifBlank { "K" },
                                fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White
                            )
                        }
                    }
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
                    Surface(shape = RoundedCornerShape(50), color = Color.White) {
                        Text(
                            state.driverRatingAvg?.let { "★ " + String.format(Locale.US, "%.2f", it) } ?: t("★ новый", "★ жаңы"),
                            fontWeight = FontWeight.Bold,
                            color = DriverGreenDark,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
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
            }
        }

        DriverQualityCard(state = state)

        LaunchedEffect(Unit) { viewModel.loadDriverDocPhotos() }
        DriverCard(
            title = t("Мои документы", "Менин документтерим"),
            subtitle = t("Таксопарк проверит их", "Таксопарк текшерет"),
            gap = 0.dp
        ) {
            listOf(
                com.example.data.firebase.RegPhoto.PASSPORT to t("Паспорт (ID-карта), лицо", "Паспорт (ID-карта), алдыңкы"),
                com.example.data.firebase.RegPhoto.PASSPORT_BACK to t("Паспорт (ID-карта), оборот", "Паспорт (ID-карта), арткы"),
                com.example.data.firebase.RegPhoto.LICENSE to t("Права (ВУ), лицо", "Күбөлүк, алдыңкы"),
                com.example.data.firebase.RegPhoto.LICENSE_BACK to t("Права (ВУ), оборот", "Күбөлүк, арткы"),
                com.example.data.firebase.RegPhoto.NO_CRIMINAL to t("Справка о несудимости", "Соттолбогондугу тууралуу справка")
            ).forEachIndexed { i, (kind, title) ->
                if (i > 0) HorizontalDivider()
                DriverDocPhotoRow(kind, title, state, viewModel)
            }
        }

        DriverCard(gap = 0.dp) {
            DriverMenuRow(Icons.Default.Tune, t("Настройки заказов", "Буйрутма жөндөөлөрү"),
                modifier = Modifier.testTag("profile_open_settings"), onClick = { settingsOpen = true })
            HorizontalDivider()
            DriverMenuRow(Icons.Default.Description, t("Документы и авто", "Документтер жана унаа"),
                onClick = onOpenVehicleTab)
            HorizontalDivider()
            DriverMenuRow(Icons.Default.FlightLand, t("Табличка в аэропорту", "Аэропорттогу тактайча"),
                modifier = Modifier.testTag("driver_open_vip_placard_button"), onClick = onOpenMeetGreetPlacard)
            HorizontalDivider()
            DriverMenuRow(Icons.Default.PersonAdd, t("Пригласить водителя", "Айдоочуну чакыруу"), onClick = {
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_TEXT, t("Работай водителем в KG Taxi: регистрация прямо в приложении, тариф подбирается сам. Скачать: https://mramantur-site.vercel.app/", "KG Taxi айдоочусу бол: каттоо тиркемеде, тариф өзү тандалат. Жүктөө: https://mramantur-site.vercel.app/"))
                }
                ctx.startActivity(android.content.Intent.createChooser(send, t("Пригласить водителя", "Айдоочуну чакыруу")))
            })
            HorizontalDivider()
            DriverMenuRow(Icons.Default.HelpOutline, t("Помощь и поддержка", "Жардам жана колдоо"),
                modifier = Modifier.testTag("profile_open_help"), onClick = { helpOpen = true })
            HorizontalDivider()
            // Language, sound and theme moved here from the top bar.
            DriverMenuRow(Icons.Default.Translate, t("Язык, звук, тема", "Тил, үн, тема"),
                modifier = Modifier.testTag("profile_app_settings"), onClick = { appOpen = true })
        }

        com.example.ui.components.PhoneCheckCard()

        if (state.isSignedIn) DriverAccountExit(state, viewModel, onSignOut)
    }

    if (appOpen) {
        AlertDialog(
            onDismissRequest = { appOpen = false },
            confirmButton = { TextButton(onClick = { appOpen = false }) { Text(t("Готово", "Даяр"), color = DriverGreenDark) } },
            title = { Text(t("Язык, звук, тема", "Тил, үн, тема")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DriverCaption(t("Язык", "Тил"))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DriverChoiceChip("Русский", state.language == com.example.i18n.AppLanguage.RU,
                            onClick = { viewModel.setLanguage(com.example.i18n.AppLanguage.RU) })
                        DriverChoiceChip("Кыргызча", state.language == com.example.i18n.AppLanguage.KG,
                            onClick = { viewModel.setLanguage(com.example.i18n.AppLanguage.KG) })
                    }
                    DriverCaption(t("Тема", "Тема"))
                    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val mode = state.themeMode
                        DriverChoiceChip(t("Светлая", "Жарык"), mode == com.example.data.model.AppThemeMode.LIGHT,
                            onClick = { viewModel.setThemeMode(com.example.data.model.AppThemeMode.LIGHT) })
                        DriverChoiceChip(t("Тёмная", "Караңгы"), mode == com.example.data.model.AppThemeMode.DARK,
                            onClick = { viewModel.setThemeMode(com.example.data.model.AppThemeMode.DARK) })
                        DriverChoiceChip(t("Как в телефоне", "Телефондогудай"), mode == com.example.data.model.AppThemeMode.SYSTEM,
                            onClick = { viewModel.setThemeMode(com.example.data.model.AppThemeMode.SYSTEM) })
                    }
                    HorizontalDivider()
                    DriverMenuRow(
                        if (state.soundEnabled) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                        t("Звук уведомлений", "Билдирүү үнү"),
                        trailing = { Switch(checked = state.soundEnabled, onCheckedChange = { viewModel.toggleSound() }) },
                        onClick = { viewModel.toggleSound() }
                    )
                }
            }
        )
    }
    if (settingsOpen) {
        com.example.ui.components.DriverLineSettingsSheet(
            state = state,
            onToggleTariff = viewModel::toggleDriverTariff,
            onSelectCity = viewModel::selectCity,
            onSetRadius = viewModel::setDriverPickupRadius,
            onSetVoice = viewModel::setDriverVoice,
            onSetNightMap = viewModel::setDriverNightMap,
            onSetHome = viewModel::setDriverHome,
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
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { helpOpen = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
    Surface(shape = RoundedCornerShape(18.dp), color = Color(0xFFFFF8E1), modifier = Modifier.fillMaxWidth().testTag("driver_goal_card")) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = Color(0xFFF9A825))
                Spacer(Modifier.width(8.dp))
                Text(t("Цель дня: $goal поездок → +$bonus сом", "Күндүк максат: $goal сапар → +$bonus сом"), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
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
                "${kotlin.math.abs(debt)} сом",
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t("Лицевой счёт", "Жеке эсеп"), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (account > 0 && avgCommission > 0) Text(
                t("по вашим поездкам хватит на ~${account / avgCommission}", "сапарлар боюнча ~${account / avgCommission} жетет"),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    "$account сом",
                    fontSize = 28.sp, fontWeight = FontWeight.Bold,
                    color = if (account <= 0) com.example.ui.components.driverDanger() else com.example.ui.components.driverAccent()
                )
                val prepaidMode = state.appConfig.prepaid
                Text(
                    when {
                        prepaidMode && account <= 0 -> t("Заказы не приходят. Пополните, чтобы нажать GO", "Буйрутма келбейт. GO басуу үчүн толуктаңыз")
                        !prepaidMode && account < 0 -> t("Долг сервису ${-account} сом. Пополните счёт", "Кызматка ${-account} сом карыз. Эсепти толуктаңыз")
                        else -> t("Заказы идут", "Буйрутмалар келүүдө")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (account <= 0 && (prepaidMode || account < 0)) com.example.ui.components.driverDanger() else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            run {
                val link = state.qrTopupLink
                Box(
                    Modifier.size(104.dp).clip(RoundedCornerShape(10.dp)).background(Color.White)
                        .clickable(enabled = link != null) { runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(link))) } }
                        .testTag("account_qr_box"),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        state.qrTopupBusy -> CircularProgressIndicator(modifier = Modifier.size(28.dp), color = Color(0xFF2E9E8F))
                        link != null -> androidx.compose.foundation.Image(remember(link) { topupQrBitmap(link) }, contentDescription = "QR", modifier = Modifier.fillMaxSize().padding(4.dp))
                        else -> Text(if (state.qrTopupOn) t("Выберите сумму — тут появится QR", "Сумманы тандаңыз — QR ушул жерде") else t("QR появится после подключения оплаты", "QR төлөм кошулгандан кийин чыгат"), color = Color(0xFF444444), fontSize = 11.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(6.dp))
                    }
                }
            }
        }
        val number = state.driverAccountNo
        if (number.isEmpty()) {
            // The number is fetched once at start; if the phone was offline then, ask again whenever the card is on screen.
            LaunchedEffect(Unit) { onLoadAccountNo() }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t("Номер счёта", "Эсеп номери"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(t("Загружается…", "Жүктөлүүдө…"), fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = onLoadAccountNo, modifier = Modifier.testTag("reload_account_number")) { Text(t("Обновить", "Жаңыртуу"), color = com.example.ui.components.driverAccent()) }
            }
        }
        if (number.isNotEmpty()) {
            val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
            var copied by remember { mutableStateOf(false) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t("Номер счёта", "Эсеп номери"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(number.chunked(3).joinToString(" "), fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, modifier = Modifier.testTag("driver_account_number"))
                }
                TextButton(onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(number)); copied = true }, modifier = Modifier.testTag("copy_account_number")) {
                    Text(if (copied) t("Скопировано", "Көчүрүлдү") else t("Скопировать", "Көчүрүү"), color = com.example.ui.components.driverAccent())
                }
            }
            if (!state.qrTopupOn) Text(
                t("Пишите этот номер в комментарии к переводу.", "Которууда комментарийге ушул номерди жазыңыз."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        run {
            LinearProgressIndicator(
                progress = { (account.coerceAtLeast(0).coerceAtMost(1000) / 1000f).coerceAtLeast(0.03f) },
                color = if (account <= 0) com.example.ui.components.driverDanger() else com.example.ui.components.driverAccent(),
                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f),
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).testTag("driver_account_bar")
            )
        }
        if (state.appConfig.prepaid) Text(
            if (account <= 0) t("Заказы не приходят. Пополните счёт и нажмите GO.", "Буйрутмалар келбейт. Эсепти толуктап, GO басыңыз.")
            else t("После каждой поездки комиссия списывается со счёта.", "Ар бир сапардан кийин комиссия эсептен алынат."),
            style = MaterialTheme.typography.bodySmall,
            color = if (account <= 0) com.example.ui.components.driverDanger() else MaterialTheme.colorScheme.onSurfaceVariant
        )
        run {
            var picked by remember { mutableIntStateOf(0) }
            var own by remember { mutableStateOf(false) }
            // Until the bank QR is switched on, the buttons tell the driver how to pay by the account number.
            val request: (Int) -> Unit = { sum ->
                if (state.qrTopupOn) onTopupQr(sum)
                else android.widget.Toast.makeText(context, t("Пополнение по QR пока не подключено. Переведите на номер, указанный выше, и напишите номер счёта ${state.driverAccountNo} в комментарии.", "QR менен толуктоо азырынча кошула элек. Жогорудагы номерге которуп, комментарийге эсеп номерин жазыңыз."), android.widget.Toast.LENGTH_LONG).show()
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(200, 500, 1000).forEach { sum ->
                    DriverChoiceChip("$sum", picked == sum, { picked = sum; request(sum) }, modifier = Modifier.testTag("topup_qr_$sum"), enabled = !state.qrTopupBusy)
                }
                DriverChoiceChip(t("Своя", "Башка"), picked == -1, { own = true }, modifier = Modifier.testTag("topup_qr_own"), enabled = !state.qrTopupBusy)
            }
            if (own) {
                var text by remember { mutableStateOf("") }
                AlertDialog(
                    onDismissRequest = { own = false },
                    title = { Text(t("Сумма пополнения", "Толуктоо суммасы")) },
                    text = {
                        OutlinedTextField(
                            value = text, onValueChange = { text = it.filter { c -> c.isDigit() }.take(5) },
                            label = { Text(t("Сом, от 50 до 50000", "Сом, 50дөн 50000ге чейин")) }, singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                            modifier = Modifier.testTag("topup_own_sum")
                        )
                    },
                    confirmButton = {
                        TextButton(enabled = (text.toIntOrNull() ?: 0) in 50..50000, onClick = { own = false; picked = -1; request(text.toInt()) }) { Text(t("Показать QR", "QR көрсөтүү")) }
                    },
                    dismissButton = { TextButton(onClick = { own = false }) { Text(t("Отмена", "Жокко чыгаруу")) } }
                )
            }
            Button(
                onClick = {
                    val link = state.qrTopupLink
                    if (link != null) runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(link))) }
                    else { picked = 500; request(500) }
                },
                enabled = !state.qrTopupBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("topup_open_bank")
            ) { Text(if (state.qrTopupLink != null) t("Открыть в банке", "Банкта ачуу") else t("Пополнить по QR", "QR менен толуктоо")) }
            if (state.qrTopupLink != null) TextButton(onClick = onCloseQr, modifier = Modifier.fillMaxWidth()) { Text(t("Скрыть QR", "QR жашыруу")) }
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
        OutlinedButton(
            onClick = { details = !details },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("driver_balance_details")
        ) { Text(if (details) t("Скрыть", "Жашыруу") else t("История пополнений", "Толуктоолор тарыхы")) }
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
                Icon(Icons.Default.HelpOutline, contentDescription = null, tint = DriverGreenDark)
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
private fun DriverPhotoCheckDialog(state: KgTaxiUiState, viewModel: KgTaxiViewModel, onClose: () -> Unit) {
    val photos = remember { mutableStateMapOf<com.example.data.firebase.RegPhoto, android.net.Uri>() }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = { if (!state.driverPhotoCheckSending) onClose() },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose, enabled = !state.driverPhotoCheckSending) { Icon(Icons.Default.Close, contentDescription = t("Закрыть", "Жабуу")) }
                    Text(t("Фотоконтроль", "Фотоконтроль"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(t("Снимите камерой прямо сейчас: номер должен быть виден спереди и сзади.", "Азыр камера менен тартыңыз: номер алдынан жана артынан көрүнүшү керек."), style = MaterialTheme.typography.bodySmall)
                    com.example.data.firebase.RegPhoto.PHOTO_CHECK.forEach { k ->
                        PhotoSlot(k, photos[k]) { photos[k] = it }
                    }
                }
                Button(
                    onClick = {
                        viewModel.submitDriverPhotoCheck(photos.toMap())
                        onClose()
                    },
                    enabled = !state.driverPhotoCheckSending && com.example.data.firebase.RegPhoto.PHOTO_CHECK.all { photos[it] != null },
                    colors = ButtonDefaults.buttonColors(containerColor = DriverGreen),
                    modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp).testTag("driver_photo_check_send")
                ) { Text(t("Отправить на проверку", "Текшерүүгө жөнөтүү"), fontWeight = FontWeight.Bold) }
            }
        }
    }
}


/** Trips, cancellations and acceptance (last 100 orders) as three tiles, plus compliments. */
@Composable
private fun DriverQualityCard(state: KgTaxiUiState) {
    val trips = state.driverHistory.count { it.status == com.example.data.firebase.RideStatus.COMPLETED }
    val rate = state.driverCancelRatePercent
    Column(Modifier.fillMaxWidth().testTag("driver_quality_card"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QualityTile(t("поездок", "сапар"), "$trips", Modifier.weight(1f))
            QualityTile(t("отмен", "жокко чыгаруу"), "$rate%", Modifier.weight(1f), if (rate > 10) UberRed else null)
            QualityTile(t("принято", "кабыл алынды"), state.driverAcceptancePercent?.let { "$it%" } ?: "—", Modifier.weight(1f))
        }
        val tags = state.driverHistory.flatMap { it.driverTags }.filter { it in com.example.ui.components.DRIVER_COMPLIMENTS }
            .groupingBy { it }.eachCount().toList().sortedByDescending { it.second }
        if (tags.isNotEmpty()) {
            DriverCard(title = t("Пассажиры хвалят", "Жүргүнчүлөр мактайт")) {
                Text(tags.take(5).joinToString("  ·  ") { "${com.example.ui.components.rateTagLabel(it.first)} ×${it.second}" }, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (rate > 10) Text(
            t("Много отмен. Отменяйте только по серьёзной причине — пассажиры ждут. Держите меньше 10%.", "Жокко чыгаруу көп. Олуттуу себеп болгондо гана жокко чыгарыңыз — жүргүнчүлөр күтүшөт. 10%дан аз кармаңыз."),
            style = MaterialTheme.typography.bodySmall,
            color = UberRed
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
