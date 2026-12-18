package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.firebase.IntercityRepository
import com.example.data.firebase.IntercityTrip
import com.example.data.firebase.TripMessage
import com.example.data.firebase.hidesPhone
import com.example.i18n.t
import kotlinx.coroutines.launch

/** The talk before the booking: texts only, no phone numbers (they open after the booking). */
@Composable
internal fun TripChatContent(
    messages: List<TripMessage>, iAmDriver: Boolean, input: String, onInput: (String) -> Unit,
    onSend: () -> Unit, error: String?
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            t("Номера телефонов писать нельзя. Телефоны откроются после брони.", "Телефон номерин жазууга болбойт. Телефондор брондогондон кийин ачылат."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val list = rememberLazyListState()
        LaunchedEffect(messages.size) { if (messages.isNotEmpty()) list.animateScrollToItem(messages.size - 1) }
        LazyColumn(state = list, modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 300.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (messages.isEmpty()) item {
                Text(t("Напишите первым: спросите про багаж, остановки, время.", "Биринчи жазыңыз: жүк, токтоочу жайлар, убакыт жөнүндө сураңыз."), style = MaterialTheme.typography.bodyMedium)
            }
            items(messages, key = { it.id }) { m ->
                val mine = m.fromDriver == iAmDriver
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (mine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.widthIn(max = 240.dp)
                    ) { Text(m.text, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) }
                }
            }
        }
        if (error != null) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = input, onValueChange = onInput, placeholder = { Text(t("Сообщение", "Билдирүү")) },
                maxLines = 3, modifier = Modifier.weight(1f).testTag("trip_chat_input")
            )
            FilledIconButton(onClick = onSend, enabled = input.isNotBlank(), modifier = Modifier.testTag("trip_chat_send")) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = t("Отправить", "Жөнөтүү"))
            }
        }
    }
}

/** A window with the talk of [passengerId] and the driver of [trip]. */
@Composable
internal fun TripChatDialog(
    trip: IntercityTrip, passengerId: String, passengerName: String, iAmDriver: Boolean,
    repo: IntercityRepository, onDismiss: () -> Unit
) {
    val messages by remember(trip.id, passengerId) { repo.observeChat(trip.id, passengerId) }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (iAmDriver) passengerName.ifBlank { t("Пассажир", "Жүргүнчү") } else "${trip.driverName} • ${trip.driverCar}".trim()) },
        text = {
            TripChatContent(
                messages, iAmDriver, input, onInput = { input = it; error = null },
                onSend = {
                    val text = input.trim()
                    if (hidesPhone(text)) {
                        error = t("Номер телефона писать нельзя. Он откроется после брони.", "Телефон номерин жазууга болбойт. Ал брондогондон кийин ачылат.")
                    } else scope.launch {
                        repo.sendChat(trip.id, passengerId, passengerName, text, iAmDriver)
                            .onSuccess { input = "" }
                            .onFailure { error = t("Не отправилось: ${it.message}", "Жөнөтүлгөн жок: ${it.message}") }
                    }
                },
                error = error
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(t("Закрыть", "Жабуу")) } }
    )
}
