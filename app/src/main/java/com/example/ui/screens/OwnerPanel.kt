package com.example.ui.screens

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firebase.OwnerApplication
import com.example.data.firebase.OwnerDriver
import com.example.data.firebase.RegPhoto
import com.example.data.model.CarCatalog
import com.example.ui.KgTaxiUiState
import com.example.ui.theme.KgInk
import com.example.ui.theme.KgTurquoise
import com.example.ui.theme.KgTurquoiseLight
import kotlinx.coroutines.launch

/**
 * Owner panel (role "admin"): today's numbers, driver applications with document and car photos
 * (approve / reject), and the list of drivers (block / unblock).
 */
@Composable
fun OwnerPanel(
    state: KgTaxiUiState,
    onOpenPhotos: (String) -> Unit,
    onClosePhotos: () -> Unit,
    onApprove: (OwnerApplication) -> Unit,
    onReject: (String, String) -> Unit,
    onSetBlocked: (String, Boolean) -> Unit,
    onSaveConfig: (com.example.data.firebase.AppConfig) -> Unit = {},
    onResolveTicket: (String) -> Unit = {},
    onSetStatsDays: (Int) -> Unit = {},
    onExportCsv: () -> Unit = {},
    onLoadBalances: () -> Unit = {},
    onAddPayment: (String, Int) -> Unit = { _, _ -> }
) {
    var tab by remember { mutableIntStateOf(0) }
    val pending = state.ownerApplications.filter { it.status == "pending" }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.White,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth().testTag("owner_panel")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Панель владельца", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = KgInk)
            OwnerNowSummary(state, onLoadBalances)
            // Period: today / 7 days / 30 days
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(1 to "Сегодня", 7 to "7 дней", 30 to "30 дней").forEach { (d, label) ->
                    FilterChip(
                        selected = state.ownerStatsDays == d,
                        onClick = { onSetStatsDays(d) },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = KgTurquoise, selectedLabelColor = Color.White)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OwnerStat("Заказов", "${state.ownerStats.ridesTotal}", Modifier.weight(1f))
                OwnerStat("Выполнено", "${state.ownerStats.ridesDone}", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OwnerStat("Выручка", "${state.ownerStats.revenueSom} сом", Modifier.weight(1f))
                val commission = state.ownerStats.revenueSom * state.ownerBankConfig.commissionPercent / 100
                OwnerStat("Комиссия ${state.ownerBankConfig.commissionPercent}%", "$commission сом", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OwnerStat("Водителей", "${state.ownerDrivers.size}", Modifier.weight(1f))
                OwnerStat("Отмен", "${state.ownerStats.ridesCancelled}", Modifier.weight(1f))
            }
            if (state.ownerStats.topDrivers.isNotEmpty()) {
                Text("Лучшие водители", fontWeight = FontWeight.Bold, color = KgInk)
                state.ownerStats.topDrivers.forEachIndexed { i, (name, trips, revenue) ->
                    Row {
                        Text("${i + 1}. $name", color = KgInk, modifier = Modifier.weight(1f))
                        Text("$trips поезд. • $revenue сом", color = KgInk.copy(alpha = 0.7f))
                    }
                }
            }
            if (state.ownerStats.cancelReasons.isNotEmpty()) {
                Text("Причины отмен", fontWeight = FontWeight.Bold, color = KgInk)
                state.ownerStats.cancelReasons.take(6).forEach { (reason, n) ->
                    Row {
                        Text(reason, color = KgInk, modifier = Modifier.weight(1f))
                        Text("$n", color = KgInk.copy(alpha = 0.7f), fontWeight = FontWeight.Bold)
                    }
                }
            }
            OwnerMissingCarsMap(state)
            OutlinedButton(onClick = onExportCsv, modifier = Modifier.fillMaxWidth().testTag("owner_export_csv")) {
                Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Выгрузить в таблицу (Excel)")
            }

            val openTickets = state.supportTickets.count { it.status == "open" }
            ScrollableTabRow(selectedTabIndex = tab, containerColor = Color.White, contentColor = KgTurquoise, edgePadding = 0.dp) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Заявки (${pending.size})") }, modifier = Modifier.testTag("owner_tab_apps"))
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Водители") }, modifier = Modifier.testTag("owner_tab_drivers"))
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Цены") }, modifier = Modifier.testTag("owner_tab_prices"))
                Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text("Поддержка ($openTickets)") }, modifier = Modifier.testTag("owner_tab_support"))
            }
            when (tab) {
                0 -> {
                    if (state.ownerApplications.isEmpty()) EmptyNote("Заявок пока нет")
                    state.ownerApplications.forEach { app ->
                        ApplicationCard(app, onOpen = { onOpenPhotos(app.uid) })
                    }
                }
                1 -> {
                    LaunchedEffect(state.ownerDrivers.size) { onLoadBalances() }
                    if (state.ownerDrivers.isEmpty() && state.ownerBlockedDrivers.isEmpty()) EmptyNote("Водителей пока нет")
                    val totalDebt = state.ownerDriverBalances.values.sumOf { it.debtSom.coerceAtLeast(0) }
                    if (totalDebt > 0) Text("Всего долг водителей: $totalDebt сом", fontWeight = FontWeight.Bold, color = Color(0xFFC62828))
                    (state.ownerDrivers + state.ownerBlockedDrivers).forEach { d ->
                        DriverRow(d, onSetBlocked, state.ownerDriverBalances[d.uid], onAddPayment, state.appConfig.prepaid)
                    }
                }
                2 -> PricesEditor(state, onSaveConfig)
                else -> {
                    if (state.supportTickets.isEmpty()) EmptyNote("Обращений пока нет")
                    state.supportTickets.forEach { t -> TicketRow(t, onResolveTicket) }
                }
            }
        }
    }

    val openUid = state.ownerPhotosUid
    val openApp = state.ownerApplications.firstOrNull { it.uid == openUid }
    if (openApp != null) {
        ApplicationDialog(
            app = openApp,
            photos = state.ownerPhotos,
            onApprove = { onApprove(openApp); onClosePhotos() },
            onReject = { reason -> onReject(openApp.uid, reason); onClosePhotos() },
            onDismiss = onClosePhotos
        )
    }
}

