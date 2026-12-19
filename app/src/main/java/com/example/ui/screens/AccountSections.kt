package com.example.ui.screens

import com.example.i18n.t
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.firebase.RideStatus
import com.example.data.firebase.SharedRide
import com.example.ui.KgTaxiUiState
import com.example.ui.KgTaxiViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Profile: "Мои поездки" (real orders) with repeat and complaint, support message, delete account. */
@Composable
fun AccountExtrasSection(state: KgTaxiUiState, viewModel: KgTaxiViewModel, onClose: () -> Unit) {
    var supportRide by remember { mutableStateOf<SharedRide?>(null) }
    var showSupport by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var showAll by remember { mutableStateOf(false) }
    var openRide by remember { mutableStateOf<SharedRide?>(null) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().testTag("my_rides_section")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t("Мои поездки", "Менин сапарларым"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            val rides = com.example.data.model.DemoExamples.rides(state.passengerRides)
            if (rides.isEmpty()) {
                Text(t("Здесь появятся ваши заказы.", "Буйрутмаларыңыз ушул жерде чыгат."), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            (if (showAll) rides else rides.take(5)).forEach { r ->
                val real = !com.example.data.model.DemoExamples.isDemo(r.id)
                val repeat = { viewModel.repeatRide(r); onClose() }
                val complain = { supportRide = r; showSupport = true }
                RideRow(ride = r, onRepeat = repeat, onComplain = complain, onOpen = { openRide = r })
                if (openRide?.id == r.id) PassengerRideDetails(r, repeat.takeIf { real }, complain.takeIf { real }, marks = r.driverId?.takeIf { real && r.status == com.example.data.firebase.RideStatus.COMPLETED }?.let { id ->
                    { com.example.ui.components.DriverMarkChips(id, r.driverName.orEmpty(), state.favoriteDrivers, state.blockedDrivers, viewModel::toggleFavoriteDriver, viewModel::toggleBlockedDriver) }
                }, onReverse = ({ viewModel.repeatRideReversed(r); onClose() }).takeIf { real }) { openRide = null }
            }
            if (rides.size > 5 && !showAll) {
                TextButton(onClick = { showAll = true }) { Text(t("Показать все (${rides.size})", "Баарын көрсөтүү (${rides.size})")) }
            }
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { supportRide = null; showSupport = true },
            modifier = Modifier.weight(1f).testTag("support_button")
        ) {
            Icon(Icons.Default.SupportAgent, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(t("Поддержка", "Колдоо"))
        }
        OutlinedButton(
            onClick = { showDelete = true },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFC62828)),
            modifier = Modifier.weight(1f).testTag("delete_account_button")
        ) {
            Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(t("Удалить аккаунт", "Аккаунтту өчүрүү"), maxLines = 1)
        }
    }

    if (showSupport) {
        SupportDialog(
            ride = supportRide,
            sending = state.supportSending,
            onSend = { text -> viewModel.sendSupportMessage(text, supportRide?.id); showSupport = false },
            onDismiss = { showSupport = false }
        )
    }
    if (showDelete) DeleteAccountDialog(state, viewModel) { showDelete = false }
}

/** "Удалить аккаунт навсегда?" — used by both apps. */
@Composable
internal fun DeleteAccountDialog(state: KgTaxiUiState, viewModel: KgTaxiViewModel, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = { if (!state.accountDeleting) onDismiss() },
        icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFC62828)) },
        title = { Text(t("Удалить аккаунт навсегда?", "Аккаунтту биротоло өчүрөсүзбү?")) },
        text = {
            Text(
                t("Удалим профиль, телефон, адреса, регистрацию, фото документов и заявку водителя. ", "Профилди, телефонду, даректерди, каттоону, документтердин сүрөттөрүн жана айдоочунун арызын өчүрөбүз.") +
                    t("Это нельзя отменить. Записи о выполненных поездках остаются у второй стороны поездки.", "Муну кайтаруу мүмкүн эмес. Аткарылган сапарлар тууралуу жазуулар сапардын экинчи тарабында калат.")
            )
        },
        confirmButton = {
            Button(
                onClick = { viewModel.deleteAccount() },
                enabled = !state.accountDeleting,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                modifier = Modifier.testTag("confirm_delete_account")
            ) { Text(if (state.accountDeleting) t("Удаляем…", "Өчүрүлүүдө…") else t("Удалить", "Өчүрүү")) }
        },
        dismissButton = {
            TextButton(onClick = { onDismiss() }, enabled = !state.accountDeleting) { Text(t("Отмена", "Жокко чыгаруу")) }
        }
    )
}

private fun statusText(s: String, expired: Boolean = false) = when (s) {
    RideStatus.COMPLETED -> t("Выполнен", "Аткарылды")
    RideStatus.CANCELLED -> t("Отменён", "Жокко чыгарылды")
    RideStatus.BOOKED -> t("Предзаказ принят", "Алдын ала буйрутма кабыл алынды")
    RideStatus.SEARCHING -> if (expired) t("Время прошло", "Убакыты өттү") else t("Ищем водителя", "Айдоочу изделүүдө")
    else -> t("В пути", "Жолдо")
}

@Composable
private fun RideRow(ride: SharedRide, onRepeat: () -> Unit, onComplain: () -> Unit, onOpen: () -> Unit) {
    val date = remember(ride.createdAtMillis) {
        if (ride.createdAtMillis > 0) SimpleDateFormat("dd.MM HH:mm", Locale.US).format(Date(ride.createdAtMillis)) else ""
    }
    Surface(onClick = onOpen, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(date, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text("${ride.priceSom} ${t("сом", "сом")}", fontWeight = FontWeight.Bold)
            }
            Text(
                "${ride.pickupAddress} → ${ride.dropoffAddress}",
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                listOfNotNull(statusText(ride.status, ride.isExpired), ride.driverName?.takeIf { it.isNotBlank() }, ride.driverCar?.takeIf { it.isNotBlank() })
                    .joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = if (ride.status == RideStatus.CANCELLED) Color(0xFFC62828) else MaterialTheme.colorScheme.primary
            )
            if (!com.example.data.model.DemoExamples.isDemo(ride.id)) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onRepeat, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(t("Повторить", "Кайталоо"))
                }
                if (ride.status == RideStatus.COMPLETED || ride.status == RideStatus.CANCELLED) {
                    TextButton(onClick = onComplain, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Default.ReportProblem, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(t("Пожаловаться", "Даттануу"))
                    }
                }
            }
        }
    }
}

@Composable
private fun SupportDialog(ride: SharedRide?, sending: Boolean, onSend: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (ride != null) t("Жалоба на поездку", "Сапарга даттануу") else t("Написать в поддержку", "Колдоого жазуу")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (ride != null) {
                    Text("${ride.pickupAddress} → ${ride.dropoffAddress}", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(1000) },
                    label = { Text(t("Опишите, что случилось", "Эмне болгонун жазыңыз")) },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("support_text")
                )
                Text(
                    t("Ответим в ближайшее время. Если опасно — звоните 112.", "Жакын арада жооп беребиз. Коркунучтуу болсо — 112ге чалыңыз."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSend(text) }, enabled = text.isNotBlank() && !sending, modifier = Modifier.testTag("support_send")) {
                Text(t("Отправить", "Жөнөтүү"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Отмена", "Жокко чыгаруу")) } }
    )
}
