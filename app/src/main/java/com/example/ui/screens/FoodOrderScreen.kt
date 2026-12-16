package com.example.ui.screens

import com.example.i18n.t
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.FOOD_DELIVERY_FEE_SOM
import com.example.ui.KgTaxiUiState
import com.example.ui.KgTaxiViewModel
import com.example.ui.theme.KgInk
import com.example.ui.theme.KgTurquoise

private data class FoodKind(val id: String, val title: String, val icon: ImageVector, val hint: String)

private val FOOD_KINDS get() = listOf(
    FoodKind("Из кафе", t("Из кафе", "Кафеден"), Icons.Default.Restaurant, t("Лагман 2 порции, самса 4 шт, чай", "Лагман 2 порция, самса 4 даана, чай")),
    FoodKind("Продукты", t("Продукты", "Азык-түлүк"), Icons.Default.ShoppingCart, t("Хлеб, молоко 2 л, яйца 10 шт, сахар 1 кг", "Нан, сүт 2 л, жумуртка 10 даана, кум шекер 1 кг")),
    FoodKind("Аптека", t("Аптека", "Дарыкана"), Icons.Default.LocalPharmacy, t("Парацетамол, пластырь, витамин C", "Парацетамол, лейкопластырь, C витамини"))
)

/**
 * "Еда и продукты": the customer writes what to buy, a courier (a driver who takes deliveries)
 * buys it and brings it; the customer pays for the goods and the delivery on arrival.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FoodOrderScreen(state: KgTaxiUiState, viewModel: KgTaxiViewModel, onDismiss: () -> Unit) {
    var kind by remember { mutableStateOf(FOOD_KINDS.first()) }
    var items by remember { mutableStateOf("") }
    var shop by remember { mutableStateOf("") }
    var goods by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var itemsError by remember { mutableStateOf(false) }

    // The full-screen dialog runs past the bottom of the screen by the system bars; keep the button above that.
    val hidden = with(LocalDensity.current) { (WindowInsets.statusBars.getTop(this) + WindowInsets.navigationBars.getBottom(this)).toDp() }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize().testTag("food_screen"), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.ArrowBack, contentDescription = t("Назад", "Артка")) }
                    Text(t("Еда и продукты", "Тамак жана азык-түлүк"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        t("Курьер купит по вашему списку и привезёт. За покупки и доставку платите курьеру при получении.", "Курьер тизмеңиз боюнча сатып алып, жеткирип берет. Буюмдар менен жеткирүү үчүн курьерге алганда төлөйсүз."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FOOD_KINDS.forEach { k ->
                            FilterChip(
                                selected = kind == k,
                                onClick = { kind = k },
                                label = { Text(k.title) },
                                leadingIcon = { Icon(k.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                modifier = Modifier.testTag("food_kind_${k.id}")
                            )
                        }
                    }
                    OutlinedTextField(
                        value = items,
                        onValueChange = { items = it.take(220); itemsError = false },
                        label = { Text(t("Что купить", "Эмне сатып алуу керек")) },
                        placeholder = { Text(kind.hint) },
                        isError = itemsError,
                        supportingText = { if (itemsError) Text(t("Напишите, что купить", "Эмне сатып алуу керектигин жазыңыз")) },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("food_items")
                    )
                    OutlinedTextField(
                        value = shop,
                        onValueChange = { shop = it.take(60) },
                        label = { Text(t("Где купить (необязательно)", "Кайдан алуу (милдеттүү эмес)")) },
                        placeholder = { Text(t("Любой магазин рядом", "Жакын жердеги каалаган дүкөн")) },
                        leadingIcon = { Icon(Icons.Default.Storefront, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("food_shop")
                    )
                    OutlinedTextField(
                        value = goods,
                        onValueChange = { v -> goods = v.filter { it.isDigit() }.take(6) },
                        label = { Text(t("Примерная сумма покупок, сом", "Сатып алуунун болжолдуу суммасы, сом")) },
                        leadingIcon = { Icon(Icons.Default.Payments, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("food_goods")
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(60) },
                        label = { Text(t("Комментарий курьеру", "Курьерге комментарий")) },
                        placeholder = { Text(t("Подъезд 2, позвонить у двери", "2-подъезд, эшиктен чалыңыз")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Surface(shape = RoundedCornerShape(14.dp), color = KgTurquoise.copy(alpha = 0.10f), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Place, contentDescription = null, tint = Color(0xFFC62828))
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(t("Куда доставить", "Кайда жеткирүү"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(state.pickupAddress.ifBlank { t("Определяем адрес…", "Дарек аныкталууда…") }, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    FoodAdSlot()
                }
                val goodsSom = goods.toIntOrNull() ?: 0
                Surface(shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = hidden + 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth()) {
                            Text(t("Доставка", "Жеткирүү"), modifier = Modifier.weight(1f))
                            Text("$FOOD_DELIVERY_FEE_SOM ${t("сом", "сом")}", fontWeight = FontWeight.Bold)
                        }
                        if (goodsSom > 0) Row(Modifier.fillMaxWidth()) {
                            Text(t("Покупки примерно", "Сатып алуу болжол менен"), modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("≈ $goodsSom ${t("сом", "сом")}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(
                            onClick = {
                                if (items.isBlank()) { itemsError = true; return@Button }
                                viewModel.requestFoodOrder(kind.id, items, shop, goodsSom, note)
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = KgTurquoise, contentColor = Color.White),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().height(54.dp).testTag("food_order_button")
                        ) { Text(t("Заказать доставку • $FOOD_DELIVERY_FEE_SOM сом", "Жеткирүүгө буйрутма • $FOOD_DELIVERY_FEE_SOM сом"), fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}

/** Place for a partner offer on the food page; the format is chosen later. */
@Composable
private fun FoodAdSlot() {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().height(64.dp).testTag("food_ad_slot")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(if (com.example.data.model.DemoExamples.ON) t("Пример: кафе «Ала-Тоо» — скидка 10% по четвергам", "Мисал: «Ала-Тоо» кафеси — бейшемби күнү 10% арзандатуу") else t("Здесь будет предложение партнёра", "Бул жерде өнөктөштүн сунушу болот"), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}
