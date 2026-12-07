package com.example.ui.screens

import com.example.i18n.t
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
import com.example.ui.theme.*
import androidx.compose.ui.text.style.TextOverflow
import java.util.Locale

private enum class DriverCabinTab(private val ru: String, private val kg: String) {
    LINE(t("Заказы", "Буйрутма"), "Буйрутма"),
    EARNINGS(t("Деньги", "Акча"), "Акча"),
    VEHICLE(t("Авто", "Унаа"), "Унаа"),
    PRO(t("Профиль", "Профиль"), t("Профиль", "Профиль"));

    val label: String get() = t(ru, kg)
}

@Composable
fun DriverCabinScreen(
    strings: KgStrings,
    state: KgTaxiUiState,
    viewModel: KgTaxiViewModel,
    onRequestVoiceCommand: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showIntercityTrips by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (showIntercityTrips) {
        DriverIntercityScreen(state = state, viewModel = viewModel, onDismiss = { showIntercityTrips = false })
    }
    var activeTab by remember { mutableStateOf(DriverCabinTab.LINE) }
    var showAddMaintDialog by remember { mutableStateOf(false) }
    var showDriverQrDialog by remember { mutableStateOf(false) }
    var showMeetGreetPlacard by remember { mutableStateOf(false) }
    var showDriverPassengerChat by remember { mutableStateOf(false) }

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
                    onOpenIntercityTrips = { showIntercityTrips = true },
                    onTakeOrder = viewModel::acceptNextDriverOrder
                )

                DriverCabinTab.EARNINGS -> DriverEarningsTabContent(
                    strings = strings,
                    state = state,
                    onSelectShiftPass = viewModel::purchaseDriverShiftPass,
                    onWithdrawEarnings = viewModel::withdrawDriverEarnings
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
                    onOpenMeetGreetPlacard = { showMeetGreetPlacard = true }
                )
            }
        }

        // Authentic Uber Driver / Yandex Pro 4-Tab Bottom Navigation Bar
        // Hidden while on the line so the driver sees only the map and the order.
        if (!state.driverOnline && state.driverAcceptedOrder == null) {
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
                    Row(horizontalArrangement = Arrangement.Center) {
                        (1..5).forEach { s ->
                            IconButton(onClick = { passengerStars = s }) {
                                Icon(
                                    Icons.Default.Star,
                                    contentDescription = "$s stars",
                                    tint = if (s <= passengerStars) UberAmber else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.submitDriverPassengerRating(passengerStars) },
                    modifier = Modifier.fillMaxWidth().testTag("driver_rate_passenger_submit")
                ) {
                    Text(t("Отправить оценку и на линию", "Баа жөнөтүп, линияга кайтуу"), fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showAddMaintDialog) {
        var vehicle by remember { mutableStateOf("Toyota Camry 70") }
        var service by remember { mutableStateOf("Замена тормозных колодок") }
        var dueKm by remember { mutableStateOf("98000") }
        var currKm by remember { mutableStateOf("97100") }
        AlertDialog(
            onDismissRequest = { showAddMaintDialog = false },
            title = { Text(t("Новое напоминание ТО", "Жаңы техтейлөө эскертмеси")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = vehicle, onValueChange = { vehicle = it }, label = { Text(t("Автомобиль", "Унаа")) })
                    OutlinedTextField(value = service, onValueChange = { service = it }, label = { Text(t("Работы / ТО", "Иштер / техтейлөө")) })
                    OutlinedTextField(value = currKm, onValueChange = { currKm = it.filter(Char::isDigit) }, label = { Text(t("Текущий пробег (км)", "Учурдагы жүрүш (км)")) })
                    OutlinedTextField(value = dueKm, onValueChange = { dueKm = it.filter(Char::isDigit) }, label = { Text(t("Плановый пробег (км)", "Пландалган жүрүш (км)")) })
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.addMaintenanceLog(
                        vehicle = vehicle,
                        service = service,
                        dueKm = dueKm.toIntOrNull() ?: 100000,
                        currentKm = currKm.toIntOrNull() ?: 95000,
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
        val guestSign = state.driverAcceptedOrder?.meetAndGreetSign
            ?: state.meetAndGreetSignText.ifBlank { "DR. MICHAEL WEBER" }
        val flightStr = state.selectedFlight?.let { "${it.code} • ${it.origin}" } ?: "TK 344 • Стамбул → Манас FRU"
        MeetAndGreetPlacardDialog(
            guestName = guestSign,
            flightLabel = flightStr,
            onDismiss = { showMeetGreetPlacard = false }
        )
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

@Composable
private fun DriverEarningsTabContent(
    strings: KgStrings,
    state: KgTaxiUiState,
    onSelectShiftPass: (DriverShiftPass) -> Unit,
    onWithdrawEarnings: (bankName: String, targetAccount: String, amountSom: Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Earnings Summary Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = t("Доход сегодня (${state.selectedCity.name})", "Бүгүнкү киреше (${state.selectedCity.name})"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.72f)
                )
                Text(
                    text = "${state.driverTodayEarningsSom} ${strings.currencySom}",
                    fontFamily = JetBrainsMono,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(t("Поездок: ${state.driverQuestTripsDone}", "Сапарлар: ${state.driverQuestTripsDone}"), style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.Bold)
                    Text(t("На линии: ${state.driverShiftHours} ч", "Линияда: ${state.driverShiftHours} с"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f))
                    Text(
                        text = if (state.driverShiftPass != DriverShiftPass.NONE) "Комиссия: 0% (Смена)" else "Комиссия: ${state.ownerBankConfig.commissionPercent}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (state.driverShiftPass != DriverShiftPass.NONE) UberGreen else MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                    )
                }
            }
        }

        // Quests & Bonuses Progress Card (made-up bonus; hidden until real quests exist)
        if (com.example.FeatureFlags.DEMO_EXTRAS) Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(strings.questsBonuses, fontWeight = FontWeight.Bold)
                    Text("+800 ${strings.currencySom}", color = UberGreen, fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold)
                }
                Text(t("Выполнено ${state.driverQuestTripsDone} из ${state.driverQuestTarget} поездок на этой неделе", "Бул аптада ${state.driverQuestTarget} сапардан ${state.driverQuestTripsDone} аткарылды"), style = MaterialTheme.typography.bodySmall)
                LinearProgressIndicator(
                    progress = { (state.driverQuestTripsDone.toFloat() / state.driverQuestTarget.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    color = UberBlue
                )
            }
        }

        // 7-Day Weekly Bar Chart
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            val maxWeek = (state.driverWeeklyEarnings.maxOfOrNull { it.second } ?: 5000).coerceAtLeast(1)
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(t("Доход за 7 дней", "7 күндүк киреше"), fontWeight = FontWeight.Bold)
                    Text("${state.driverWeeklyEarnings.sumOf { it.second }} ${strings.currencySom}", fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, color = UberGreen)
                }
                Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
                    val slotW = size.width / state.driverWeeklyEarnings.size
                    val barW = slotW * 0.54f
                    state.driverWeeklyEarnings.forEachIndexed { idx, (_, amount) ->
                        val frac = amount.toFloat() / maxWeek.toFloat()
                        val h = size.height * frac.coerceIn(0.12f, 1f)
                        val left = idx * slotW + (slotW - barW) / 2f
                        drawRoundRect(
                            color = if (idx == state.driverWeeklyEarnings.lastIndex) UberGreen else UberBlue,
                            topLeft = Offset(left, size.height - h),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(8f, 8f)
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    state.driverWeeklyEarnings.forEach { (day, _) ->
                        Text(t(day, WEEK_DAYS_KG[day] ?: day), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        DriverGoalCard(state = state)
        DriverBalanceCard(state = state)
        DriverEarningsByPeriodCard(state = state)

        // Order history (from the database)
        Text(t("История заказов", "Буйрутмалар тарыхы"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (state.driverHistory.isEmpty()) {
            Text(
                t("Здесь появятся ваши поездки после первого заказа.", "Биринчи буйрутмадан кийин сапарларыңыз ушул жерде көрүнөт."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        val timeFmt = remember { java.text.SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()) }
        state.driverHistory.take(30).forEach { ride ->
            val (statusText, statusColor) = when (ride.status) {
                com.example.data.firebase.RideStatus.COMPLETED -> t("Выполнен", "Аткарылды") to UberGreen
                com.example.data.firebase.RideStatus.CANCELLED -> t("Отменён", "Жокко чыгарылды") to UberRed
                else -> t("В работе", "Аткарылууда") to UberBlue
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth().testTag("driver_history_${ride.id}")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            if (ride.createdAtMillis > 0) timeFmt.format(java.util.Date(ride.createdAtMillis)) else "—",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(ride.pickupAddress, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("→ ${ride.dropoffAddress}", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${ride.priceSom} ${strings.currencySom}", fontWeight = FontWeight.Bold)
                        if (ride.status == com.example.data.firebase.RideStatus.COMPLETED) {
                            val split = com.example.util.OwnerPayoutGatewayClient.calculateOrderSplit(ride.priceSom, state.ownerBankConfig.commissionPercent)
                            Text(t("вам ${split.driverNetSom} • комиссия ${ride.priceSom - split.driverNetSom}", "сизге ${split.driverNetSom} • комиссия ${ride.priceSom - split.driverNetSom}"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(statusText, style = MaterialTheme.typography.labelSmall, color = statusColor, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Commission-free shift purchase (needs real payments)
        if (com.example.FeatureFlags.DRIVER_SHIFT_PASSES) DriverShiftPassCard(
            activePass = state.driverShiftPass,
            onSelectPass = onSelectShiftPass
        )

        // Hourly Demand Forecast Chart + Navigate to Peak Zone
        val hourlyForecast = remember(state.selectedCity.name) {
            KgGeoCatalog.hourlyDemandForecast(state.selectedCity)
        }
        // Demand forecast is invented data until there is real order history.
        if (com.example.FeatureFlags.SURGE_PRICING) DriverHourlyDemandChartCard(
            city = state.selectedCity,
            forecast = hourlyForecast
        )

        // Instant Payouts (MBank / Элкарт / O!Деньги) + Ratings & Tips
        // Passengers pay the driver directly (cash / transfer), so there is nothing to withdraw yet.
        if (com.example.FeatureFlags.ONLINE_PAYMENTS) DriverRatingsTipsAndPayoutSection(
            availableBalanceSom = state.driverTodayEarningsSom,
            tips = state.driverTips,
            payouts = state.driverPayouts,
            onWithdrawEarnings = onWithdrawEarnings
        )
    }
}

@Composable
private fun DriverVehicleAndDocsTabContent(
    strings: KgStrings,
    state: KgTaxiUiState,
    viewModel: KgTaxiViewModel,
    onOpenAddMaintenance: () -> Unit
) {
    val distVal = state.fuelDistanceKm.toDoubleOrNull() ?: 0.0
    val consVal = state.fuelConsumptionPer100.toDoubleOrNull() ?: 0.0
    val priceVal = state.fuelPriceSom.toDoubleOrNull() ?: 0.0
    val litersNeeded = (distVal / 100.0) * consVal
    val totalFuelSom = (litersNeeded * priceVal).toInt()
    val perKmSom = if (distVal > 0) totalFuelSom / distVal else 0.0
    val grossShift = state.driverTodayEarningsSom
    val commissionRate = state.ownerBankConfig.commissionPercent / 100.0
    val commissionSom = if (state.driverShiftPass != DriverShiftPass.NONE) state.driverShiftPass.costSom else (grossShift * commissionRate).toInt()
    val netShiftProfit = (grossShift - commissionSom - totalFuelSom).coerceAtLeast(0)
    val netPerHour = if (state.driverShiftHours > 0) (netShiftProfit / state.driverShiftHours).toInt() else 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Fuel & Net Shift Profit Calculator
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.LocalGasStation, contentDescription = null, tint = UberBlue)
                    Text(t("${strings.fuelCalculator} и чистая прибыль", "${strings.fuelCalculator} жана таза пайда"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = state.fuelDistanceKm,
                        onValueChange = { viewModel.updateFuelInputs(it, state.fuelConsumptionPer100, state.fuelPriceSom) },
                        label = { Text("Км") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = state.fuelConsumptionPer100,
                        onValueChange = { viewModel.updateFuelInputs(state.fuelDistanceKm, it, state.fuelPriceSom) },
                        label = { Text("Л/100км") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = state.fuelPriceSom,
                        onValueChange = { viewModel.updateFuelInputs(state.fuelDistanceKm, state.fuelConsumptionPer100, it) },
                        label = { Text("Сом/л") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(t("Расход: ${String.format(Locale.US, "%.1f", litersNeeded)} л", "Чыгым: ${String.format(Locale.US, "%.1f", litersNeeded)} л"), fontFamily = JetBrainsMono)
                    Text(t("Топливо: $totalFuelSom ${strings.currencySom} (${String.format(Locale.US, "%.1f", perKmSom)} с/км)", "Күйүүчү май: $totalFuelSom ${strings.currencySom} (${String.format(Locale.US, "%.1f", perKmSom)} с/км)"), fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, color = UberBlue, modifier = Modifier.weight(1f))
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = UberGreen.copy(alpha = 0.13f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(t("Чистая прибыль смены (${state.driverShiftHours} ч)", "Нөөмөттүн таза пайдасы (${state.driverShiftHours} с)"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(t("Выручка ${grossShift}с − комиссия ${commissionSom}с − топливо ${totalFuelSom}с", "Түшүм ${grossShift}с − комиссия ${commissionSom}с − май ${totalFuelSom}с"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("$netShiftProfit сом", fontFamily = JetBrainsMono, fontWeight = FontWeight.ExtraBold, color = UberGreen)
                            Text(t("~$netPerHour с/час", "~$netPerHour с/саат"), fontFamily = JetBrainsMono, style = MaterialTheme.typography.labelSmall, color = UberBlue)
                        }
                    }
                }
            }
        }

        DriverPhotoCheckCard(state = state, viewModel = viewModel)

        // Vehicle Documents & Insurance (ОСАГО / Техосмотр / Права)
        Text(t("Документы и страховка", "Документтер жана камсыздандыруу"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        DriverDocDatesCard(
            osagoUntil = state.osagoUntilMillis,
            inspectionUntil = state.inspectionUntilMillis,
            onSet = viewModel::setDriverDocDate
        )
        state.driverDocuments.forEach { doc ->
            val urgent = doc.daysRemaining <= 30
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (urgent) UberRed.copy(alpha = 0.11f) else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(doc.title, fontWeight = FontWeight.Bold)
                        Text(t("${doc.number} • до ${doc.validUntil} (${doc.daysRemaining} дн.)", "${doc.number} • ${doc.validUntil} чейин (${doc.daysRemaining} күн)"), style = MaterialTheme.typography.bodySmall, color = if (urgent) UberRed else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (urgent) {
                        FilledTonalButton(
                            onClick = { viewModel.renewDriverDocument(doc.id) },
                            modifier = Modifier.testTag("renew_doc_${doc.id}")
                        ) {
                            Text(t("Продлить", "Узартуу"), style = MaterialTheme.typography.labelSmall)
                        }
                    } else {
                        Icon(Icons.Default.Verified, contentDescription = "Valid", tint = UberGreen)
                    }
                }
            }
        }

        // Maintenance Reminders
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(strings.maintenance, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            FilledTonalButton(
                onClick = onOpenAddMaintenance,
                modifier = Modifier.testTag("add_maintenance_button")
            ) {
                Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(t("+ ТО", "+ ТТ"))
            }
        }
        state.maintenanceLogs.forEach { item ->
            val leftKm = item.dueMileageKm - item.currentMileageKm
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${item.vehicleName} • ${item.serviceTitle}", fontWeight = FontWeight.Bold)
                        Text(
                            text = if (item.completed) t("Выполнено", "Аткарылды") else t("Осталось: ${leftKm.coerceAtLeast(0)} км (при ${item.dueMileageKm} км)", "Калды: ${leftKm.coerceAtLeast(0)} км (${item.dueMileageKm} кмде)"),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (!item.completed && leftKm <= 1500) UberRed else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Checkbox(
                        checked = item.completed,
                        onCheckedChange = { viewModel.toggleMaintenanceComplete(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DriverProStatusTabContent(
    state: KgTaxiUiState,
    viewModel: KgTaxiViewModel,
    onOpenMeetGreetPlacard: () -> Unit
) {
    val tierName = when {
        state.driverPriorityPoints >= 14 -> t("Платина", "Платина")
        state.driverPriorityPoints >= 9 -> t("Золото", "Алтын")
        else -> t("Серебро", "Күмүш")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Driver card: name, rating, verified car with its number plate.
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth().testTag("driver_profile_card")
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            state.profile.displayName.ifBlank { t("Водитель KG Taxi", "KG Taxi айдоочусу") },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Text(
                            t("Водитель • ${state.selectedCity.name}", "Айдоочу • ${state.selectedCity.name}"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.75f)
                        )
                    }
                    Surface(shape = RoundedCornerShape(12.dp), color = UberAmber) {
                        Text(
                            state.driverRatingAvg?.let { "★ " + String.format(java.util.Locale.US, "%.2f", it) } ?: t("★ новый", "★ жаңы"),
                            fontWeight = FontWeight.Bold,
                            color = Color.Black,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.10f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(34.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                state.driverCar.ifBlank { t("Машина не указана", "Унаа көрсөтүлгөн эмес") },
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            if (state.driverPlate.isNotBlank()) {
                                // Number plate styled like a real plate: white with a black border.
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color.White,
                                    border = androidx.compose.foundation.BorderStroke(2.dp, Color.Black)
                                ) {
                                    Text(
                                        state.driverPlate,
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Black,
                                        color = Color.Black,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        com.example.ui.components.PhoneCheckCard()

        // Status card (tier, priority, photo control) was invented data: demo only.
        if (com.example.FeatureFlags.DEMO_EXTRAS) Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(t("Уровень KG Pro", "KG Pro деңгээли"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f))
                        Text(t("$tierName • +${state.driverPriorityPoints} приоритета", "$tierName • +${state.driverPriorityPoints} артыкчылык"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onPrimary)
                    }
                    Surface(shape = RoundedCornerShape(12.dp), color = UberAmber) {
                        Text(
                            text = state.driverRatingAvg?.let { "★ " + String.format(java.util.Locale.US, "%.2f", it) } ?: t("★ новый", "★ жаңы"),
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Black,
                            color = Color.Black,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.12f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(t("Активность", "Активдүүлүк"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.75f))
                            Text(
                                text = "${state.driverActivityScore} / 100",
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Black,
                                fontSize = 18.sp,
                                color = if (state.driverActivityScore >= 85) UberGreen else UberAmber
                            )
                            Text(t("Точка Б открыта при ≥ 80", "Б чекити ≥ 80 болгондо ачылат"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.65f))
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.12f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(t("Фотоконтроль", "Фотоконтроль"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.75f))
                            Text(
                                text = if (state.driverPhotoControlVerified) t("Пройден ✓", "Өттү ✓") else t("Требуется", "Талап кылынат"),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp,
                                color = UberGreen
                            )
                            Text("Toyota Camry 70", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.65f))
                        }
                    }
                }
            }
        }

        // Yandex Pro Tariff Selector (Choose which classes to receive on the line)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(t("Активные тарифы на линии", "Линиядагы активдүү тарифтер"), fontWeight = FontWeight.Bold)
                Text(t("Включите классы, по которым хотите получать заказы:", "Кайсы класстар боюнча буйрутма алгыңыз келсе, ошону күйгүзүңүз:"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    KgGeoCatalog.taxiTariffs.filter { it.id in com.example.FeatureFlags.ENABLED_TARIFF_IDS }.forEach { t ->
                        val active = t.id in state.driverEnabledTariffs
                        val allowed = state.driverAllowedTariffs.isEmpty() || t.id in state.driverAllowedTariffs
                        FilterChip(
                            selected = active,
                            enabled = allowed,
                            onClick = { viewModel.toggleDriverTariff(t.id) },
                            label = { Text(t.nameRu) },
                            leadingIcon = if (active) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("driver_tariff_toggle_${t.id}")
                        )
                    }
                    if (com.example.FeatureFlags.isServiceEnabled(com.example.data.model.ServiceType.COURIER)) FilterChip(
                        selected = "courier" in state.driverEnabledTariffs,
                        onClick = { viewModel.toggleDriverTariff("courier") },
                        label = { Text(t("Курьер", "Курьер")) }
                    )
                }
            }
        }

        // Auto-Accept Toggle Card
        if (com.example.FeatureFlags.DEMO_EXTRAS) Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(t("Автоприём заказов", "Буйрутмаларды авто кабыл алуу"), fontWeight = FontWeight.Bold)
                    Text(t("Автоматически принимать заказы на линии (+2 к приоритету)", "Линияда буйрутмаларды автоматтык түрдө кабыл алуу (+2 артыкчылык)"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = state.driverAutoAccept,
                    onCheckedChange = { viewModel.toggleDriverAutoAccept() },
                    modifier = Modifier.testTag("driver_pro_auto_accept_switch")
                )
            }
        }

        // Destination Filter ("По пути домой")
        if (com.example.FeatureFlags.DEMO_EXTRAS) DriverDestinationFilterCard(
            enabled = state.driverHomeFilterEnabled,
            targetDistrict = state.driverHomeTargetDistrict,
            onToggleEnabled = { viewModel.setDriverHomeFilter(it, state.driverHomeTargetDistrict) },
            onSelectDistrict = { viewModel.setDriverHomeFilter(true, it) }
        )

        // Coffee break & fatigue monitor
        if (com.example.FeatureFlags.DEMO_EXTRAS) DriverFatigueAndCoffeeBreakCard(
            city = state.selectedCity,
            drivingMinutesToday = state.driverDrivingMinutesToday,
            coffeeBreakActive = state.driverCoffeeBreakActive,
            onToggleCoffeeBreak = viewModel::toggleDriverCoffeeBreak
        )

        // Photo Control & Airport VIP Meet & Greet Placard
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (com.example.FeatureFlags.DEMO_EXTRAS) FilledTonalButton(
                onClick = viewModel::passDriverPhotoControl,
                modifier = Modifier.weight(1f).height(48.dp).testTag("driver_photo_control_button")
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(t("Фотоконтроль", "Фотоконтроль"), maxLines = 1)
            }
            OutlinedButton(
                onClick = onOpenMeetGreetPlacard,
                modifier = Modifier.weight(1f).height(48.dp).testTag("driver_open_vip_placard_button")
            ) {
                Icon(Icons.Default.FlightLand, contentDescription = null, tint = UberBlue, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(t("Табличка в аэропорту", "Аэропорттогу тактайча"), maxLines = 1)
            }
        }
        DriverQualityCard(state = state)
        DriverHelpCard(sending = state.supportSending, onSend = { viewModel.sendSupportMessage(it, null) })
    }
}


/** OSAGO and technical inspection end dates; the app reminds 7 days before. */
@Composable
private fun DriverDocDatesCard(osagoUntil: Long?, inspectionUntil: Long?, onSet: (String, Long?) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    fun pick(kind: String, current: Long?) {
        val cal = java.util.Calendar.getInstance().apply { if (current != null) timeInMillis = current }
        android.app.DatePickerDialog(
            context,
            { _, y, m, d ->
                val millis = java.util.Calendar.getInstance().apply { set(y, m, d, 23, 59, 0) }.timeInMillis
                onSet(kind, millis)
            },
            cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH)
        ).show()
    }
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("osago" to t("ОСАГО действует до", "ОСАГО мөөнөтү"), "inspection" to t("Техосмотр действует до", "Техкароо мөөнөтү")).forEach { (kind, label) ->
                val until = if (kind == "osago") osagoUntil else inspectionUntil
                val days = until?.let { ((it - System.currentTimeMillis()) / (24 * 60 * 60 * 1000L)).toInt() }
                val color = when {
                    days == null -> MaterialTheme.colorScheme.onSurfaceVariant
                    days < 0 -> Color(0xFFC62828)
                    days <= 7 -> Color(0xFFEF6C00)
                    else -> MaterialTheme.colorScheme.primary
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(label, fontWeight = FontWeight.SemiBold)
                        Text(
                            when {
                                until == null -> t("Не указано", "Көрсөтүлгөн эмес")
                                days!! < 0 -> java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.US).format(java.util.Date(until)) + t(" • истёк", " • мөөнөтү бүттү")
                                else -> java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.US).format(java.util.Date(until)) + t(" • осталось $days дн.", " • $days күн калды")
                            },
                            color = color,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    TextButton(onClick = { pick(kind, until) }, modifier = Modifier.testTag("doc_date_$kind")) {
                        Text(if (until == null) t("Указать", "Көрсөтүү") else t("Изменить", "Өзгөртүү"))
                    }
                }
            }
            Text(
                t("Напомним за 7 дней до окончания.", "Бүтөрүнө 7 күн калганда эскертебиз."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}


private val WEEK_DAYS_KG = mapOf("Пн" to "Дш", "Вт" to "Шш", "Ср" to "Шр", "Чт" to "Бш", "Пт" to "Жм", "Сб" to "Иш", "Вс" to "Жк")

private enum class EarningsPeriod(private val ru: String, private val kg: String) {
    DAY(t("День", "Күн"), "Күн"), WEEK(t("Неделя", "Апта"), "Апта"), MONTH(t("Месяц", "Ай"), "Ай"), DATE(t("Дата", "Күнү"), t("Дата", "Күнү"));

    val label: String get() = t(ru, kg)
}

/** Earnings for today, this week, this month or any chosen date — counted from completed trips. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DriverEarningsByPeriodCard(state: KgTaxiUiState) {
    var period by remember { mutableStateOf(EarningsPeriod.DAY) }
    var pickedDay by remember { mutableStateOf<Long?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    val commission = state.ownerBankConfig.commissionPercent
    fun startOf(millis: Long, field: Int? = null): Long = java.util.Calendar.getInstance().apply {
        timeInMillis = millis
        if (field == java.util.Calendar.WEEK_OF_YEAR) { firstDayOfWeek = java.util.Calendar.MONDAY; set(java.util.Calendar.DAY_OF_WEEK, java.util.Calendar.MONDAY) }
        if (field == java.util.Calendar.MONTH) set(java.util.Calendar.DAY_OF_MONTH, 1)
        set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
    val now = System.currentTimeMillis()
    val (from, to) = when (period) {
        EarningsPeriod.DAY -> startOf(now) to Long.MAX_VALUE
        EarningsPeriod.WEEK -> startOf(now, java.util.Calendar.WEEK_OF_YEAR) to Long.MAX_VALUE
        EarningsPeriod.MONTH -> startOf(now, java.util.Calendar.MONTH) to Long.MAX_VALUE
        EarningsPeriod.DATE -> (pickedDay ?: startOf(now)).let { it to it + 24 * 60 * 60 * 1000L }
    }
    val trips = state.driverHistory.filter {
        it.status == com.example.data.firebase.RideStatus.COMPLETED && it.createdAtMillis >= from && it.createdAtMillis < to
    }
    val sum = trips.sumOf { com.example.util.OwnerPayoutGatewayClient.calculateOrderSplit(it.priceSom, commission).driverNetSom }
    val title = when (period) {
        EarningsPeriod.DAY -> t("Сегодня", "Бүгүн")
        EarningsPeriod.WEEK -> t("С понедельника", "Дүйшөмбүдөн")
        EarningsPeriod.MONTH -> t("С 1-го числа", "1-числодон")
        EarningsPeriod.DATE -> java.text.SimpleDateFormat("d MMMM yyyy", Locale("ru")).format(java.util.Date(from))
    }
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().testTag("driver_earnings_periods")) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t("Заработок по периодам", "Мезгил боюнча киреше"), fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EarningsPeriod.values().forEach { p ->
                    FilterChip(
                        selected = period == p,
                        onClick = { period = p; if (p == EarningsPeriod.DATE) showPicker = true },
                        label = { Text(p.label) },
                        leadingIcon = if (p == EarningsPeriod.DATE) ({ Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp)) }) else null
                    )
                }
            }
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("$sum сом", fontFamily = JetBrainsMono, fontSize = 26.sp, fontWeight = FontWeight.Black, color = KgTurquoiseDark)
            Text(t("Поездок: ${trips.size}", "Сапарлар: ${trips.size}"), style = MaterialTheme.typography.bodySmall)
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

/** What the driver owes the service (commission from cash trips) and what is already paid. */
@Composable
private fun DriverBalanceCard(state: KgTaxiUiState) {
    val b = state.driverBalance
    val debt = b.debtSom
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().testTag("driver_balance_card")) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(t("Расчёт с сервисом", "Кызмат менен эсептешүү"), fontWeight = FontWeight.Bold)
            Text(
                when {
                    debt > 0 -> t("Вы должны $debt сом", "Сиз $debt сом карызсыз")
                    debt < 0 -> t("Сервис должен вам ${-debt} сом", "Кызмат сизге ${-debt} сом карыз")
                    else -> t("Долга нет", "Карыз жок")
                },
                fontFamily = JetBrainsMono, fontSize = 24.sp, fontWeight = FontWeight.Black,
                color = if (debt > 0) UberRed else KgTurquoiseDark
            )
            BalanceLine(t("Комиссия с поездок за наличные", "Накталай сапарлардын комиссиясы"), "${b.commissionSom} сом")
            if (b.intercityCommissionSom > 0) BalanceLine(t("Комиссия с мест в межгороде", "Шаар аралык орундардын комиссиясы"), "${b.intercityCommissionSom} сом")
            if (b.cardPayoutSom > 0) BalanceLine(t("Вам за поездки по карте", "Карта менен төлөнгөн сапарлар үчүн сизге"), "−${b.cardPayoutSom} сом")
            if (b.bonusSom > 0) BalanceLine(t("Бонусы за цели (${b.bonusDays} дн.)", "Максат бонустары (${b.bonusDays} күн)"), "−${b.bonusSom} сом")
            BalanceLine(t("Уже оплачено", "Буга чейин төлөндү"), "−${b.paidSom} сом")
            val limit = state.appConfig.debtLimitSom
            Text(
                if (limit > 0) t("Если долг больше $limit сом, выйти на линию нельзя. Оплатите владельцу сервиса — он отметит оплату.", "Карыз $limit сомдон ашса, линияга чыгууга болбойт. Кызмат ээсине төлөңүз — ал төлөмдү белгилейт.")
                else t("Оплачивайте комиссию владельцу сервиса — он отметит оплату в приложении.", "Комиссияны кызмат ээсине төлөңүз — ал төлөмдү тиркемеде белгилейт."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (debt > 0 && state.appConfig.payPhone.isNotBlank()) PayCommission(state.appConfig.payPhone, state.appConfig.payName, debt, state.profile.displayName)
        }
    }
}

/** The owner's number to send the commission to, and a ready message for the receipt. */
@Composable
private fun PayCommission(phone: String, name: String, debt: Int, driverName: String) {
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
                val message = t("Комиссия KG Taxi: $debt сом. Водитель: $driverName. Чек прикрепляю.", "KG Taxi комиссиясы: $debt сом. Айдоочу: $driverName. Чекти тиркеп жатам.")
                val link = "https://wa.me/" + phone.filter { it.isDigit() } + "?text=" + android.net.Uri.encode(message)
                runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(link))) }
            },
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
    t("Почему нельзя выйти на линию?", "Эмне үчүн линияга чыга албайм?") to t("После 12 часов на линии нужен отдых 6 часов. Также нельзя выйти, если долг по комиссии больше лимита.", "Линияда 12 сааттан кийин 6 саат эс алуу керек. Комиссия карызы чектен ашса да чыгууга болбойт."),
    t("Как платить комиссию?", "Комиссияны кантип төлөйм?") to t("Сумма видна во вкладке «Деньги» → «Расчёт с сервисом». Передайте её владельцу сервиса, он отметит оплату.", "Сумма «Акча» → «Кызмат менен эсептешүү» бөлүмүндө көрүнөт. Аны кызмат ээсине бериңиз, ал төлөмдү белгилейт."),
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
                Icon(Icons.Default.HelpOutline, contentDescription = null, tint = KgTurquoiseDark)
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
private fun DriverPhotoCheckCard(state: KgTaxiUiState, viewModel: KgTaxiViewModel) {
    val reg = state.registration
    if (reg?.type != "driver") return
    val at = reg.photoCheckAt
    val next = at?.plus(com.example.ui.PHOTO_CHECK_DAYS * 24 * 3600_000L)
    val overdue = viewModel.photoCheckOverdue()
    val daysLeft = next?.let { ((it - System.currentTimeMillis()) / (24 * 3600_000L)).toInt() }
    var open by remember { mutableStateOf(false) }
    val fmt = remember { java.text.SimpleDateFormat("dd.MM.yyyy", Locale.US) }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (overdue) Color(0xFFFFEBEE) else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().testTag("driver_photo_check_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = if (overdue) UberRed else KgTurquoiseDark)
                Spacer(Modifier.width(8.dp))
                Text(t("Фотоконтроль", "Фотоконтроль"), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            }
            Text(
                when {
                    overdue -> t("Срок прошёл. Пока не пройдёте фотоконтроль, выйти на линию нельзя.", "Мөөнөтү өттү. Фотоконтролдон өтмөйүнчө линияга чыгууга болбойт.")
                    at != null && daysLeft != null -> t("Пройден ${fmt.format(java.util.Date(at))}. Следующий до ${fmt.format(java.util.Date(next))} (осталось $daysLeft дн.)", "${fmt.format(java.util.Date(at))} өттү. Кийинкиси ${fmt.format(java.util.Date(next))} чейин ($daysLeft күн калды)")
                    else -> t("Раз в 30 дней: машина со всех сторон, салон и ваше лицо.", "30 күндө бир жолу: унаа бардык тарабынан, салон жана жүзүңүз.")
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (overdue) UberRed else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = { open = true },
                colors = ButtonDefaults.buttonColors(containerColor = if (overdue) UberRed else KgTurquoise),
                modifier = Modifier.fillMaxWidth().testTag("driver_photo_check_open")
            ) { Text(if (overdue) t("Пройти фотоконтроль", "Фотоконтролдон өтүү") else t("Пройти заранее", "Алдын ала өтүү")) }
        }
    }
    if (open) {
        val photos = remember { mutableStateMapOf<com.example.data.firebase.RegPhoto, android.net.Uri>() }
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { if (!state.driverPhotoCheckSending) open = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { open = false }, enabled = !state.driverPhotoCheckSending) { Icon(Icons.Default.Close, contentDescription = t("Закрыть", "Жабуу")) }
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
                            open = false
                        },
                        enabled = !state.driverPhotoCheckSending && com.example.data.firebase.RegPhoto.PHOTO_CHECK.all { photos[it] != null },
                        colors = ButtonDefaults.buttonColors(containerColor = KgTurquoise),
                        modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp).testTag("driver_photo_check_send")
                    ) { Text(t("Отправить на проверку", "Текшерүүгө жөнөтүү"), fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}


/** Rating, trips and how often the driver cancels (last 100 orders). */
@Composable
private fun DriverQualityCard(state: KgTaxiUiState) {
    val trips = state.driverHistory.count { it.status == com.example.data.firebase.RideStatus.COMPLETED }
    val rate = state.driverCancelRatePercent
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().testTag("driver_quality_card")) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Качество работы", "Иштин сапаты"), fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QualityTile("Рейтинг", state.driverRatingAvg?.let { String.format(Locale.US, "%.2f", it) } ?: t("новый", "жаңы"), Modifier.weight(1f))
                QualityTile(t("Поездок", "Сапарлар"), "$trips", Modifier.weight(1f))
                QualityTile(t("Отмены", "Жокко чыгаруулар"), "$rate%", Modifier.weight(1f), if (rate > 10) UberRed else null)
                QualityTile(t("Принято", "Кабыл алынды"), state.driverAcceptancePercent?.let { "$it%" } ?: "—", Modifier.weight(1f))
            }
            val tags = state.driverHistory.flatMap { it.driverTags }.filter { it in com.example.ui.components.DRIVER_COMPLIMENTS }
                .groupingBy { it }.eachCount().toList().sortedByDescending { it.second }
            if (tags.isNotEmpty()) {
                Text(t("Комплименты пассажиров", "Жүргүнчүлөрдүн мактоолору"), fontWeight = FontWeight.SemiBold)
                Text(tags.take(5).joinToString("  •  ") { "${it.first} ×${it.second}" }, style = MaterialTheme.typography.bodySmall)
            }
            val ctx = androidx.compose.ui.platform.LocalContext.current
            OutlinedButton(onClick = {
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_TEXT, t("Работай водителем в KG Taxi: регистрация прямо в приложении, тариф подбирается сам. Скачать: https://mramantur-site.vercel.app/", "KG Taxi айдоочусу бол: каттоо тиркемеде, тариф өзү тандалат. Жүктөө: https://mramantur-site.vercel.app/"))
                }
                ctx.startActivity(android.content.Intent.createChooser(send, t("Пригласить водителя", "Айдоочуну чакыруу")))
            }, modifier = Modifier.fillMaxWidth()) { Text(t("Пригласить знакомого водителя", "Тааныш айдоочуну чакыруу")) }
            Text(
                if (rate > 10) t("Много отмен. Отменяйте только по серьёзной причине — пассажиры ждут.", "Жокко чыгаруу көп. Олуттуу себеп болгондо гана жокко чыгарыңыз — жүргүнчүлөр күтүшөт.")
                else t("Отмены считаются по последним 100 заказам. Держите меньше 10%.", "Жокко чыгаруулар акыркы 100 буйрутма боюнча эсептелет. 10%дан аз кармаңыз."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun QualityTile(label: String, value: String, modifier: Modifier, color: Color? = null) {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = modifier) {
        Column(Modifier.padding(10.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontWeight = FontWeight.Bold, color = color ?: MaterialTheme.colorScheme.onSurface)
        }
    }
}