/** Tariff prices, commission and the first-ride promo. Saved to config/app, applied for everyone at once. */
@Composable
private fun PricesEditor(state: KgTaxiUiState, onSave: (com.example.data.firebase.AppConfig) -> Unit) {
    val cfg = state.appConfig
    val ids = com.example.data.model.KgGeoCatalog.taxiTariffs.map { it.id }.filter { it in com.example.FeatureFlags.ENABLED_TARIFF_IDS }
    val defaults = com.example.data.model.KgGeoCatalog.taxiTariffs.associateBy { it.id }
    // "" = prices for all cities; otherwise the prices that differ in this city.
    var cityScope by remember { mutableStateOf("") }
    fun common(id: String) = cfg.tariffs[id] ?: com.example.data.firebase.TariffPrice(defaults[id]?.baseSom ?: 0, defaults[id]?.perKmSom ?: 0)
    fun shown(id: String) = cfg.cityTariffs[cityScope]?.get(id) ?: common(id)
    val base = remember(cfg, cityScope) { mutableStateMapOf<String, String>().apply { ids.forEach { put(it, shown(it).baseSom.toString()) } } }
    val perKm = remember(cfg, cityScope) { mutableStateMapOf<String, String>().apply { ids.forEach { put(it, shown(it).perKmSom.toString()) } } }
    var commission by remember(cfg) { mutableStateOf((cfg.commissionPercent ?: state.ownerBankConfig.commissionPercent).toString()) }
    var promoCode by remember(cfg) { mutableStateOf(cfg.promoCode) }
    var promoPercent by remember(cfg) { mutableStateOf(cfg.promoPercent.takeIf { it > 0 }?.toString() ?: "20") }
    var promoActive by remember(cfg) { mutableStateOf(cfg.promoActive) }
    val routes = com.example.data.model.KgGeoCatalog.intercityRoutes
    val seat = remember(cfg) { mutableStateMapOf<String, String>().apply { routes.forEach { put(it.id, (cfg.intercity[it.id] ?: it.seatPriceSom).toString()) } } }
    var referral by remember(cfg) { mutableStateOf(cfg.referralPercent.toString()) }
    var goalTrips by remember(cfg) { mutableStateOf(cfg.goalTrips.toString()) }
    var goalBonus by remember(cfg) { mutableStateOf(cfg.goalBonusSom.toString()) }
    var debtLimit by remember(cfg) { mutableStateOf(cfg.debtLimitSom.toString()) }
    var prepaid by remember(cfg) { mutableStateOf(cfg.prepaid) }
    var payPhone by remember(cfg) { mutableStateOf(cfg.payPhone) }
    var payName by remember(cfg) { mutableStateOf(cfg.payName) }
    var hidden by remember(cfg) { mutableStateOf(cfg.hiddenOptions.toSet()) }
    var nightPercent by remember(cfg) { mutableStateOf(cfg.nightPercent.toString()) }
    var nightFrom by remember(cfg) { mutableStateOf(cfg.nightFromHour.toString()) }
    var nightTo by remember(cfg) { mutableStateOf(cfg.nightToHour.toString()) }
    var holidayPercent by remember(cfg) { mutableStateOf(cfg.holidayPercent.toString()) }
    var lateCancel by remember(cfg) { mutableStateOf(cfg.lateCancelSom.toString()) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Цены тарифов (сом)", fontWeight = FontWeight.Bold, color = KgInk)
        CityField("Город", cityScope, "все города", "owner_price_city") { cityScope = it }
        Text(
            if (cityScope.isBlank()) "Общие цены. Для отдельного города выберите его выше."
            else "Цены только для города $cityScope. То, что совпадает с общими, будет меняться вместе с ними. Не сохранённые правки пропадут при смене города.",
            style = MaterialTheme.typography.bodySmall,
            color = KgInk.copy(alpha = 0.6f)
        )
        val withOwnPrices = cfg.cityTariffs.keys.sorted()
        if (withOwnPrices.isNotEmpty()) Text("Свои цены: " + withOwnPrices.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = KgInk)
        if (cityScope in cfg.cityTariffs) {
            OutlinedButton(
                onClick = { onSave(cfg.copy(commissionPercent = cfg.commissionPercent ?: state.ownerBankConfig.commissionPercent, cityTariffs = cfg.cityTariffs - cityScope)) },
                modifier = Modifier.testTag("owner_reset_city_prices")
            ) { Text("Вернуть общие цены для города") }
        }
        ids.forEach { id ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(CarCatalog.tariffLabel(id), modifier = Modifier.width(84.dp), color = KgInk)
                NumField(base[id].orEmpty(), { base[id] = it }, "Посадка", Modifier.weight(1f))
                NumField(perKm[id].orEmpty(), { perKm[id] = it }, "За км", Modifier.weight(1f))
            }
        }
        NumField(commission, { commission = it }, "Комиссия сервиса, %", Modifier.fillMaxWidth())
        HorizontalDivider()
        Text("Ночной и праздничный тариф", fontWeight = FontWeight.Bold, color = KgInk)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField(nightPercent, { nightPercent = it }, "Ночью +%", Modifier.weight(1f))
            NumField(nightFrom, { nightFrom = it }, "С (час)", Modifier.weight(1f))
            NumField(nightTo, { nightTo = it }, "До (час)", Modifier.weight(1f))
        }
        NumField(holidayPercent, { holidayPercent = it }, "Праздник сегодня: +% (0 — выключено)", Modifier.fillMaxWidth())
        Text(
            "Например, ночью +20% с 23 до 6. Праздничную надбавку включайте в день праздника и выключайте (0) после.",
            style = MaterialTheme.typography.bodySmall,
            color = KgInk.copy(alpha = 0.6f)
        )
        NumField(lateCancel, { lateCancel = it }, "Отмена после приезда водителя: плата водителю, сом (0 — нет)", Modifier.fillMaxWidth())
        HorizontalDivider()
        Text("Межгород: цена за место (сом)", fontWeight = FontWeight.Bold, color = KgInk)
        routes.forEach { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${r.fromCity} → ${r.toCity}", modifier = Modifier.weight(1.4f), color = KgInk)
                NumField(seat[r.id].orEmpty(), { seat[r.id] = it }, "За место", Modifier.weight(1f))
            }
        }
        HorizontalDivider()
        NumField(referral, { referral = it }, "«Пригласи друга»: скидка другу, %", Modifier.fillMaxWidth())
        HorizontalDivider()
        Text("Водители: цель дня и долг", fontWeight = FontWeight.Bold, color = KgInk)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumField(goalTrips, { goalTrips = it }, "Поездок за день", Modifier.weight(1f))
            NumField(goalBonus, { goalBonus = it }, "Бонус, сом", Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Лицевой счёт: водитель пополняет вперёд, с пустым счётом заказов нет", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = KgInk)
            Switch(checked = prepaid, onCheckedChange = { prepaid = it }, modifier = Modifier.testTag("owner_prepaid"))
        }
        if (!prepaid) NumField(debtLimit, { debtLimit = it }, "Макс. долг для выхода на линию, сом (0 — без лимита)", Modifier.fillMaxWidth())
        OutlinedTextField(
            value = payPhone,
            onValueChange = { payPhone = it.filter { c -> c.isDigit() || c == '+' }.take(20) },
            label = { Text("Номер MBank для оплаты комиссии (+996…)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("owner_pay_phone")
        )
        if (payPhone.isBlank()) Text(
            "Номер не указан — водители видят долг, но не знают, куда платить. Впишите номер и нажмите «Сохранить».",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFC62828)
        )
        OutlinedTextField(
            value = payName,
            onValueChange = { payName = it.take(60) },
            label = { Text("Имя получателя (как в банке)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("owner_pay_name")
        )
        HorizontalDivider()
        Text("Страница заказа: что видят пассажиры", fontWeight = FontWeight.Bold, color = KgInk)
        com.example.data.model.OrderOptions.ALL.forEach { (key, title) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, modifier = Modifier.weight(1f), color = KgInk)
                Switch(
                    checked = key !in hidden,
                    onCheckedChange = { on -> hidden = if (on) hidden - key else hidden + key },
                    modifier = Modifier.testTag("owner_option_$key")
                )
            }
        }
        HorizontalDivider()
        Text("Промокод на первую поездку", fontWeight = FontWeight.Bold, color = KgInk)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = promoCode,
                onValueChange = { promoCode = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(20) },
                label = { Text("Код") },
                singleLine = true,
                modifier = Modifier.weight(1.4f)
            )
            NumField(promoPercent, { promoPercent = it }, "Скидка %", Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Промокод включён", modifier = Modifier.weight(1f), color = KgInk)
            Switch(checked = promoActive, onCheckedChange = { promoActive = it })
        }
        Button(
            onClick = {
                val entered = ids.associateWith { id ->
                    com.example.data.firebase.TariffPrice(base[id]?.toIntOrNull() ?: 0, perKm[id]?.toIntOrNull() ?: 0)
                }
                // For a city keep only what differs from the common prices.
                val own = entered.filter { (id, p) -> p != common(id) }
                val cityPrices = when {
                    cityScope.isBlank() -> cfg.cityTariffs
                    own.isEmpty() -> cfg.cityTariffs - cityScope
                    else -> cfg.cityTariffs + (cityScope to own)
                }
                onSave(
                    com.example.data.firebase.AppConfig(
                        commissionPercent = commission.toIntOrNull() ?: 14,
                        tariffs = if (cityScope.isBlank()) entered else cfg.tariffs,
                        cityTariffs = cityPrices,
                        hiddenOptions = hidden.toList(),
                        promoCode = promoCode,
                        promoPercent = promoPercent.toIntOrNull() ?: 0,
                        promoActive = promoActive && promoCode.isNotBlank(),
                        intercity = routes.associate { it.id to (seat[it.id]?.toIntOrNull() ?: it.seatPriceSom) },
                        referralPercent = referral.toIntOrNull() ?: 20,
                        goalTrips = goalTrips.toIntOrNull() ?: 0,
                        goalBonusSom = goalBonus.toIntOrNull() ?: 0,
                        debtLimitSom = debtLimit.toIntOrNull() ?: 0,
                        prepaid = prepaid,
                        payPhone = payPhone,
                        payName = payName,
                        nightPercent = nightPercent.toIntOrNull() ?: 0,
                        nightFromHour = (nightFrom.toIntOrNull() ?: 23).coerceIn(0, 23),
                        nightToHour = (nightTo.toIntOrNull() ?: 6).coerceIn(0, 23),
                        holidayPercent = holidayPercent.toIntOrNull() ?: 0,
                        lateCancelSom = lateCancel.toIntOrNull() ?: 0
                    )
                )
            },
            colors = ButtonDefaults.buttonColors(containerColor = KgTurquoise),
            modifier = Modifier.fillMaxWidth().testTag("owner_save_prices")
        ) { Text("Сохранить для всех") }
        Text(
            "Новые цены сразу видят все пассажиры, обновлять приложение не нужно.",
            style = MaterialTheme.typography.bodySmall,
            color = KgInk.copy(alpha = 0.6f)
        )
    }
}

