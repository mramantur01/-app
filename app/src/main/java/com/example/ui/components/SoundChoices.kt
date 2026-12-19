package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.i18n.t
import com.example.util.SoundAndNotificationManager
import com.example.util.SoundAndNotificationManager.SoundKind

/** A melody for each kind of signal; the phone's own screen opens to choose and listen. */
@Composable
fun SoundChoices(driver: Boolean) {
    val context = LocalContext.current
    val rows = listOfNotNull(
        if (driver) SoundKind.NEW_ORDER to t("Новый заказ", "Жаңы буйрутма") else null,
        SoundKind.TRIPS to t("Поездки и предзаказы", "Сапарлар жана алдын ала буйрутмалар"),
        SoundKind.MESSAGES to t("Сообщения", "Билдирүүлөр"),
        SoundKind.OTHER to t("Акции и напоминания", "Акциялар жана эскертмелер")
    )
    Column(Modifier.fillMaxWidth()) {
        Text(t("Мелодии", "Обондор"), fontWeight = FontWeight.Bold)
        rows.forEach { (kind, name) ->
            Row(
                Modifier.fillMaxWidth().clickable { SoundAndNotificationManager.openSoundSettings(context, kind) }
                    .testTag("sound_${kind.name.lowercase()}").padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(name, modifier = Modifier.weight(1f))
                Text(t("выбрать", "тандоо"), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
