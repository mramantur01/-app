package com.example.ui.components

import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.OilBarrel
import androidx.compose.material.icons.filled.Shield
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.example.i18n.tripsWordRu
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.firebase.RideStatus
import com.example.data.firebase.SharedRide
import com.example.i18n.t
import com.example.ui.KgTaxiUiState
import com.example.ui.commissionAt
import java.util.Calendar
import java.util.Locale

/** Money and car helpers for the driver: day/week summary, best hours, expenses, car reminders. All kept on the phone. */
object DriverNotes {
    private fun p(c: Context) = c.applicationContext.getSharedPreferences("driver_notes", Context.MODE_PRIVATE)

    /** Expenses are stored as lines "millis|category|amount". */
    fun expenses(c: Context): List<Triple<Long, String, Int>> =
        p(c).getString("expenses", "").orEmpty().split("\n").mapNotNull {
            val a = it.split("|")
            if (a.size == 3) Triple(a[0].toLongOrNull() ?: return@mapNotNull null, a[1], a[2].toIntOrNull() ?: return@mapNotNull null) else null
        }

    fun addExpense(c: Context, category: String, amount: Int) {
        val line = "${System.currentTimeMillis()}|${category.replace("|", " ").replace("\n", " ")}|$amount"
        val old = p(c).getString("expenses", "").orEmpty()
        p(c).edit().putString("expenses", if (old.isBlank()) line else "$old\n$line").apply()
    }

    fun removeExpense(c: Context, millis: Long) {
        val keep = expenses(c).filter { it.first != millis }.joinToString("\n") { "${it.first}|${it.second}|${it.third}" }
        p(c).edit().putString("expenses", keep).apply()
    }

    /** The car's fuel use (litres per 100 km) and the price of a litre, for the automatic petrol sum. */
    fun fuelUse(c: Context): Float = p(c).getFloat("fuel_use", 8.5f)
    fun fuelPrice(c: Context): Int = p(c).getInt("fuel_price", 75)
    fun setFuel(c: Context, use: Float, price: Int) = p(c).edit().putFloat("fuel_use", use).putInt("fuel_price", price).apply()

    /** Car reminder dates (millis of the due day), 0 = not set. */
    fun reminder(c: Context, key: String): Long = p(c).getLong("rem_$key", 0L)
    fun setReminder(c: Context, key: String, millis: Long) = p(c).edit().putLong("rem_$key", millis).apply()
}