@Composable
private fun NumField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter { c -> c.isDigit() }.take(5)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
        modifier = modifier
    )
}

@Composable
private fun TicketRow(t: com.example.data.firebase.SupportTicket, onResolve: (String) -> Unit) {
    val context = LocalContext.current
    val date = remember(t.createdAtMillis) {
        if (t.createdAtMillis > 0) java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.US).format(java.util.Date(t.createdAtMillis)) else ""
    }
    Surface(shape = RoundedCornerShape(14.dp), color = if (t.status == "open") Color(0xFFFFF8E1) else Color(0xFFF7FAFA), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row {
                Text(t.name, fontWeight = FontWeight.Bold, color = KgInk, modifier = Modifier.weight(1f))
                Text(date, style = MaterialTheme.typography.labelMedium, color = KgInk.copy(alpha = 0.6f))
            }
            if (t.rideId != null) Text("Жалоба на поездку", style = MaterialTheme.typography.labelMedium, color = Color(0xFFC62828))
            Text(t.text, color = KgInk)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (t.phone.isNotBlank()) {
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:${t.phone}")))
                        }
                    }) { Text("Позвонить ${t.phone}") }
                }
                if (t.status == "open") {
                    TextButton(onClick = { onResolve(t.id) }) { Text("Решено") }
                } else {
                    Text("Решено", color = Color(0xFF2E7D32), modifier = Modifier.padding(top = 12.dp))
                }
            }
        }
    }
}

