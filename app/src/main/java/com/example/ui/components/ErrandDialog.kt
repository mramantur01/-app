package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.example.data.model.GeoPoint
import com.example.data.model.KgPlace
import com.example.i18n.t

/** "Еду по делам": where the driver is heading; only orders on the way there are offered. */
@Composable
fun ErrandDialog(
    city: String,
    start: GeoPoint,
    search: suspend (String, String) -> List<KgPlace>,
    onPick: (GeoPoint) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<KgPlace>>(emptyList()) }
    var map by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf("") }
    LaunchedEffect(text) {
        found = emptyList()
        searching = text.trim().length >= 3
        if (!searching) return@LaunchedEffect
        kotlinx.coroutines.delay(500)
        found = search(text.trim(), city).take(4)
        searched = text.trim()
        searching = false
    }
    if (map) {
        MapPointPickerDialog(
            title = t("Куда вы едете?", "Кайда баратасыз?"),
            note = t("Едем сюда", "Ушул жерге барабыз"),
            start = start,
            pinColor = DriverGreen,
            onPicked = onPick,
            onDismiss = { map = false }
        )
        return
    }
    DeepGreen { AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Куда вы едете?", "Кайда баратасыз?")) },
        text = {
            Column {
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(120) }, singleLine = true,
                    label = { Text(t("Адрес конечной точки", "Бара турган дарек")) },
                    modifier = Modifier.fillMaxWidth().testTag("errand_address")
                )
                if (searching) Text(t("Ищем адрес…", "Дарек изделүүдө…"), style = MaterialTheme.typography.bodySmall)
                else if (found.isEmpty() && text.trim().length >= 3 && searched == text.trim())
                    Text(t("Не нашли. Укажите на карте.", "Табылган жок. Картадан көрсөтүңүз."), style = MaterialTheme.typography.bodySmall)
                found.forEach { place ->
                    TextButton(onClick = { onPick(place.point) }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(place.name)
                            Text(place.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                TextButton(onClick = { map = true }, modifier = Modifier.testTag("errand_on_map")) { Text(t("Указать на карте", "Картадан көрсөтүү")) }
                Text(t("Будут приходить только заказы в эту сторону.", "Ошол тарапка гана буйрутмалар келет."), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Отмена", "Жокко чыгаруу")) } }
    ) }
}
