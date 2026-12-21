package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.i18n.t

private val SeatBlue = Color(0xFF2F6BFF)

/** "слева / в центре / справа" of a seat in its row (seats 2-4 and 5-7 are rows of three). */
private fun side(seat: Int): String = when ((seat - 2) % 3) {
    0 -> t("слева", "сол жакта")
    1 -> t("в центре", "ортодо")
    else -> t("справа", "оң жакта")
}

/** Short name of a seat: "Спереди", "Слева (2-й ряд)" and so on. */
internal fun tripSeatName(seat: Int, total: Int): String = when {
    seat == 1 -> t("Спереди", "Алдыда")
    total <= 4 -> t("Сзади ${side(seat)}", "Артта ${side(seat)}")
    seat <= 4 -> t("2-й ряд ${side(seat)}", "2-катар ${side(seat)}")
    seat <= 7 -> t("3-й ряд ${side(seat)}", "3-катар ${side(seat)}")
    else -> t("Место $seat", "Орун $seat")
}

/** "Спереди, Сзади слева": the seats as words. */
internal fun tripSeatNames(seats: Collection<Int>, total: Int): String = seats.sorted().joinToString(", ") { tripSeatName(it, total) }

/**
 * The cabin seen from above: the driver and the front seat, then the rows behind.
 * [taken] seats are grey, [selected] are blue; [names] (the driver's view) writes the passenger's name in a taken seat.
 * With [onToggle] == null the map only shows the seats.
 */
@Composable
internal fun TripSeatMap(
    total: Int,
    taken: Set<Int>,
    selected: Set<Int> = emptySet(),
    names: Map<Int, String> = emptyMap(),
    onToggle: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    @Composable
    fun Caption(text: String) = Text(
        text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
    )

    @Composable
    fun RowScope.Seat(seat: Int) {
        val isTaken = seat in taken
        val isSelected = seat in selected
        val bg = when {
            isTaken -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
            isSelected -> SeatBlue
            else -> MaterialTheme.colorScheme.surface
        }
        val fg = when {
            isTaken -> MaterialTheme.colorScheme.onSurfaceVariant
            isSelected -> Color.White
            else -> MaterialTheme.colorScheme.onSurface
        }
        val label = when {
            names[seat] != null && (isTaken || isSelected) -> "${names[seat]}"
            seat == 1 -> t("Спереди", "Алдыда")
            else -> t("Место $seat\n${side(seat)}", "Орун $seat\n${side(seat)}")
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .height(58.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(bg)
                .border(BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) SeatBlue else MaterialTheme.colorScheme.outline), RoundedCornerShape(12.dp))
                .then(if (onToggle != null && !isTaken) Modifier.clickable { onToggle(seat) } else Modifier)
                .testTag("trip_seat_$seat"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (isTaken && names[seat] == null) t("$label\nзанято", "$label\nээленген") else label,
                color = fg, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 3,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }

    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Caption(t("ПЕРЕДНЯЯ ЧАСТЬ САЛОНА", "САЛОНДУН АЛДЫҢКЫ БӨЛҮГҮ"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Box(
                    Modifier.weight(1f).height(58.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.DirectionsCar, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(t("Водитель", "Айдоочу"), style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (total >= 1) Seat(1) else Spacer(Modifier.weight(1f))
            }
            val rows = (2..total.coerceAtMost(8)).chunked(3)
            rows.forEachIndexed { i, row ->
                Caption(
                    when {
                        total <= 4 -> t("ЗАДНИЙ РЯД", "АРТКЫ КАТАР")
                        i == 0 -> t("ВТОРОЙ РЯД", "ЭКИНЧИ КАТАР")
                        i == 1 -> t("ТРЕТИЙ РЯД", "ҮЧҮНЧҮ КАТАР")
                        else -> t("ЧЕТВЁРТЫЙ РЯД", "ТӨРТҮНЧҮ КАТАР")
                    }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    row.forEach { Seat(it) }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