@Composable
private fun OwnerStat(label: String, value: String, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(14.dp), color = KgTurquoiseLight, modifier = modifier) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = KgInk.copy(alpha = 0.7f))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = KgInk)
        }
    }
}

@Composable
private fun EmptyNote(text: String) {
    Text(text, color = KgInk.copy(alpha = 0.6f), modifier = Modifier.padding(vertical = 8.dp))
}

private fun statusLabel(status: String) = when (status) {
    "approved" -> "Одобрен"
    "rejected" -> "Отклонён"
    else -> "На проверке"
}

@Composable
private fun ApplicationCard(app: OwnerApplication, onOpen: () -> Unit) {
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFF7FAFA),
        modifier = Modifier.fillMaxWidth().testTag("owner_app_${app.uid}")
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(app.fullName, fontWeight = FontWeight.Bold, color = KgInk)
                Text("${app.car} • ${app.plate}", style = MaterialTheme.typography.bodySmall, color = KgInk.copy(alpha = 0.75f))
                Text(
                    "${app.city} • тарифы: ${app.tariffs.joinToString { CarCatalog.tariffLabel(it) }.ifBlank { "—" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = KgInk.copy(alpha = 0.75f)
                )
            }
            val color = when (app.status) { "approved" -> Color(0xFF2E7D32); "rejected" -> Color(0xFFC62828); else -> KgTurquoise }
            Text(statusLabel(app.status), color = color, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DriverRow(
    d: OwnerDriver,
    onSetBlocked: (String, Boolean) -> Unit,
    balance: com.example.data.model.DriverBalance? = null,
    onAddPayment: (String, Int) -> Unit = { _, _ -> },
    prepaid: Boolean = false
) {
    var payOpen by remember { mutableStateOf(false) }
    var amount by remember { mutableStateOf("") }
    var docsOpen by remember { mutableStateOf(false) }
    if (docsOpen) DriverDocsDialog(d) { docsOpen = false }
    var tariffsOpen by remember { mutableStateOf(false) }
    if (tariffsOpen) DriverTariffsDialog(d) { tariffsOpen = false }
    if (payOpen) {
        AlertDialog(
            onDismissRequest = { payOpen = false },
            title = { Text(if (prepaid) "Пополнить счёт" else "Оплата от водителя") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (prepaid) "${d.name} • на счету ${balance?.accountSom ?: 0} сом" else "${d.name} • долг ${balance?.debtSom ?: 0} сом")
                    NumField(amount, { amount = it }, "Получено, сом", Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = { onAddPayment(d.uid, amount.toIntOrNull() ?: 0); amount = ""; payOpen = false }, enabled = (amount.toIntOrNull() ?: 0) > 0) { Text("Записать") }
            },
            dismissButton = { TextButton(onClick = { payOpen = false }) { Text("Отмена") } }
        )
    }
    Column {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(d.name.ifBlank { d.uid.take(8) }, fontWeight = FontWeight.Bold, color = if (d.blocked) Color.Gray else KgInk)
            Text("${d.car} • ${d.plate}", style = MaterialTheme.typography.bodySmall, color = KgInk.copy(alpha = 0.7f))
            if (balance != null) {
                val bad = if (prepaid) balance.accountSom <= 0 else balance.debtSom > 0
                Text(
                    when {
                        prepaid -> "На счету: ${balance.accountSom} сом"
                        balance.debtSom > 0 -> "Долг: ${balance.debtSom} сом"
                        else -> "Долга нет"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = if (bad) Color(0xFFC62828) else KgTurquoise
                )
            }
            DocLine("ОСАГО", d.insuranceUntil)
            DocLine("Техосмотр", d.inspectionUntil)
            DocLine("Лицензия такси", d.taxiLicenseUntil)
        }
        if (d.blocked) {
            TextButton(onClick = { onSetBlocked(d.uid, false) }) { Text("Разблокировать") }
        } else {
            TextButton(onClick = { onSetBlocked(d.uid, true) }, colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFC62828))) {
                Text("Заблокировать")
            }
        }
    }
    Row {
        if (prepaid || (balance != null && balance.debtSom > 0)) TextButton(onClick = { payOpen = true }, modifier = Modifier.testTag("owner_driver_pay_${d.uid}")) { Text(if (prepaid) "Пополнить" else "Принять оплату") }
        TextButton(onClick = { docsOpen = true }, modifier = Modifier.testTag("owner_driver_docs_${d.uid}")) { Text("Сроки документов") }
        TextButton(onClick = { tariffsOpen = true }, modifier = Modifier.testTag("owner_driver_tariffs_${d.uid}")) { Text("Тарифы") }
    }
    }
}

