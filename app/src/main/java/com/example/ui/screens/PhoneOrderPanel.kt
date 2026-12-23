package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.firebase.RideStatus
import com.example.data.firebase.SharedRide
import com.example.data.model.KgGeoCatalog
import com.example.data.model.KgPlace
import com.example.i18n.t
import com.example.ui.KgTaxiUiState
import kotlinx.coroutines.delay

/** What the dispatcher screen needs to take orders by phone. */
class PhoneOrderActions(
    val search: suspend (String, String) -> List<KgPlace>,
    val create: (name: String, phone: String, city: String, from: KgPlace, to: KgPlace, priceSom: Int, note: String, onDone: (Boolean) -> Unit) -> Unit,
    val cancel: (String) -> Unit
)

private fun statusText(ride: SharedRide): String = when (ride.status) {
    RideStatus.SEARCHING -> t("Ищем водителя", "Айдоочу изделүүдө")
    RideStatus.ASSIGNED -> t("Едет: ${ride.driverName.orEmpty()} ${ride.driverPlate.orEmpty()}", "Келатат: ${ride.driverName.orEmpty()} ${ride.driverPlate.orEmpty()}")
    RideStatus.ARRIVED -> t("На месте: ${ride.driverName.orEmpty()} ${ride.driverPlate.orEmpty()}", "Келди: ${ride.driverName.orEmpty()} ${ride.driverPlate.orEmpty()}")
    RideStatus.IN_PROGRESS -> t("В пути", "Жолдо")
    RideStatus.COMPLETED -> t("Выполнен", "Аткарылды")
    else -> t("Отменён", "Жокко чыкты")
}

@Composable
fun PhoneOrderPanel(state: KgTaxiUiState, actions: PhoneOrderActions) {
    var open by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = { open = true },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("phone_order_open")
        ) {
            Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(t("Принять заказ по звонку", "Чалуу боюнча буйрутма алуу"), fontWeight = FontWeight.Bold)
        }
        val recent = state.phoneOrders.sortedByDescending { it.createdAtMillis }.take(8)
        recent.forEach { ride ->
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${ride.passengerName} · ${ride.priceSom} сом", fontWeight = FontWeight.Bold)
                        Text("${ride.pickupAddress} → ${ride.dropoffAddress}", style = MaterialTheme.typography.bodySmall)
                        val pin = ride.comment?.substringAfterLast("PIN ", "")?.take(4).orEmpty()
                        Text(
                            statusText(ride) + if (pin.isNotBlank() && ride.status != RideStatus.COMPLETED && ride.status != RideStatus.CANCELLED) " · PIN $pin" else "",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (ride.status == RideStatus.SEARCHING || ride.status == RideStatus.ASSIGNED || ride.status == RideStatus.ARRIVED) {
                        TextButton(onClick = { actions.cancel(ride.id) }) { Text(t("Отменить", "Жокко чыгаруу")) }
                    }
                }
            }
        }
    }
    if (open) PhoneOrderDialog(state.selectedCity.name, actions) { open = false }
}

@Composable
private fun PhoneOrderDialog(startCity: String, actions: PhoneOrderActions, onClose: () -> Unit) {
    var city by remember { mutableStateOf(startCity) }
    var phone by remember { mutableStateOf("+996") }
    var name by remember { mutableStateOf("") }
    var from by remember { mutableStateOf<KgPlace?>(null) }
    var to by remember { mutableStateOf<KgPlace?>(null) }
    var price by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }

    // Suggested price from the economy tariff; the dispatcher can change it.
    LaunchedEffect(from, to) {
        val a = from ?: return@LaunchedEffect
        val b = to ?: return@LaunchedEffect
        val tariff = KgGeoCatalog.taxiTariffs.first { it.id == "econom" }
        val km = KgGeoCatalog.haversineKm(a.point, b.point) * 1.3
        price = (((tariff.baseSom + tariff.perKmSom * km) / 10).toInt() * 10).toString()
    }
    val priceSom = price.toIntOrNull() ?: 0
    val ready = !sending && phone.count { it.isDigit() } >= 9 && from != null && to != null && priceSom in 50..100_000

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(t("Заказ по звонку", "Чалуу боюнча буйрутма")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    KgGeoCatalog.cities.forEach { c ->
                        FilterChip(selected = city == c.name, onClick = { city = c.name; from = null; to = null }, label = { Text(c.name) })
                    }
                }
                OutlinedTextField(
                    value = phone, onValueChange = { phone = it.take(20) }, singleLine = true,
                    label = { Text(t("Телефон клиента", "Кардардын телефону")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth().testTag("phone_order_phone")
                )
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(60) }, singleLine = true,
                    label = { Text(t("Имя клиента", "Кардардын аты")) }, modifier = Modifier.fillMaxWidth()
                )
                AddressField(t("Откуда забрать", "Кайдан алуу"), city, from, actions.search, "phone_order_from") { from = it }
                AddressField(t("Куда ехать", "Кайда баруу"), city, to, actions.search, "phone_order_to") { to = it }
                OutlinedTextField(
                    value = price, onValueChange = { v -> price = v.filter { it.isDigit() }.take(6) }, singleLine = true,
                    label = { Text(t("Цена, сом", "Баасы, сом")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("phone_order_price")
                )
                OutlinedTextField(
                    value = note, onValueChange = { note = it.take(200) },
                    label = { Text(t("Комментарий водителю", "Айдоочуга комментарий")) }, modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = ready,
                onClick = {
                    sending = true
                    actions.create(name, phone, city, from!!, to!!, priceSom, note) { ok -> sending = false; if (ok) onClose() }
                },
                modifier = Modifier.testTag("phone_order_send")
            ) { Text(t("Отправить водителям", "Айдоочуларга жөнөтүү")) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(t("Закрыть", "Жабуу")) } }
    )
}

/** Type a few letters, pick the address from the list. */
@Composable
private fun AddressField(
    label: String,
    city: String,
    chosen: KgPlace?,
    search: suspend (String, String) -> List<KgPlace>,
    tag: String,
    onChoose: (KgPlace?) -> Unit
) {
    var text by remember(city) { mutableStateOf("") }
    var found by remember(city) { mutableStateOf<List<KgPlace>>(emptyList()) }
    LaunchedEffect(text, city, chosen) {
        if (chosen != null || text.trim().length < 3) { found = emptyList(); return@LaunchedEffect }
        delay(500)
        found = search(text.trim(), city).take(4)
    }
    Column {
        OutlinedTextField(
            value = chosen?.name ?: text,
            onValueChange = { text = it.take(120); if (chosen != null) onChoose(null) },
            singleLine = true,
            label = { Text(label) },
            modifier = Modifier.fillMaxWidth().testTag(tag)
        )
        found.forEach { place ->
            TextButton(onClick = { text = place.name; onChoose(place) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth()) {
                    Text(place.name)
                    Text(place.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
