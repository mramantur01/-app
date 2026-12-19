package com.example.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.example.i18n.t
import com.example.ui.KgTaxiUiState
import com.example.ui.KgTaxiViewModel
import com.example.ui.components.MapPointPickerDialog

/** Fill in "Home" or "Work": type the address or mark it on the map. */
@Composable
fun SavedAddressDialog(home: Boolean, state: KgTaxiUiState, viewModel: KgTaxiViewModel, onDismiss: () -> Unit) {
    val title = if (home) t("Домой", "Үйгө") else t("На работу", "Жумушка")
    var text by remember { mutableStateOf(if (home) state.profile.homeAddress else state.profile.workAddress) }
    var map by remember { mutableStateOf(false) }
    if (map) {
        MapPointPickerDialog(
            title = title,
            start = state.pickupPoint,
            pinColor = com.example.ui.theme.KgTurquoise,
            onPicked = { p -> viewModel.saveAddressFromMap(home, p); onDismiss() },
            onDismiss = { map = false }
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(120) },
                    label = { Text(t("Адрес", "Дарек")) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("address_edit_field")
                )
                TextButton(onClick = { map = true }, modifier = Modifier.testTag("address_on_map")) {
                    Text(t("Указать на карте", "Картадан көрсөтүү"))
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val v = text.trim()
                viewModel.updateProfile { if (home) it.copy(homeAddress = v) else it.copy(workAddress = v) }
                onDismiss()
            }) { Text(t("Сохранить", "Сактоо")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Отмена", "Жокко чыгаруу")) } }
    )
}