/** "ОСАГО до 01.03.2027", red when it ends within two weeks or has ended. */
@Composable
private fun DocLine(name: String, date: String) {
    if (date.isBlank()) {
        Text("$name: срок не указан", style = MaterialTheme.typography.bodySmall, color = KgInk.copy(alpha = 0.5f))
        return
    }
    val left = com.example.util.DocExpiry.daysLeft(date)
    val text = when {
        left == null -> "$name до $date"
        left < 0 -> "$name закончился $date"
        left <= com.example.util.DocExpiry.WARN_DAYS -> "$name до $date — осталось $left дн."
        else -> "$name до $date"
    }
    val soon = left != null && left <= com.example.util.DocExpiry.WARN_DAYS
    Text(text, style = MaterialTheme.typography.bodySmall, fontWeight = if (soon) FontWeight.Bold else FontWeight.Normal,
        color = if (soon) Color(0xFFC62828) else KgInk.copy(alpha = 0.7f))
}

/** Tariffs that depend on the car itself. */
private val CAR_CLASS_TARIFFS = listOf("econom", "comfort", "comfort_plus", "business", "premium", "minivan")

/** Tariffs the owner opens after checking an extra: a seat, a ramp, the licence. */
private val EXTRA_TARIFFS = listOf("econom_plus", "airport", "child", "lady", "inva", "green_ev", "courier", "sober_driver")

