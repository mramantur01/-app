package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.i18n.t
import com.example.ui.theme.KgTurquoise
import kotlinx.coroutines.delay

/** An order that has just been sent: it gets its real number as soon as the server has it. */
private fun justOrdered(tripId: String?): Boolean = tripId?.startsWith("pending_") == true

/**
 * After the order button: a word about respect for the driver, over the search that has already begun.
 * It goes with a tap anywhere, by itself after seven seconds, or when a driver takes the order.
 */
@Composable
fun RespectNote(tripId: String?, searching: Boolean, courier: Boolean) {
    var open by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(tripId) { if (justOrdered(tripId)) open = true }
    LaunchedEffect(searching) { if (!searching) open = false }
    if (!open || !searching) return
    // The second tap of an impatient finger on the order button must not close it unread.
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(700); ready = true; delay(6_300); open = false }
    Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = t("Закрыть", "Жабуу")) { if (ready) open = false }
                .testTag("respect_note")
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(28.dp).widthIn(max = 400.dp)
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(26.dp)).padding(horizontal = 24.dp, vertical = 24.dp)
            ) {
                Box(Modifier.size(60.dp).background(KgTurquoise.copy(alpha = 0.18f), CircleShape), contentAlignment = Alignment.Center) { Text("🤝", fontSize = 30.sp) }
                Spacer(Modifier.height(14.dp))
                Text(
                    t("Будем вежливы", "Сылык бололу"), color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (courier) t(
                        "Курьер — ваш помощник и такой же человек, как вы. Относитесь к нему, пожалуйста, с уважением. Добрым словом решается любой спор.",
                        "Курьер — жардамчыңыз жана сиздей эле адам. Ага урмат менен мамиле кылыңызчы. Жылуу сөз менен ар кандай талаш чечилет."
                    ) else t(
                        "Водитель — ваш помощник в пути и такой же человек, как вы. Относитесь к нему, пожалуйста, с уважением. Добрым словом решается любой спор.",
                        "Айдоочу — жолдогу жардамчыңыз жана сиздей эле адам. Ага урмат менен мамиле кылыңызчы. Жылуу сөз менен ар кандай талаш чечилет."
                    ),
                    color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    t("Нажмите в любом месте", "Каалаган жерди басыңыз"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center
                )
            }
        }
    }
}
