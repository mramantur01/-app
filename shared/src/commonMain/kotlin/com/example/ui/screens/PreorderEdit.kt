package com.example.ui.screens

import com.example.util.pickTime
import com.example.util.pickDate
import com.example.util.millisOf
import com.example.util.momentOf
import com.example.util.formatDate
import com.example.util.nowMillis
import com.example.data.db.phoneContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firebase.SharedRide
import com.example.i18n.t

/** What the passenger wants instead in a waiting pre-order. */
data class PreorderChange(val priceSom: Int, val departureMillis: Long, val seats: Int?) {
    /**
     * Only a higher price (up to double) goes into the same order, and the drivers' offers stay.
     * Anything else means a new order, because the database does not allow changing it.
     */
    fun onlyRaises(r: SharedRide): Boolean =
        !r.isExpired && departureMillis == r.scheduledAtMillis && seats == r.seats && priceSom > r.priceSom && priceSom <= r.priceSom * 2
}

/** A small window: sum, time and (between towns) seats. */
@Composable
fun PreorderEditDialog(r: SharedRide, onSave: (PreorderChange) -> Unit, onDismiss: () -> Unit) {
    val context = phoneContext()
    val intercity = r.serviceType == "INTERCITY"
    val now = nowMillis()
    var price by remember { mutableStateOf(r.priceSom) }
    var seats by remember { mutableStateOf(r.seats) }
    // A time that has passed is replaced by the next full hour, one hour from now.
    var departure by remember {
        mutableStateOf(r.scheduledAtMillis?.takeIf { it > now } ?: momentOf(now + 2 * 60 * 60_000L).run { millisOf(year, month, day, hour) })
    }
    val change = PreorderChange(price, departure, seats)
    val days = if (intercity) 14 else 30
    val problem = when {
        departure <= now -> t("Это время уже прошло", "Бул убакыт өтүп кеткен")
        departure >= now + days * 24L * 60 * 60_000L -> t("Можно не дальше чем на $days дней вперёд", "$days күндөн ары эмес убакытты тандаңыз")
        else -> null
    }
    fun pickDate() = context.pickDate(departure) { departure = it }
    fun pickTime() = context.pickTime(departure) { departure = it }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Изменить заказ", "Буйрутманы өзгөртүү")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${r.city} → ${r.dropoffAddress}", fontWeight = FontWeight.Bold)
                Counter(t("Сумма, сом", "Сумма, сом"), "$price", "preorder_price", less = { price = maxOf(50, price - 100) }, more = { price = minOf(100000, price + 100) })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = ::pickDate, modifier = Modifier.weight(1f).testTag("preorder_date")) { Text(formatDate(departure, "EE, d MMM")) }
                    OutlinedButton(onClick = ::pickTime, modifier = Modifier.weight(1f).testTag("preorder_time")) { Text(formatDate(departure, "HH:mm")) }
                }
                if (intercity) Counter(t("Мест", "Орун"), "${seats ?: 1}", "preorder_seats", less = { seats = maxOf(1, (seats ?: 1) - 1) }, more = { seats = minOf(7, (seats ?: 1) + 1) })
                val note = problem ?: if (change.onlyRaises(r) || change == PreorderChange(r.priceSom, r.scheduledAtMillis ?: 0L, r.seats)) null
                else t("Заказ отправится водителям заново, предложения придут снова.", "Буйрутма айдоочуларга кайра жөнөтүлөт, сунуштар кайра келет.")
                if (note != null) Text(note, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                enabled = problem == null && change != PreorderChange(r.priceSom, r.scheduledAtMillis ?: 0L, r.seats),
                onClick = { onSave(change) }, modifier = Modifier.testTag("preorder_save")
            ) { Text(t("Сохранить", "Сактоо")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Закрыть", "Жабуу")) } }
    )
}

@Composable
private fun Counter(label: String, value: String, tag: String, less: () -> Unit, more: () -> Unit) {
    Row(Modifier.fillMaxWidth().testTag(tag), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        OutlinedButton(onClick = less) { Text("−") }
        Spacer(Modifier.width(10.dp))
        Text(value, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(10.dp))
        OutlinedButton(onClick = more) { Text("+") }
    }
}
