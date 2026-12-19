package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.firebase.RideStatus
import com.example.i18n.t
import com.example.i18n.tripsWordRu
import com.example.ui.KgTaxiUiState
import com.example.ui.components.DriverPageTheme
import com.example.util.DriverLevels
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal fun driverTrips(state: KgTaxiUiState): List<DriverLevels.Trip> = state.driverHistory
    .filter { it.status == RideStatus.COMPLETED }
    .map { DriverLevels.Trip(it.completedAtMillis ?: it.createdAtMillis, it.driverRating) }

internal fun levelName(level: Int): String = when (level) {
    1 -> t("Мастер", "Уста")
    2 -> t("Профи", "Профи")
    3 -> t("Эксперт", "Эксперт")
    else -> t("Новичок", "Жаңы айдоочу")
}

private val MEDALS = listOf(Color(0xFF9AA5B1), Color(0xFFB8C4CE), Color(0xFFF2B93B), Color(0xFF5BC8E8))

@Composable
private fun LevelCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

/** This month's level, the points and what has to be reached. */
internal class LevelStatus(val level: Int, val points: Int, val goal: Int, val kept: Boolean, val needed: Int)

internal fun levelStatus(state: KgTaxiUiState): LevelStatus {
    val now = System.currentTimeMillis()
    val trips = driverTrips(state)
    val level = DriverLevels.level(trips, now)
    val points = DriverLevels.monthPoints(trips, now)
    // The goal: keep the current level, or reach the first one; after keeping it, the next one.
    val kept = level > 0 && points >= DriverLevels.NEEDED[level]
    val goal = if (level == 0 || kept) (level + 1).coerceAtMost(DriverLevels.NEEDED.lastIndex) else level
    return LevelStatus(level, points, goal, kept, DriverLevels.NEEDED[goal])
}

/** How far to the next level, what each level gives, and where the points came from. */
@Suppress("SuspiciousIndentation")
@Composable
internal fun ColumnScope.LevelDetails(state: KgTaxiUiState) {
    val status = levelStatus(state)
    val level = status.level
    val goal = status.goal
    val kept = status.kept
    val needed = status.needed
    val trips = driverTrips(state)
    val monthEnd = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH)) }.time
        LevelCard {
            Text(
                if (goal == level && !kept) t("Сохраните уровень «${levelName(goal)}»", "«${levelName(goal)}» деңгээлин сактаңыз")
                else if (goal > level) t("Следующий уровень: «${levelName(goal)}»", "Кийинки деңгээл: «${levelName(goal)}»")
                else t("Это самый высокий уровень", "Бул эң жогорку деңгээл"),
                fontWeight = FontWeight.Bold
            )
            val until = SimpleDateFormat("dd.MM", Locale.US).format(monthEnd)
            Text(t("Наберите $needed баллов до $until", "$until чейин $needed балл топтоңуз"), style = MaterialTheme.typography.bodySmall)
            Text(
                t(
                    "Поездка: +${DriverLevels.TRIP_POINTS} баллов. Оценка 5 звёзд: ещё +${DriverLevels.FIVE_STAR_POINTS}.",
                    "Сапар: +${DriverLevels.TRIP_POINTS} балл. 5 жылдыз: дагы +${DriverLevels.FIVE_STAR_POINTS}."
                ),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LevelCard {
            Text(t("Что даёт уровень", "Деңгээл эмне берет"), fontWeight = FontWeight.Bold)
            for (i in 1..DriverLevels.NEEDED.lastIndex) Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Bolt, contentDescription = null, tint = if (level >= i) Color(0xFF6FE0A0) else MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Text("${levelName(i)} · ${DriverLevels.NEEDED[i]}", Modifier.weight(1f))
                val seconds = i * DriverLevels.SECONDS_PER_LEVEL
                Text(t("заказ на $seconds с раньше", "буйрутма $seconds с эрте"), textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall)
            }
        }
        val day = SimpleDateFormat("dd.MM", Locale.US)
        val history = trips.sortedByDescending { it.atMillis }.groupBy { day.format(Date(it.atMillis)) }.entries.take(14)
        LevelCard {
            Text(t("История баллов", "Баллдардын тарыхы"), fontWeight = FontWeight.Bold)
            if (history.isEmpty()) Text(t("Поездок пока нет.", "Азырынча сапар жок."), style = MaterialTheme.typography.bodySmall)
            history.forEach { (date, list) ->
                Row {
                    Text(date, Modifier.width(64.dp))
                    Text("${list.size} " + t(tripsWordRu(list.size), "сапар"), Modifier.weight(1f))
                    Text("+${list.sumOf { DriverLevels.tripPoints(it) }}", fontWeight = FontWeight.Bold)
                }
            }
        }
}