/** Owner opens or closes the tariffs of an approved driver. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DriverTariffsDialog(d: OwnerDriver, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(d.tariffs.toSet()) }
    var saving by remember { mutableStateOf(false) }
    // Anything else the driver has (truck, wedding, hourly) stays visible, so it is not lost.
    val byCar = remember { CAR_CLASS_TARIFFS + d.tariffs.filter { it !in CAR_CLASS_TARIFFS && it !in EXTRA_TARIFFS } }
    fun flip(id: String) { on = if (id in on) on - id else on + id }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Тарифы водителя") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                Text("${d.name.ifBlank { d.uid.take(8) }} • ${d.car}", style = MaterialTheme.typography.bodySmall, color = KgInk.copy(alpha = 0.7f))
                Text("По машине", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    byCar.forEach { id ->
                        FilterChip(
                            selected = id in on,
                            onClick = { flip(id) },
                            label = { Text(CarCatalog.tariffLabel(id)) },
                            leadingIcon = if (id in on) { { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) } } else null,
                            modifier = Modifier.testTag("owner_tariff_$id")
                        )
                    }
                }
                Text("Включите после проверки", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                EXTRA_TARIFFS.forEach { id ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(CarCatalog.tariffLabel(id), modifier = Modifier.weight(1f))
                        Switch(checked = id in on, onCheckedChange = { flip(id) }, modifier = Modifier.testTag("owner_tariff_$id"))
                    }
                }
                if (on.isEmpty()) Text("Оставьте хотя бы один тариф.", style = MaterialTheme.typography.bodySmall, color = Color(0xFFC62828))
            }
        },
        confirmButton = {
            Button(
                // An empty list would count as "everything open" in the driver app.
                enabled = !saving && on.isNotEmpty(),
                onClick = {
                    saving = true
                    scope.launch {
                        val r = com.example.data.firebase.OwnerRepository(context).setDriverTariffs(d.uid, on.toList())
                        saving = false
                        android.widget.Toast.makeText(context, if (r.isSuccess) "Сохранено" else "Не удалось сохранить", android.widget.Toast.LENGTH_SHORT).show()
                        if (r.isSuccess) onClose()
                    }
                },
                modifier = Modifier.testTag("owner_tariffs_save")
            ) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Отмена") } }
    )
}

/** Owner enters the ОСАГО and техосмотр end dates of one driver. */
@Composable
private fun DriverDocsDialog(d: OwnerDriver, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var insurance by remember { mutableStateOf(d.insuranceUntil) }
    var inspection by remember { mutableStateOf(d.inspectionUntil) }
    var taxiLicense by remember { mutableStateOf(d.taxiLicenseUntil) }
    var saving by remember { mutableStateOf(false) }
    fun ok(s: String) = s.isEmpty() || parseRuDate(s) != null
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Сроки документов") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(d.name.ifBlank { d.uid.take(8) }, fontWeight = FontWeight.Bold)
                OutlinedTextField(insurance, { insurance = formatRuDateInput(it) }, label = { Text("ОСАГО до (ДД.ММ.ГГГГ)") },
                    singleLine = true, isError = !ok(insurance),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("owner_doc_insurance"))
                OutlinedTextField(inspection, { inspection = formatRuDateInput(it) }, label = { Text("Техосмотр до (ДД.ММ.ГГГГ)") },
                    singleLine = true, isError = !ok(inspection),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("owner_doc_inspection"))
                OutlinedTextField(taxiLicense, { taxiLicense = formatRuDateInput(it) }, label = { Text("Лицензия такси до (ДД.ММ.ГГГГ)") },
                    singleLine = true, isError = !ok(taxiLicense),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("owner_doc_taxi_license"))
                Text("Водитель получит напоминание за ${com.example.util.DocExpiry.WARN_DAYS} дней до конца срока.",
                    style = MaterialTheme.typography.bodySmall, color = KgInk.copy(alpha = 0.6f))
            }
        },
        confirmButton = {
            Button(
                enabled = !saving && ok(insurance) && ok(inspection) && ok(taxiLicense),
                onClick = {
                    saving = true
                    scope.launch {
                        val r = com.example.data.firebase.OwnerRepository(context).setDocDates(d.uid, insurance, inspection, taxiLicense)
                        saving = false
                        android.widget.Toast.makeText(context, if (r.isSuccess) "Сохранено" else "Не удалось сохранить", android.widget.Toast.LENGTH_SHORT).show()
                        if (r.isSuccess) onClose()
                    }
                }
            ) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Отмена") } }
    )
}

