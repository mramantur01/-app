package com.example.ui.components

import com.example.i18n.t
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DriverChatMessage
import com.example.ui.theme.UberBlue
import com.example.ui.theme.UberGreen

@Composable
fun DriverChatOverlay(
    driverName: String,
    driverCar: String,
    messages: List<DriverChatMessage>,
    translateTargetLang: String,
    isTranslating: Boolean,
    onSelectTranslateLang: (String) -> Unit,
    onTranslateAll: () -> Unit,
    onSendMessage: (String) -> Unit,
    onDismiss: () -> Unit,
    /** Where the ride is now, shown above the messages ("Водитель едет к вам"). */
    status: com.example.data.model.TripStatus? = null,
    etaMin: Int = 0,
    translate: suspend (String, String) -> String? = { _, _ -> null }
) {
    BackHandler { onDismiss() }
    var input by remember { mutableStateOf("") }

    // Same as the driver's chat: incoming texts are translated at once into the language I read in
    // (the app language until I pick another chip); my own texts show how they read for the driver.
    val appLang = if (com.example.i18n.Lang.kg) "KG" else if (com.example.i18n.Lang.en) "EN" else "RU"
    var readLang by remember(appLang) { mutableStateOf(appLang) }
    val driverLang = messages.lastOrNull { !it.fromPassenger }?.let { chatLangOf(it.originalText) }
    fun targetFor(m: DriverChatMessage): String? {
        val target = if (!m.fromPassenger) readLang else driverLang
        return target?.takeIf { it != chatLangOf(m.originalText) }
    }
    val done = remember { mutableStateMapOf<String, String>() }
    LaunchedEffect(messages.map { it.id }, readLang, driverLang) {
        messages.forEach { m ->
            val target = targetFor(m) ?: return@forEach
            val key = m.id + "|" + target
            if (key !in done) done[key] = translate(m.originalText, target).orEmpty()
        }
    }

    val quickPhrases = listOf(
        t("Выхожу через 2 мин", "2 мүнөттөн кийин чыгам"),
        t("Я у главного входа", "Башкы кире бериштемин"),
        t("Остановитесь у шлагбаума", "Шлагбаумдун жанына токтоңуз"),
        t("Спасибо, уже иду!", "Рахмат, азыр барам!")
    )

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primary)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_driver_chat_button")) {
                        Icon(Icons.Default.Close, contentDescription = "Close chat", tint = MaterialTheme.colorScheme.onPrimary)
                    }
                    Column {
                        Text(
                            text = driverName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Text(
                            text = driverCar,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.75f)
                        )
                    }
                }
            }

            // Target Language Selector Strip (RU / KG / EN)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(t("Перевести на:", "Которуу:"), style = MaterialTheme.typography.labelMedium)
                listOf("RU", "KG", "EN").forEach { code ->
                    FilterChip(
                        selected = readLang == code,
                        onClick = { readLang = code; onSelectTranslateLang(code) },
                        label = { Text(code) },
                        modifier = Modifier.testTag("chat_lang_$code")
                    )
                }
            }

            val statusText = when (status) {
                com.example.data.model.TripStatus.ASSIGNED -> if (etaMin > 0) t("Водитель едет к вам • ~$etaMin мин", "Айдоочу сизге келе жатат • ~$etaMin мүн") else t("Водитель едет к вам", "Айдоочу сизге келе жатат")
                com.example.data.model.TripStatus.ARRIVED -> t("Водитель на месте и ждёт вас", "Айдоочу жетти, сизди күтүп турат")
                com.example.data.model.TripStatus.IN_PROGRESS -> t("Вы в пути", "Сиз жолдосуз")
                com.example.data.model.TripStatus.SEARCHING -> t("Ищем водителя…", "Айдоочу изделүүдө…")
                else -> null
            }
            if (statusText != null) Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth().testTag("chat_ride_status")
            ) {
                Text(
                    statusText,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }

            // Messages
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (msg.fromPassenger) Arrangement.End else Arrangement.Start
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 290.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (msg.fromPassenger) Color(0xFF00838F) else Color(0xFF2E7D4F))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (msg.fromPassenger) t("Вы", "Сиз") else driverName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                            val target = targetFor(msg)
                            val translated = target?.let { done[msg.id + "|" + it] }
                            if (!msg.fromPassenger && !translated.isNullOrBlank()) {
                                Text(text = translated, color = Color.White, style = MaterialTheme.typography.bodyLarge)
                                Text(t("оригинал: ${msg.originalText}", "түпнуска: ${msg.originalText}"), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f))
                            } else {
                                Text(text = msg.originalText, color = Color.White, style = MaterialTheme.typography.bodyLarge)
                                if (target != null && translated == null) Text(t("перевожу…", "которуп жатам…"), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
                                if (msg.fromPassenger && !translated.isNullOrBlank()) {
                                    Text(t("на ${langName(target!!)}: $translated", "${langName(target!!)}: $translated"), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
                                }
                            }
                            Text(
                                text = msg.timeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.65f)
                            )
                        }
                    }
                }
            }

            // Quick Phrases Strip
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickPhrases.forEach { phrase ->
                    AssistChip(
                        onClick = { onSendMessage(phrase) },
                        label = { Text(phrase, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            // Composer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text(t("Написать водителю...", "Айдоочуга жазуу...")) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f).testTag("driver_chat_input")
                )
                FilledIconButton(
                    onClick = {
                        if (input.isNotBlank()) {
                            onSendMessage(input.trim())
                            input = ""
                        }
                    },
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = UberGreen, contentColor = Color.White),
                    modifier = Modifier.size(48.dp).testTag("driver_chat_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                }
            }
        }
    }
}
