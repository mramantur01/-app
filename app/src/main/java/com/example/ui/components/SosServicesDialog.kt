package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.i18n.t
import com.example.util.EmergencyHelper

/** After SOS: the taxi park and the close ones are told, and the person picks which service to call. */
@Composable
fun SosServicesDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("SOS отправлен", "SOS жөнөтүлдү")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    t("Сначала сообщили таксопарку и диспетчеру, затем готово сообщение близким (отправьте его). Кому позвонить сейчас?",
                        "Алгач таксопаркка жана диспетчерге билдирдик, андан кийин жакындарга билдирүү даяр (жөнөтүңүз). Азыр кимге чалабыз?"),
                    style = MaterialTheme.typography.bodyMedium
                )
                Button(
                    onClick = { EmergencyHelper.openDialer(context, "112") },
                    colors = ButtonDefaults.buttonColors(containerColor = com.example.ui.theme.UberRed, contentColor = androidx.compose.ui.graphics.Color.White),
                    modifier = Modifier.fillMaxWidth().testTag("sos_call_112")
                ) { Text(t("112 — единый номер спасения", "112 — бирдиктүү куткаруу номери")) }
                OutlinedButton(onClick = { EmergencyHelper.openDialer(context, "102") }, modifier = Modifier.fillMaxWidth().testTag("sos_call_102")) {
                    Text(t("102 — милиция (полиция)", "102 — милиция (полиция)"))
                }
                OutlinedButton(onClick = { EmergencyHelper.openDialer(context, "103") }, modifier = Modifier.fillMaxWidth().testTag("sos_call_103")) {
                    Text(t("103 — скорая помощь", "103 — тез жардам"))
                }
                OutlinedButton(onClick = { EmergencyHelper.openDialer(context, "101") }, modifier = Modifier.fillMaxWidth().testTag("sos_call_101")) {
                    Text(t("101 — пожарные", "101 — өрт өчүрүүчүлөр"))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(t("Закрыть", "Жабуу")) } }
    )
}