@Composable
private fun ApplicationDialog(
    app: OwnerApplication,
    photos: Map<String, String>,
    onApprove: () -> Unit,
    onReject: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var rejecting by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(app.fullName, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Статус: ${statusLabel(app.status)}")
                Text("Телефон: ${app.phone}")
                Text("Город: ${app.city}")
                Text("Паспорт: ${app.passportNumber.ifBlank { "—" }}")
                Text("ВУ: ${app.licenseNumber} • стаж ${app.experienceYears} лет")
                if (app.birthDate.isNotBlank()) Text("Дата рождения: ${app.birthDate}" + (com.example.ui.screens.ageFromRuDate(app.birthDate)?.let { " ($it лет)" } ?: ""))
                if (app.workType.isNotBlank()) Text("Работает: ${app.workType}")
                if (app.insuranceUntil.isNotBlank()) Text("ОСАГО до: ${app.insuranceUntil}")
                Text("Лицензия такси до: ${app.taxiLicenseUntil.ifBlank { "нет" }}")
                Text("Авто: ${app.car} • ${app.plate}")
                Text("Тарифы: ${app.tariffs.joinToString { CarCatalog.tariffLabel(it) }.ifBlank { "—" }}")
                if (app.payPhone.isNotBlank()) Text("Для переводов: ${app.payPhone}")
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                if (photos.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = KgTurquoise)
                        Text("Загружаем фото…")
                    }
                }
                RegPhoto.entries.forEach { kind ->
                    photos[kind.id]?.let { b64 -> PhotoPreview(kind.title, b64) }
                }
                if (rejecting) {
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it.take(200) },
                        label = { Text("Причина отказа") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            if (app.status != "approved") {
                Button(
                    onClick = { if (rejecting) onReject(reason) else onApprove() },
                    colors = ButtonDefaults.buttonColors(containerColor = if (rejecting) Color(0xFFC62828) else KgTurquoise),
                    modifier = Modifier.testTag("owner_confirm")
                ) { Text(if (rejecting) "Отклонить" else "Одобрить") }
            }
        },
        dismissButton = {
            Row {
                if (app.status == "pending" && !rejecting) {
                    TextButton(onClick = { rejecting = true }) { Text("Отказать", color = Color(0xFFC62828)) }
                }
                TextButton(onClick = onDismiss) { Text("Закрыть") }
            }
        }
    )
}

