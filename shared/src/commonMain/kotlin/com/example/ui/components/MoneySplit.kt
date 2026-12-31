package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.i18n.t
import com.example.i18n.tripsWordRu
import com.example.ui.theme.UberGreen
import com.example.ui.theme.isAppDark

/**
 * The same three numbers wherever the driver sees earned money: what the passengers paid, the commission, what stays.
 * [onGreen]: on the green card of the money page (with "сом"); otherwise in a window. [trips]: how many trips the sum is for.
 */
@Composable
fun MoneySplit(gross: Int, net: Int, onGreen: Boolean, modifier: Modifier = Modifier, trips: Int? = null) {
    val commission = (gross - net).coerceAtLeast(0)
    val plain = if (onGreen) Color.White.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant
    val words = if (onGreen) Color.White else MaterialTheme.colorScheme.onSurface
    val orange = when {
        onGreen -> Color(0xFFFFC79C)
        isAppDark() -> Color(0xFFFF9650)
        else -> Color(0xFFB93C0A)
    }
    // The three sums keep one size: a long one makes the other two smaller as well.
    val sumSize = remember(gross, net) { mutableStateOf(19f) }
    @Composable fun sum(value: String) = if (onGreen) t("$value сом", "$value сом") else value
    Row(modifier.fillMaxWidth().testTag("money_split"), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        MoneyBox(
            if (trips == null) t("Всего", "Баары") else t("Всего, $trips ${tripsWordRu(trips)}", "Баары, $trips сапар"),
            sum("$gross"), sumSize, plain, words.copy(alpha = 0.8f), words, Modifier.weight(1f).testTag("money_total")
        )
        MoneyBox(
            t("Комиссия", "Комиссия"), sum(if (commission > 0) "−$commission" else "0"), sumSize,
            plain, words.copy(alpha = 0.8f), if (commission > 0) orange else words, Modifier.weight(1f).testTag("money_commission")
        )
        MoneyBox(
            t("Чистыми", "Таза"), sum("$net"), sumSize, if (onGreen) Color.White else UberGreen,
            if (onGreen) DriverGreenDark else Color.White, if (onGreen) DriverGreenDark else Color.White, Modifier.weight(1f).testTag("money_net")
        )
    }
}

@Composable
private fun MoneyBox(label: String, sum: String, sumSize: MutableState<Float>, background: Color, labelColor: Color, sumColor: Color, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(12.dp), color = background, contentColor = sumColor, modifier = modifier) {
        Column(Modifier.padding(horizontal = 5.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            OneLine(label, remember(label) { mutableStateOf(12f) }, 16f, labelColor, FontWeight.Medium)
            OneLine(sum, sumSize, 25f, sumColor, FontWeight.Bold)
        }
    }
}

/** Always one whole line: a long sum gets smaller letters instead of losing its end. */
@Composable
private fun OneLine(text: String, size: MutableState<Float>, height: Float, color: Color, weight: FontWeight) {
    Text(
        text, fontSize = size.value.sp, lineHeight = height.sp, fontWeight = weight, color = color, maxLines = 1, softWrap = false,
        onTextLayout = { if (it.didOverflowWidth && size.value > 7f) size.value *= 0.93f }
    )
}
