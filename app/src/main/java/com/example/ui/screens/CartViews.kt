package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.i18n.t

/** A line of the shopping list: what to buy and how many. */
internal data class CartLine(val name: String, val qty: Int)

/** The longest list an order can carry. */
internal const val CART_TEXT_MAX = 220

/** The list as the courier reads it: "Лагман ×2, Чай". */
internal fun cartText(lines: List<CartLine>): String =
    lines.joinToString(", ") { if (it.qty > 1) "${it.name} ×${it.qty}" else it.name }

/** The list with one more of [name]; unchanged when the name is empty or the order cannot hold it. */
internal fun addToCart(lines: List<CartLine>, name: String): List<CartLine> {
    val clean = name.trim().replace(",", " ").replace("×", "x")
    if (clean.isEmpty()) return lines
    val at = lines.indexOfFirst { it.name.equals(clean, ignoreCase = true) }
    val next = if (at < 0) lines + CartLine(clean, 1) else changeQty(lines, at, 1)
    return if (cartText(next).length <= CART_TEXT_MAX) next else lines
}

/** One more or one less of the line; at zero the line leaves the list. */
internal fun changeQty(lines: List<CartLine>, at: Int, by: Int): List<CartLine> {
    val qty = (lines[at].qty + by).coerceAtMost(99)
    val next = if (qty <= 0) lines.filterIndexed { i, _ -> i != at }
    else lines.mapIndexed { i, l -> if (i == at) l.copy(qty = qty) else l }
    return if (cartText(next).length <= CART_TEXT_MAX) next else lines
}

/** Typing a thing, putting it in the cart and changing how many. */
@Composable
internal fun ShoppingCartEditor(lines: List<CartLine>, hint: String, isError: Boolean, onChange: (List<CartLine>) -> Unit) {
    var name by remember { mutableStateOf("") }
    var full by remember { mutableStateOf(false) }
    val add = {
        val next = addToCart(lines, name)
        full = next == lines && name.isNotBlank()
        if (next != lines) { onChange(next); name = "" }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(40); full = false },
            label = { Text(t("Что купить", "Эмне сатып алуу керек")) },
            placeholder = { Text(hint) },
            isError = isError || full,
            supportingText = {
                if (full) Text(t("Список слишком длинный", "Тизме өтө узун"))
                else if (isError) Text(t("Напишите, что купить", "Эмне сатып алуу керектигин жазыңыз"))
            },
            singleLine = true,
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { add() }),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            modifier = Modifier.fillMaxWidth().testTag("food_items")
        )
        FilledTonalButton(onClick = add, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth().testTag("food_add")) {
            Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(t("Добавить в корзину", "Себетке кошуу"))
        }
        if (lines.isNotEmpty()) Text(t("Корзина", "Себет"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        lines.forEachIndexed { i, line ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(line.name, Modifier.weight(1f))
                IconButton(onClick = { onChange(changeQty(lines, i, -1)) }) {
                    Icon(if (line.qty == 1) Icons.Default.Delete else Icons.Default.Remove, contentDescription = t("Убрать", "Алып салуу"))
                }
                Text("${line.qty}", fontWeight = FontWeight.Bold)
                IconButton(onClick = { onChange(changeQty(lines, i, 1)) }) { Icon(Icons.Default.Add, contentDescription = t("Добавить", "Кошуу")) }
            }
            HorizontalDivider()
        }
    }
}

/** How the order will be paid. The card is taken by the bank's own page once it is connected, never typed here. */
@Composable
internal fun PaymentRow() {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.CreditCard, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(t("Оплата картой в приложении", "Колдонмодо карта менен төлөө"), fontWeight = FontWeight.Bold)
                Text(t("Подключаем банк. Привязать карту пока нельзя.", "Банкты туташтырып жатабыз. Картаны азырынча байлоого болбойт."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