@Composable
private fun PhotoPreview(title: String, base64: String) {
    val bitmap = remember(base64) {
        runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp).clip(RoundedCornerShape(12.dp))
            )
        } else {
            Text("Не удалось открыть фото", color = Color.Gray)
        }
    }
}

/**
 * Where cars were missing: orange spots are orders of the chosen period that were cancelled
 * before any driver took them; small turquoise pins are cars on the line right now.
 */
@Composable
private fun OwnerMissingCarsMap(state: KgTaxiUiState) {
    val points = state.ownerStats.unserved
    val context = androidx.compose.ui.platform.LocalContext.current
    val repo = remember { com.example.data.firebase.DriverLocationRepository(context) }
    val all by remember { repo.observeAll() }.collectAsState(initial = emptyList())
    val now = System.currentTimeMillis()
    val cars = all.filter { now - it.updatedAtMillis < com.example.data.firebase.DriverLocationRepository.STALE_AFTER_MS }
    Text("Где не хватило машин", fontWeight = FontWeight.Bold, color = KgInk)
    if (points.isEmpty()) {
        Text(
            "За этот период нет заказов, которые отменились без водителя.",
            style = MaterialTheme.typography.bodySmall,
            color = KgInk.copy(alpha = 0.6f)
        )
        return
    }
    Text(
        "Оранжевые пятна — заказы, к которым никто не приехал (${points.size}). Бирюзовые точки — машины на линии сейчас. Туда стоит звать водителей.",
        style = MaterialTheme.typography.bodySmall,
        color = KgInk.copy(alpha = 0.6f)
    )
    val center = remember(points) {
        com.example.data.model.GeoPoint(points.map { it.lat }.average(), points.map { it.lng }.average())
    }
    val carColor = android.graphics.Color.rgb(0, 131, 143)
    com.example.ui.components.OsmMapLayer(
        center = center,
        centerKey = "owner_missing_${points.size}",
        pins = cars.map {
            com.example.ui.components.OsmPin(com.example.data.model.GeoPoint(it.lat, it.lng), "", carColor, "Машина", small = true)
        },
        route = emptyList(),
        routeColor = carColor,
        darkTheme = com.example.ui.theme.isAppDark(),
        fitTo = points,
        onTap = null,
        heat = points,
        bottomCovered = false,
        modifier = Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(14.dp)).testTag("owner_missing_map")
    )
}

/** One glance: rides today, cars on the line now, money drivers owe. */
@Composable
private fun OwnerNowSummary(state: KgTaxiUiState, onLoadBalances: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val repo = remember { com.example.data.firebase.DriverLocationRepository(context) }
    val all by remember { repo.observeAll() }.collectAsState(initial = emptyList())
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            now = System.currentTimeMillis()
        }
    }
    LaunchedEffect(state.ownerDrivers.size) { if (state.ownerDrivers.isNotEmpty()) onLoadBalances() }
    val online = all.filter { now - it.updatedAtMillis < com.example.data.firebase.DriverLocationRepository.STALE_AFTER_MS }
    val debt = state.ownerDriverBalances.values.sumOf { it.debtSom.coerceAtLeast(0) }
    val debtors = state.ownerDriverBalances.values.count { it.debtSom > 0 }
    val today = state.ownerToday
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = com.example.ui.theme.KgTurquoiseBg,
        border = androidx.compose.foundation.BorderStroke(1.dp, com.example.ui.theme.KgTurquoiseLight),
        modifier = Modifier.fillMaxWidth().testTag("owner_now_summary")
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Сейчас", fontWeight = FontWeight.Bold, color = KgInk)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OwnerStat("Поездок сегодня", "${today.ridesDone} из ${today.ridesTotal}", Modifier.weight(1f))
                OwnerStat("На линии", "${online.size} (своб. ${online.count { !it.busy }})", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OwnerStat("Выручка сегодня", "${today.revenueSom} сом", Modifier.weight(1f))
                OwnerStat("Долги водителей", if (debt > 0) "$debt сом ($debtors)" else "нет", Modifier.weight(1f))
            }
            val docsSoon = state.ownerDrivers.filter {
                com.example.util.DocExpiry.isSoon(it.insuranceUntil) || com.example.util.DocExpiry.isSoon(it.inspectionUntil) ||
                    com.example.util.DocExpiry.isSoon(it.taxiLicenseUntil)
            }
            if (docsSoon.isNotEmpty()) Text(
                "Документы заканчиваются: " + docsSoon.joinToString(", ") { it.name.ifBlank { it.uid.take(6) } } + " (вкладка «Водители»)",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFC62828),
                modifier = Modifier.testTag("owner_docs_soon")
            )
        }
    }
}
