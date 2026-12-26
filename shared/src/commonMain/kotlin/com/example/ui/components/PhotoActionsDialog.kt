package com.example.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.example.i18n.t

/** One photo: take it, pick it from the gallery or delete it (after a second question). */
@Composable
fun PhotoActionsDialog(title: String, onCamera: () -> Unit, onGallery: (() -> Unit)?, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    if (asking && onDelete != null) {
        DeletePhotoQuestion(onYes = { onDelete(); onDismiss() }, onNo = onDismiss)
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                DriverCard(gap = androidx.compose.ui.unit.Dp(0f)) {
                    DriverMenuRow(Icons.Default.PhotoCamera, t("Снять на камеру", "Камерага тартуу"), modifier = Modifier.testTag("photo_camera"),
                        onClick = { onDismiss(); onCamera() })
                    if (onGallery != null) {
                        HorizontalDivider()
                        DriverMenuRow(Icons.Default.PhotoLibrary, t("Выбрать из галереи", "Галереядан тандоо"), modifier = Modifier.testTag("photo_gallery"),
                            onClick = { onDismiss(); onGallery() })
                    }
                    if (onDelete != null) {
                        HorizontalDivider()
                        DriverMenuRow(Icons.Default.Delete, t("Удалить фото", "Сүрөттү өчүрүү"), modifier = Modifier.testTag("photo_delete"),
                            onClick = { asking = true })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(t("Отмена", "Жокко чыгаруу")) } }
    )
}

@Composable
fun DeletePhotoQuestion(onYes: () -> Unit, onNo: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo,
        title = { Text(t("Удалить фото?", "Сүрөт өчүрүлсүнбү?")) },
        confirmButton = { TextButton(modifier = Modifier.testTag("photo_delete_yes"), onClick = onYes) { Text(t("Удалить", "Өчүрүү")) } },
        dismissButton = { TextButton(onClick = onNo) { Text(t("Отмена", "Жокко чыгаруу")) } }
    )
}
