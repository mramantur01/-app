package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.i18n.Lang
import java.util.Locale

private fun tr(ru: String, kg: String, en: String) = if (Lang.kg) kg else if (Lang.en) en else ru

/** The word for the average mark. */
fun ratingLevelName(average: Double): String = when {
    average >= 4.75 -> tr("Отлично", "Эң жакшы", "Excellent")
    average >= 4.0 -> tr("Хорошо", "Жакшы", "Good")
    average >= 3.0 -> tr("Нормально", "Орточо", "OK")
    average >= 2.0 -> tr("Плохо", "Начар", "Bad")
    else -> tr("Очень плохо", "Өтө начар", "Very bad")
}

private fun ratingsCount(n: Int): String = tr(
    "$n " + when {
        n % 100 in 11..14 -> "оценок"
        n % 10 == 1 -> "оценка"
        n % 10 in 2..4 -> "оценки"
        else -> "оценок"
    },
    "$n баа",
    if (n == 1) "1 rating" else "$n ratings"
)

/** What drivers tick about a passenger. Saved in the driver's language, so both spellings are known. */
private val PASSENGER_NOTES = listOf(
    Triple("Угрозы или оскорбления", "Коркутуу же сөгүү", "Threats or insults"),
    Triple("Нетрезвый", "Мас", "Drunk"),
    Triple("Отказался платить", "Төлөөдөн баш тартты", "Refused to pay"),
    Triple("Испортил машину", "Машинаны бузду", "Damaged the car"),
    Triple("Грубое поведение", "Орой мамиле", "Rude behaviour"),
    Triple("Испачкал салон", "Салонду булгады", "Made the car dirty"),
    Triple("Скандалил", "Урушту чыгарды", "Made a scene"),
    Triple("Спорил о цене", "Баа боюнча талашты", "Argued about the price"),
    Triple("Долго не выходил", "Көпкө чыккан жок", "Took long to come out"),
    Triple("Менял маршрут в пути", "Жолдо маршрутту өзгөрттү", "Changed the route on the way"),
    Triple("Шумели в салоне", "Салондо ызы-чуу болду", "Noisy in the car"),
    Triple("Неточный адрес", "Дареги так эмес", "Inexact address"),
    Triple("Немного задержался", "Бир аз кечикти", "A bit late"),
    Triple("Громко разговаривал", "Катуу сүйлөштү", "Talked loudly"),
    Triple("Оставил мусор", "Таштанды калтырды", "Left rubbish"),
    Triple("Другое", "Башка", "Other")
)

fun passengerNoteLabel(saved: String): String =
    PASSENGER_NOTES.firstOrNull { saved == it.first || saved == it.second }?.let { tr(it.first, it.second, it.third) } ?: saved

/** "★ 4.86 · Отлично · 21 оценка"; a tap shows how many of each mark and what was written. */
@Composable
fun RatingBadge(
    stars: List<Int>,
    praise: List<String>,
    notes: List<String>,
    modifier: Modifier = Modifier,
    background: Color = Color.White,
    ink: Color = Color(0xFF1F5E46),
    /** The driver opens his own full page instead of the small window. */
    onOpen: (() -> Unit)? = null
) {
    var open by remember { mutableStateOf(false) }
    val average = if (stars.isEmpty()) null else stars.average()
    Surface(shape = RoundedCornerShape(14.dp), color = background, modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier.clickable(enabled = average != null || onOpen != null) { if (onOpen != null) onOpen() else open = true }.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFF5A623))
            Spacer(Modifier.width(6.dp))
            if (average == null) {
                Text(tr("Новый: оценок пока нет", "Жаңы: баалар азырынча жок", "New: no ratings yet"), color = ink, fontWeight = FontWeight.SemiBold)
            } else {
                Text(String.format(Locale.US, "%.2f", average), color = ink, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.width(8.dp))
                Text("${ratingLevelName(average)} · ${ratingsCount(stars.size)}", color = ink, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Icon(Icons.Default.ChevronRight, contentDescription = tr("Подробнее", "Кененирээк", "Details"), tint = ink)
            }
        }
    }
    if (open && average != null) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("★ ${String.format(Locale.US, "%.2f", average)} · ${ratingsCount(stars.size)}", fontWeight = FontWeight.Bold) },
        text = { RatingBreakdown(stars, praise, notes) },
        confirmButton = { TextButton(onClick = { open = false }) { Text(tr("Закрыть", "Жабуу", "Close")) } }
    )
}

/** Five levels from excellent to very bad with counts, then the ticked words. No names, only totals. */
@Composable
fun RatingBreakdown(stars: List<Int>, praise: List<String>, notes: List<String>) {
    val good = Color(0xFF2E9E5B)
    val levels = listOf(
        Triple(5, tr("Отлично", "Эң жакшы", "Excellent"), good),
        Triple(4, tr("Хорошо", "Жакшы", "Good"), good),
        Triple(3, tr("Нормально", "Орточо", "OK"), Color(0xFFE0A100)),
        Triple(2, tr("Плохо", "Начар", "Bad"), Color(0xFFD9534F)),
        Triple(1, tr("Очень плохо", "Өтө начар", "Very bad"), Color(0xFFD9534F))
    )
    fun counted(list: List<String>) = list.groupingBy { it }.eachCount().toList().sortedByDescending { it.second }.take(5)
        .joinToString(", ") { "${it.first} ${it.second}" }
    Column(Modifier.verticalScroll(rememberScrollState()).testTag("rating_breakdown"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        levels.forEach { (mark, name, color) ->
            val count = stars.count { it == mark }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, Modifier.width(104.dp), style = MaterialTheme.typography.bodyMedium)
                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))) {
                    if (count > 0) Box(Modifier.fillMaxHeight().fillMaxWidth((count.toFloat() / stars.size).coerceAtLeast(0.04f)).background(color))
                }
                Text("$count", Modifier.widthIn(min = 26.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (praise.isNotEmpty()) Text(tr("Хвалят: ", "Макташат: ", "Praised for: ") + counted(praise), color = good, style = MaterialTheme.typography.bodyMedium)
        if (notes.isNotEmpty()) Text(tr("Замечают: ", "Белгилешет: ", "Noted: ") + counted(notes), color = Color(0xFFD9534F), style = MaterialTheme.typography.bodyMedium)
    }
}
