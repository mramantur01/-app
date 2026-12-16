package com.example.ui.components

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
        DriverCaption(t("Лучшие часы", "Эң жакшы сааттар"))
        byHour.forEach { (h, sum) ->
            Text(String.format(Locale.US, "%02d:00–%02d:00", h, (h + 1) % 24) + " • $sum " + t("сом за 60 дней", "сом 60 күндө"), style = MaterialTheme.typography.bodyMedium)
        }
        val places = trips.groupBy { it.pickupAddress.substringBefore(",").trim() }
            .filterKeys { it.isNotBlank() }
            .entries.sortedByDescending { it.value.size }.take(3)
        if (places.isNotEmpty()) {
            DriverCaption(t("Где чаще садятся пассажиры", "Жүргүнчүлөр көп отурган жерлер"))
            places.forEach { (p, v) -> Text("$p • ${v.size} " + t(tripsWordRu(v.size), "сапар"), style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

/** Fuel, wash, repair: quick notes and the net income of the month after expenses. */
@Composable
fun DriverExpensesCard(state: KgTaxiUiState) {
    val context = LocalContext.current
    var list by remember { mutableStateOf(DriverNotes.expenses(context)) }
    var adding by remember { mutableStateOf(false) }
    val monthFrom = dayStart(System.currentTimeMillis(), monthStart = true)
    val monthExp = list.filter { it.first >= monthFrom }
    val spent = monthExp.sumOf { it.third }
    val net = doneTrips(state).filter { it.createdAtMillis >= monthFrom }.sumOf { netOf(state, it) }
    val dayFmt = remember { java.text.SimpleDateFormat("d MMM", Locale("ru")) }
    DriverCard(modifier = Modifier.testTag("driver_expenses_card")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t("Расходы за месяц", "Айлык чыгымдар"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { adding = true }, modifier = Modifier.testTag("driver_expense_add")) { Text(t("+ Записать", "+ Жазуу")) }
        }
        Text(
            t("На руки $net − расходы $spent = ${net - spent} сом", "Колго $net − чыгым $spent = ${net - spent} сом"),
            fontWeight = FontWeight.Bold, color = if (net - spent >= 0) driverAccent() else MaterialTheme.colorScheme.error
        )
        monthExp.sortedByDescending { it.first }.take(5).forEach { (ms, cat, sum) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(dayFmt.format(java.util.Date(ms)) + " • $cat", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("$sum " + t("сом", "сом"), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { DriverNotes.removeExpense(context, ms); list = DriverNotes.expenses(context) }) { Text("✕") }
            }
        }
        if (monthExp.isEmpty()) Text(t("Запишите бензин, мойку, ремонт — увидите чистый доход.", "Күйүүчү май, жуу, оңдоону жазыңыз — таза киреше көрүнөт."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    var editing by remember { mutableStateOf<String?>(null) }
    val fmt = remember { java.text.SimpleDateFormat("d MMMM yyyy", Locale("ru")) }
    DriverCard(modifier = Modifier.testTag("driver_car_reminders")) {
        Text(t("Напоминания по машине", "Унаа боюнча эскертмелер"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        items.forEach { (key, label) ->
            val due = remember(tick) { DriverNotes.reminder(context, key) }
            val days = if (due == 0L) null else ((due - System.currentTimeMillis()) / 86_400_000L).toInt()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(label, fontWeight = FontWeight.SemiBold)
                    Text(
                        when {
                            days == null -> t("Дата не указана", "Күнү көрсөтүлгөн эмес")
                            days < 0 -> t("Просрочено на ${-days} дн. • ${fmt.format(java.util.Date(due))}", "${-days} күнгө кечикти • ${fmt.format(java.util.Date(due))}")
                            days <= 14 -> t("Через $days дн. • ${fmt.format(java.util.Date(due))}", "$days күндөн кийин • ${fmt.format(java.util.Date(due))}")
                            else -> fmt.format(java.util.Date(due)) + " • " + t("через $days дн.", "$days күндөн кийин")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (days != null && days <= 14) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = { editing = key }, modifier = Modifier.testTag("driver_reminder_$key")) { Text(if (due == 0L) t("Указать", "Көрсөтүү") else t("Изменить", "Өзгөртүү")) }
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
