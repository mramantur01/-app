package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.firebase.RideStatus
import com.example.data.firebase.SharedRide
import com.example.i18n.t
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Every recorded moment of the trip, with date and seconds. */
fun rideTimes(ride: SharedRide): List<Pair<String, String>> {
    val format = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.US)
    val steps = listOf(
        t("Заказ создан", "Буйрутма берилди") to ride.createdAtMillis.takeIf { it > 0 },
        t("На время", "Белгиленген убакыт") to ride.scheduledAtMillis,
        t("Водитель принял", "Айдоочу алды") to ride.acceptedAtMillis,
        t("Водитель на месте", "Айдоочу келди") to ride.arrivedAtMillis,
        t("Поехали", "Жолго чыкты") to ride.startedAtMillis,
        t("Завершён", "Аяктады") to ride.completedAtMillis,
        t("Отменён", "Жокко чыгарылды") to ride.cancelledAtMillis
    )
    val lines = steps.mapNotNull { (name, at) -> at?.let { name to format.format(Date(it)) } }
    val from = ride.startedAtMillis
    val to = ride.completedAtMillis
    if (from == null || to == null || to < from) return lines
    val seconds = (to - from) / 1000
    return lines + (t("В пути", "Жолдо") to t("${seconds / 60} мин ${seconds % 60} сек", "${seconds / 60} мүн ${seconds % 60} сек"))
}

/** One trip as the passenger sees it. [onRepeat] and [onComplain] are null for a sample ride. */
@Composable
fun PassengerRideDetails(ride: SharedRide, onRepeat: (() -> Unit)?, onComplain: (() -> Unit)?, marks: (@Composable () -> Unit)? = null, onReverse: (() -> Unit)? = null, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val demo = com.example.data.model.DemoExamples.isDemo(ride.id)
    val times = remember(ride) { rideTimes(ride) }
    val status = when (ride.status) {
        RideStatus.COMPLETED -> t("выполнен", "аткарылды")
        RideStatus.CANCELLED -> t("отменён", "жокко чыгарылды")
        RideStatus.BOOKED -> t("предзаказ принят", "алдын ала буйрутма кабыл алынды")
        RideStatus.SEARCHING -> t("ищем водителя", "айдоочу изделүүдө")
        else -> t("в пути", "жолдо")
    }
    val finished = ride.status == RideStatus.COMPLETED || ride.status == RideStatus.CANCELLED

    @Composable
    fun line(label: String, value: String) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(t("Детали поездки", "Сапардын чоо-жайы")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).testTag("passenger_ride_details"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(status.replaceFirstChar { it.uppercase() } + " · ${ride.city}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("○ ${ride.pickupAddress}")
                ride.stopAddress?.takeIf { it.isNotBlank() }?.let { Text("◦ $it") }
                Text("● ${ride.dropoffAddress}")
                ride.seats?.let { line(t("Мест", "Орун"), "$it") }
                HorizontalDivider()
                times.forEach { (name, value) -> line(name, value) }
                ride.cancelReason?.takeIf { it.isNotBlank() }?.let { line(t("Причина отмены", "Жокко чыгаруу себеби"), it) }
                HorizontalDivider()
                ride.driverName?.takeIf { it.isNotBlank() }?.let { name ->
                    Text(name + (ride.driverRatingAvg?.let { " · ★ %.1f".format(Locale.US, it) } ?: ""), fontWeight = FontWeight.Bold)
                    val car = listOfNotNull(ride.driverCar, ride.driverPlate).filter { it.isNotBlank() }.joinToString(" · ")
                    if (car.isNotBlank()) Text(car, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ride.tariffName?.takeIf { it.isNotBlank() }?.let { line(t("Тариф", "Тариф"), it) }
                line(
                    t("Оплата", "Төлөм"),
                    when (ride.paymentMethod) {
                        "CARD" -> t("Картой в приложении", "Тиркемеде карта менен")
                        "TRANSFER" -> t("Картой водителю", "Айдоочуга карта менен")
                        else -> t("Наличными или переводом", "Накталай же которуу")
                    }
                )
                ride.driverRating?.let { line(t("Ваша оценка", "Сиздин баа"), "★".repeat(it) + "☆".repeat((5 - it).coerceAtLeast(0))) }
                if (ride.waitingFeeSom > 0) line(t("В том числе ожидание", "Анын ичинде күтүү"), "${ride.waitingFeeSom} ${t("сом", "сом")}")
                if (ride.tipSom > 0) line(t("Чаевые", "Чайпул"), "${ride.tipSom} ${t("сом", "сом")}")
                line(t("Номер заказа", "Буйрутма номери"), ride.id.take(8))
                Row(Modifier.fillMaxWidth()) {
                    Text(t("Итого", "Жалпы"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text("${ride.priceSom} ${t("сом", "сом")}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                }
                marks?.invoke()
                if (demo) {
                    Text(
                        t("Это пример. У настоящих поездок здесь будут кнопки «Повторить», «Обратный маршрут», «Чек» и «Забыл вещь».", "Бул мисал. Чыныгы сапарларда бул жерде «Кайталоо», «Тескери маршрут», «Чек» жана «Буюм унутуп калдым» баскычтары болот."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    onRepeat?.let {
                        androidx.compose.material3.Button(
                            onClick = { onClose(); it() },
                            modifier = Modifier.fillMaxWidth().testTag("ride_repeat")
                        ) { Text(t("Повторить поездку", "Сапарды кайталоо")) }
                    }
                    onReverse?.let {
                        androidx.compose.material3.OutlinedButton(
                            onClick = { onClose(); it() },
                            modifier = Modifier.fillMaxWidth().testTag("ride_reverse")
                        ) { Text(t("Обратный маршрут", "Тескери маршрут")) }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        if (ride.status == RideStatus.COMPLETED) {
                            androidx.compose.material3.OutlinedButton(
                                onClick = {
                                    val text = buildString {
                                        appendLine("KG Taxi · " + t("чек", "чек"))
                                        appendLine(ride.pickupAddress + " → " + ride.dropoffAddress)
                                        times.firstOrNull { it.first == t("Завершён", "Аяктады") }?.let { appendLine(it.second) }
                                        ride.driverName?.takeIf { it.isNotBlank() }?.let { appendLine(it + (ride.driverCar?.let { c -> " · $c" } ?: "") + (ride.driverPlate?.let { p -> " · $p" } ?: "")) }
                                        appendLine(t("Итого: ", "Жалпы: ") + ride.priceSom + " " + t("сом", "сом"))
                                        append(t("Заказ № ", "Буйрутма № ") + ride.id.take(8))
                                    }
                                    runCatching {
                                        context.startActivity(android.content.Intent.createChooser(
                                            android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text), null))
                                    }
                                },
                                modifier = Modifier.weight(1f).testTag("ride_receipt")
                            ) { Text(t("Чек", "Чек")) }
                        }
                        if (finished) onComplain?.let {
                            androidx.compose.material3.OutlinedButton(
                                onClick = { onClose(); it() },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.weight(1f).testTag("ride_problem")
                            ) { Text(if (ride.status == RideStatus.COMPLETED) t("Забыл вещь / проблема", "Буюм / көйгөй") else t("Пожаловаться", "Арыздануу"), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(t("Закрыть", "Жабуу")) } }
    )
}