private fun dayStart(millis: Long, weekStart: Boolean = false, monthStart: Boolean = false): Long = Calendar.getInstance().apply {
    timeInMillis = millis
    if (weekStart) { firstDayOfWeek = Calendar.MONDAY; set(Calendar.DAY_OF_WEEK, Calendar.MONDAY) }
    if (monthStart) set(Calendar.DAY_OF_MONTH, 1)
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun netOf(state: KgTaxiUiState, r: SharedRide): Int =
    com.example.util.OwnerPayoutGatewayClient.calculateOrderSplit(r.priceSom, state.commissionAt(r.createdAtMillis)).driverNetSom

private fun doneTrips(state: KgTaxiUiState): List<SharedRide> =
    com.example.data.model.DemoExamples.rides(state.driverHistory).filter { it.status == RideStatus.COMPLETED && it.createdAtMillis > 0 }

/** Summary of today or this week with a button to share it as a message. */
@Composable
fun DriverSummaryCard(state: KgTaxiUiState) {
    val context = LocalContext.current
    var period by remember { mutableStateOf(0) } // 0 day, 1 week, 2 month
    val now = System.currentTimeMillis()
    val from = when (period) { 1 -> dayStart(now, weekStart = true); 2 -> dayStart(now, monthStart = true); else -> dayStart(now) }
    val trips = doneTrips(state).filter { it.createdAtMillis >= from }
    val gross = trips.sumOf { it.priceSom }
    val net = trips.sumOf { netOf(state, it) }
    val avg = if (trips.isEmpty()) 0 else net / trips.size
    val title = when (period) { 1 -> t("Итоги недели", "Жумалык жыйынтык"); 2 -> t("Итоги месяца", "Айлык жыйынтык"); else -> t("Итоги дня", "Күндүк жыйынтык") }
    DriverCard(modifier = Modifier.testTag("driver_summary_card")) {
        // The title has its own line: next to the three chips it was cut off on narrow phones.
        Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            DriverChoiceChip(t("День", "Күн"), period == 0, { period = 0 })
            DriverChoiceChip(t("Неделя", "Жума"), period == 1, { period = 1 })
            DriverChoiceChip(t("Месяц", "Ай"), period == 2, { period = 2 })
        }
        if (trips.isEmpty()) {
            Text(t("Пока нет выполненных поездок.", "Азырынча аткарылган сапар жок."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(
                t("${trips.size} ${tripsWordRu(trips.size)} • всего $gross сом • комиссия ${gross - net} сом", "${trips.size} сапар • жалпы $gross сом • комиссия ${gross - net} сом"),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(t("На руки: $net сом (в среднем $avg за поездку)", "Колго: $net сом (орточо $avg сапарга)"), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            OutlinedButton(
                onClick = {
                    val text = "KG Taxi • $title\n" +
                        t("Поездок: ${trips.size}\nВсего: $gross сом\nКомиссия: ${gross - net} сом\nНа руки: $net сом", "Сапар: ${trips.size}\nЖалпы: $gross сом\nКомиссия: ${gross - net} сом\nКолго: $net сом")
                    runCatching {
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("driver_summary_share")
            ) { Text(t("Поделиться итогами", "Жыйынтыкты бөлүшүү")) }
        }
    }
}

/** Best hours and best pickup places from the driver's own last 60 days. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DriverBestTimesCard(state: KgTaxiUiState) {
    val since = System.currentTimeMillis() - 60L * 24 * 3600_000
    val trips = doneTrips(state).filter { it.createdAtMillis >= since }
    DriverCard(modifier = Modifier.testTag("driver_best_card")) {
        Text(t("Где и когда выгоднее", "Кайда жана качан пайдалуураак"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        if (trips.size < 5) {
            Text(
                t("Станет видно после 5 поездок. Здесь покажем ваши лучшие часы и места посадки.", "5 сапардан кийин көрүнөт. Бул жерде эң жакшы саат жана отуруу жайлары чыгат."),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@DriverCard
        }
        val byHour = trips.groupBy { Calendar.getInstance().apply { timeInMillis = it.createdAtMillis }.get(Calendar.HOUR_OF_DAY) }
            .mapValues { (_, v) -> v.sumOf { netOf(state, it) } }
            .entries.sortedByDescending { it.value }.take(3)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            byHour.forEachIndexed { i, (h, _) ->
                // The best hour stands out.
                InsightMark(t("${h}–${(h + 1) % 24} ч", "саат ${h}–${(h + 1) % 24}"), best = i == 0)
            }
        }
        val context = LocalContext.current
        var goHour by remember { mutableStateOf(com.example.util.DriverReminders.goHour(context)) }
        val best = byHour.firstOrNull()?.key
        if (best != null) OutlinedButton(
            onClick = {
                val next = if (goHour >= 0) -1 else best
                com.example.util.DriverReminders.setGoHour(context, next)
                goHour = next
            },
            modifier = Modifier.fillMaxWidth().testTag("driver_go_reminder")
        ) {
            Icon(if (goHour >= 0) Icons.Default.NotificationsActive else Icons.Default.NotificationsNone, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            val time = com.example.util.DriverReminders.goTimeLabel(if (goHour >= 0) goHour else best)
            Text(if (goHour >= 0) t("Напомню в $time · выключить", "$time эскертем · өчүрүү") else t("Напомнить выйти в $time", "$time чыгууну эскертүү"), maxLines = 1)
        }
        val places = trips.groupBy { it.pickupAddress.substringBefore(",").trim() }
            .filterKeys { it.isNotBlank() }
            .entries.sortedByDescending { it.value.size }.take(3)
        if (places.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            places.forEach { (p, _) -> InsightMark(p) }
        }
    }
}

@Composable
private fun InsightMark(text: String, best: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (best) Color(0xFFFFD54F) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
        contentColor = if (best) Color(0xFF2C3A2F) else MaterialTheme.colorScheme.onSurface
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
    }
}

/** By how many percent [now] differs from [before]; null when there is nothing to compare with. */
internal fun monthChangePercent(now: Int, before: Int): Int? =
    if (before <= 0) null else Math.round((now - before) * 100.0 / before).toInt()

/** Kilometres of the trips: the straight line from pickup to drop-off, plus the turns of the streets. */
internal fun drivenKm(trips: List<SharedRide>): Double = trips.sumOf { r ->
    if (r.pickupLat == 0.0 || r.dropoffLat == 0.0) 0.0
    else com.example.data.model.KgGeoCatalog.haversineKm(
        com.example.data.model.GeoPoint(r.pickupLat, r.pickupLng), com.example.data.model.GeoPoint(r.dropoffLat, r.dropoffLng)
    ) * 1.3
}

internal fun fuelSom(km: Double, litresPer100: Float, pricePerLitre: Int): Int =
    Math.round(km * litresPer100 / 100.0 * pricePerLitre).toInt()

/** The month's money by itself: income after commission, petrol by the trips, and what the driver adds. */
@Composable
fun DriverExpensesCard(state: KgTaxiUiState) {
    val context = LocalContext.current
    var list by remember { mutableStateOf(DriverNotes.expenses(context)) }
    var adding by remember { mutableStateOf(false) }
    val monthFrom = dayStart(System.currentTimeMillis(), monthStart = true)
    val monthExp = list.filter { it.first >= monthFrom }
    val monthTrips = doneTrips(state).filter { it.createdAtMillis >= monthFrom }
    val net = monthTrips.sumOf { netOf(state, it) }
    var use by remember { mutableStateOf(DriverNotes.fuelUse(context)) }
    var price by remember { mutableStateOf(DriverNotes.fuelPrice(context)) }
    var fuelEdit by remember { mutableStateOf(false) }
    val km = drivenKm(monthTrips)
    // Petrol the driver wrote down replaces the estimate, so it is never counted twice.
    val petrolWritten = monthExp.any { it.second == t("Бензин", "Бензин") }
    val autoFuel = if (petrolWritten) 0 else fuelSom(km, use, price)
    val spent = monthExp.sumOf { it.third } + autoFuel
    val dayFmt = remember { java.text.SimpleDateFormat("d MMM", Locale("ru")) }
    DriverCard(modifier = Modifier.testTag("driver_expenses_card")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t("Чистыми за месяц", "Айда таза киреше"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { adding = true }, modifier = Modifier.testTag("driver_expense_add")) { Text(t("+ Расход", "+ Чыгым")) }
        }
        Text(
            "${net - spent} " + t("сом", "сом"), fontSize = 28.sp, fontWeight = FontWeight.Bold,
            color = if (net - spent >= 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("driver_month_net")
        )
        val before = doneTrips(state).let { all ->
            val start = Calendar.getInstance().apply { timeInMillis = monthFrom; add(Calendar.MONTH, -1) }.timeInMillis
            // The same number of days of last month, so the middle of a month is compared fairly.
            val end = minOf(monthFrom, start + (System.currentTimeMillis() - monthFrom))
            all.filter { it.createdAtMillis >= start && it.createdAtMillis < end }.sumOf { netOf(state, it) }
        }
        monthChangePercent(net, before)?.let { pc ->
            Text(
                if (pc >= 0) t("▲ доход на $pc% больше, чем за те же дни прошлого месяца", "▲ киреше өткөн айдын ушул күндөрүнөн $pc% көп")
                else t("▼ доход на ${-pc}% меньше, чем за те же дни прошлого месяца", "▼ киреше өткөн айдын ушул күндөрүнөн ${-pc}% аз"),
                style = MaterialTheme.typography.bodySmall, color = if (pc >= 0) Color(0xFFB8F0C8) else Color(0xFFFFB4A9),
                modifier = Modifier.testTag("driver_month_change")
            )
        }
        val written = spent - autoFuel
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                buildString {
                    append("$net")
                    if (!petrolWritten) append(t(" − бензин $autoFuel (${Math.round(km)} км)", " − бензин $autoFuel (${Math.round(km)} км)"))
                    if (written > 0) append(t(" − расходы $written", " − чыгым $written"))
                },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f)
            )
            if (!petrolWritten) IconButton(onClick = { fuelEdit = true }, modifier = Modifier.testTag("driver_fuel_edit")) {
                Icon(Icons.Default.Edit, contentDescription = t("Изменить", "Өзгөртүү"), modifier = Modifier.size(18.dp))
            }
        }
        monthExp.sortedByDescending { it.first }.take(5).forEach { (ms, cat, sum) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(dayFmt.format(java.util.Date(ms)) + " • $cat", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("$sum " + t("сом", "сом"), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { DriverNotes.removeExpense(context, ms); list = DriverNotes.expenses(context) }) { Text("✕") }
            }
        }
    }
    if (fuelEdit) {
        var useText by remember { mutableStateOf("$use") }
        var priceText by remember { mutableStateOf("$price") }
        val newUse = useText.replace(',', '.').toFloatOrNull()?.takeIf { it in 1f..50f }
        val newPrice = priceText.toIntOrNull()?.takeIf { it in 1..1000 }
        AlertDialog(
            onDismissRequest = { fuelEdit = false },
            title = { Text(t("Расход бензина", "Бензин чыгымы")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = useText, onValueChange = { useText = it.take(4) }, singleLine = true,
                        label = { Text(t("Литров на 100 км", "100 кмге литр")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.testTag("driver_fuel_use")
                    )
                    OutlinedTextField(
                        value = priceText, onValueChange = { priceText = it.filter { ch -> ch.isDigit() }.take(4) }, singleLine = true,
                        label = { Text(t("Цена литра, сом", "Бир литрдин баасы, сом")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.testTag("driver_fuel_price")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newUse != null && newPrice != null,
                    onClick = {
                        use = newUse!!
                        price = newPrice!!
                        DriverNotes.setFuel(context, use, price)
                        fuelEdit = false
                    }
                ) { Text(t("Сохранить", "Сактоо")) }
            },
            dismissButton = { TextButton(onClick = { fuelEdit = false }) { Text(t("Отмена", "Жокко чыгаруу")) } }
        )
    }
    if (adding) {
        val cats = listOf(t("Бензин", "Бензин"), t("Мойка", "Жуу"), t("Ремонт", "Оңдоо"), t("Другое", "Башка"))
        var cat by remember { mutableStateOf(cats[0]) }
        var sum by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(t("Новый расход", "Жаңы чыгым")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        cats.forEach { c -> DriverChoiceChip(c, cat == c, { cat = c }) }
                    }
                    OutlinedTextField(
                        value = sum, onValueChange = { sum = it.filter { ch -> ch.isDigit() }.take(7) },
                        label = { Text(t("Сумма, сом", "Сумма, сом")) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.testTag("driver_expense_sum")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = (sum.toIntOrNull() ?: 0) > 0,
                    onClick = { DriverNotes.addExpense(context, cat, sum.toInt()); list = DriverNotes.expenses(context); adding = false }
                ) { Text(t("Сохранить", "Сактоо")) }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text(t("Отмена", "Жокко чыгаруу")) } }
        )
    }
}

/** Oil change, technical inspection, insurance: the driver sets a date and sees how many days are left. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DriverCarRemindersCard() {
    val context = LocalContext.current
    val items = listOf("oil" to t("Замена масла", "Май алмаштыруу"), "inspection" to t("Техосмотр", "Техкөрсөтүү"), "insurance" to t("Страховка", "Камсыздандыруу"))
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) {
        com.example.util.DriverReminders.watchCarDates(context)
        com.example.util.DriverReminders.checkCarDates(context)
    }
    var editing by remember { mutableStateOf<String?>(null) }
    val shortFmt = remember { java.text.SimpleDateFormat("d.MM.yy", Locale("ru")) }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).testTag("driver_car_reminders"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (key, label) ->
            val due = remember(tick) { DriverNotes.reminder(context, key) }
            val days = if (due == 0L) null else ((due - System.currentTimeMillis()) / 86_400_000L).toInt()
            val urgent = days != null && days <= 14
            Surface(
                onClick = { editing = key },
                shape = RoundedCornerShape(14.dp),
                color = if (LocalDarkCards.current) DriverGreenDark else MaterialTheme.colorScheme.surfaceVariant,
                border = if (urgent) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.error) else null,
                modifier = Modifier.weight(1f).fillMaxHeight().testTag("driver_reminder_$key")
            ) {
                Column(Modifier.padding(horizontal = 6.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(
                        when (key) { "oil" -> Icons.Default.OilBarrel; "inspection" -> Icons.Default.FactCheck; else -> Icons.Default.Shield },
                        contentDescription = null, modifier = Modifier.size(22.dp)
                    )
                    Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text(
                        when {
                            days == null -> t("указать", "көрсөтүү")
                            days < 0 -> t("просрочено ${-days} дн.", "${-days} күн кечикти")
                            days <= 14 -> t("через $days дн.", "$days күндөн кийин")
                            else -> shortFmt.format(java.util.Date(due))
                        },
                        style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                        color = if (urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
    editing?.let { key ->
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { editing = null },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { utc ->
                        val u = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = utc }
                        val local = Calendar.getInstance().apply { clear(); set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH)) }.timeInMillis
                        DriverNotes.setReminder(context, key, local)
                        tick++
                    }
                    editing = null
                }) { Text(t("Готово", "Даяр")) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(t("Отмена", "Жокко чыгаруу")) } }
        ) { DatePicker(state = pickerState) }
    }
}
