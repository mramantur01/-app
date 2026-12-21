package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.firebase.HelpAnswer
import com.example.data.firebase.HelpCall
import com.example.data.firebase.HelpCallRepository
import com.example.data.firebase.HelpReason
import com.example.data.model.GeoPoint
import com.example.data.model.KgGeoCatalog
import com.example.i18n.Lang
import com.example.i18n.t
import com.example.ui.theme.UberRed
import com.example.util.EmergencyHelper
import com.example.util.SoundAndNotificationManager
import kotlinx.coroutines.launch

private const val HELP_RADIUS_KM = 3.0
private const val HELP_FRESH_MS = 30 * 60 * 1000L

private fun HelpReason.label() = if (Lang.kg) kg else ru

/** SOS of a driver: the services, then a call for the drivers near by with a reason, then who is coming. */
@Composable
fun DriverSosDialog(me: GeoPoint?, name: String, car: String, plate: String, city: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { HelpCallRepository(context) }
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf("main") }
    var callId by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var answers by remember { mutableStateOf<List<HelpAnswer>>(emptyList()) }
    LaunchedEffect(callId) { callId?.let { id -> repo.answers(id).collect { answers = it } } }
    val coming = answers.filter { it.coming }

    fun send(reason: HelpReason) {
        val p = me
        if (p == null) { error = t("Не знаем, где вы. Включите геолокацию.", "Кайда экениңиз белгисиз. Геолокацияны күйгүзүңүз."); return }
        error = null
        scope.launch {
            repo.create(reason, note, p.lat, p.lng, city, name, car, plate, "").onSuccess { callId = it; step = "sent" }
                .onFailure { error = t("Не удалось отправить. Проверьте интернет.", "Жөнөтүлгөн жок. Интернетти текшериңиз.") }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (step == "reasons") t("Что случилось?", "Эмне болду?") else t("SOS отправлен", "SOS жөнөтүлдү")) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (step) {
                    "reasons" -> {
                        Text(t("Выберите причину: водители рядом (до 3 км) получат вызов.", "Себебин тандаңыз: жакын айдоочулар (3 км чейин) чакырык алат."), style = MaterialTheme.typography.bodyMedium)
                        HelpReason.entries.forEach { r ->
                            OutlinedButton(onClick = { send(r) }, modifier = Modifier.fillMaxWidth().testTag("help_reason_${r.key}")) { Text(r.label()) }
                        }
                        OutlinedTextField(note, { note = it.take(120) }, label = { Text(t("Что нужно (по желанию), например: нужен трос", "Эмне керек (каалоо боюнча), мисалы: трос керек")) }, modifier = Modifier.fillMaxWidth())
                        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                    "sent" -> {
                        Text(
                            if (coming.isEmpty()) t("Вызов отправлен водителям рядом. Ждём ответов.", "Чакырык жакын айдоочуларга жөнөтүлдү. Жооп күтөбүз.")
                            else t("Едут на помощь: ${coming.size}. Ближайший ${"%.1f".format(coming.minOf { it.km })} км.", "Жардамга баратат: ${coming.size}. Эң жакыны ${"%.1f".format(coming.minOf { it.km })} км."),
                            style = MaterialTheme.typography.bodyLarge, color = if (coming.isEmpty()) MaterialTheme.colorScheme.onSurface else com.example.ui.theme.UberGreen
                        )
                        coming.sortedBy { it.km }.forEach { a -> Text("• ${a.name}, ${a.car} — ${"%.1f".format(a.km)} ${t("км", "км")}") }
                        ServiceButtons()
                        OutlinedButton(
                            onClick = { callId?.let { id -> scope.launch { repo.finish(id) } }; onDismiss() },
                            modifier = Modifier.fillMaxWidth().testTag("help_cancel")
                        ) { Text(t("Отмена: у меня всё хорошо", "Жокко чыгаруу: баары жайында")) }
                    }
                    else -> {
                        Text(t("Сообщили таксопарку и диспетчеру. Можно позвать водителей рядом или позвонить в службы.", "Таксопаркка жана диспетчерге билдирдик. Жакын айдоочуларды чакырсаңыз же кызматтарга чалсаңыз болот."), style = MaterialTheme.typography.bodyMedium)
                        Button(
                            onClick = { step = "reasons" },
                            colors = ButtonDefaults.buttonColors(containerColor = UberRed, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth().testTag("help_call_button")
                        ) { Text(t("Позвать водителей рядом", "Жакын айдоочуларды чакыруу")) }
                        ServiceButtons()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(t("Закрыть", "Жабуу")) } },
        dismissButton = if (step == "reasons") ({ TextButton(onClick = { step = "main" }) { Text(t("Назад", "Артка")) } }) else null
    )
}

@Composable
private fun ServiceButtons() {
    val context = LocalContext.current
    Button(
        onClick = { EmergencyHelper.openDialer(context, "112") },
        colors = ButtonDefaults.buttonColors(containerColor = UberRed, contentColor = Color.White),
        modifier = Modifier.fillMaxWidth().testTag("sos_call_112")
    ) { Text(t("112 — единый номер спасения", "112 — бирдиктүү куткаруу номери")) }
    OutlinedButton(onClick = { EmergencyHelper.openDialer(context, "102") }, modifier = Modifier.fillMaxWidth()) { Text(t("102 — милиция (полиция)", "102 — милиция (полиция)")) }
    OutlinedButton(onClick = { EmergencyHelper.openDialer(context, "103") }, modifier = Modifier.fillMaxWidth()) { Text(t("103 — скорая помощь", "103 — тез жардам")) }
    OutlinedButton(onClick = { EmergencyHelper.openDialer(context, "101") }, modifier = Modifier.fillMaxWidth()) { Text(t("101 — пожарные", "101 — өрт өчүрүүчүлөр")) }
}

/** On the screen of a driver on the line: a call for help from a car within 3 km, with "I am coming" and "I cannot". */
@Composable
fun DriverHelpWatcher(online: Boolean, me: GeoPoint?, name: String, car: String) {
    if (!online) return
    val context = LocalContext.current
    val repo = remember { HelpCallRepository(context) }
    val scope = rememberCoroutineScope()
    var calls by remember { mutableStateOf<List<HelpCall>>(emptyList()) }
    var seen by remember { mutableStateOf(setOf<String>()) }
    LaunchedEffect(Unit) { repo.openCalls().collect { calls = it } }
    val now = System.currentTimeMillis()
    val mine = repo.uid
    val call = calls.firstOrNull { c ->
        c.driverId != mine && c.id !in seen && now - c.createdAtMillis <= HELP_FRESH_MS && me != null &&
            KgGeoCatalog.straightKm(me, GeoPoint(c.lat, c.lng)) <= HELP_RADIUS_KM
    } ?: return
    val km = me?.let { KgGeoCatalog.straightKm(it, GeoPoint(call.lat, call.lng)) } ?: 0.0
    // The siren and the long buzz while the card is on the screen.
    LaunchedEffect(call.id) {
        SoundAndNotificationManager.startOrderVibration(context, "help_${call.id}")
        SoundAndNotificationManager.startHelpAlarm(context)
    }
    fun close(coming: Boolean) {
        SoundAndNotificationManager.clearHelpAlert(context)
        seen = seen + call.id
        scope.launch { repo.answer(call.id, coming, name, car, km) }
        if (coming) runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${call.lat},${call.lng}?q=${call.lat},${call.lng}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
    AlertDialog(
        onDismissRequest = { SoundAndNotificationManager.clearHelpAlert(context); seen = seen + call.id },
        title = { Text(t("Водителю нужна помощь", "Айдоочуга жардам керек"), color = if (call.reason.urgent) UberRed else MaterialTheme.colorScheme.onSurface) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${call.name}, ${call.car} ${call.plate}".trim(), style = MaterialTheme.typography.titleMedium)
                Text(call.reason.label(), color = if (call.reason.urgent) UberRed else MaterialTheme.colorScheme.onSurface)
                if (call.note.isNotBlank()) Text(call.note)
                Text(t("${"%.1f".format(km)} км от вас", "${"%.1f".format(km)} км сизден"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (call.address.isNotBlank()) Text(call.address, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            Button(
                onClick = { close(true) },
                colors = ButtonDefaults.buttonColors(containerColor = UberRed, contentColor = Color.White),
                modifier = Modifier.testTag("help_coming")
            ) { Text(t("Еду на помощь", "Жардамга барам")) }
        },
        dismissButton = { TextButton(onClick = { close(false) }, modifier = Modifier.testTag("help_cannot")) { Text(t("Не могу", "Болбойт")) } }
    )
}
