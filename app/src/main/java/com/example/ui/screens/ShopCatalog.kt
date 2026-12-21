package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Shop
import com.example.i18n.t

/** The example shown while the owner has added no cafe yet; it cannot be ordered from. */
internal fun demoShop(city: String) = Shop(
    id = "demo-shop", name = t("Пример: кафе «Ала-Тоо»", "Мисал: «Ала-Тоо» кафеси"), kind = "Из кафе", city = city,
    address = t("ул. Ленина", "Ленин көч."), hours = "09:00–22:00",
    menu = listOf(
        com.example.data.model.MenuItem(t("Лагман", "Лагман"), 220),
        com.example.data.model.MenuItem(t("Самса", "Самса"), 60),
        com.example.data.model.MenuItem(t("Чай", "Чай"), 40)
    )
)

@Composable
internal fun ShopRow(shop: Shop, rating: Pair<Double, Int>? = null, onClick: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("shop_row")) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(shop.name, fontWeight = FontWeight.Bold)
                val mark = rating?.let { "★ %.1f (%d)".format(it.first, it.second) }.orEmpty()
                val about = listOf(mark, shop.address, shop.hours).filter { it.isNotBlank() }.joinToString(" · ")
                if (about.isNotEmpty()) Text(about, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.KeyboardArrowRight, contentDescription = null)
        }
    }
}

/** The "shop by list" way, for places that are not in the app. */
@Composable
internal fun BuyByListRow(onClick: () -> Unit) {
    Surface(onClick = onClick, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth().testTag("buy_by_list")) {
        Text(t("Нет нужного? Курьер купит по списку", "Керегиңиз жокпу? Курьер тизме боюнча сатып алат"), modifier = Modifier.padding(14.dp), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun MenuRow(name: String, priceSom: Int, left: Int, count: Int, desc: String = "", tags: List<String> = emptyList(), photo: String = "", onCount: (Int) -> Unit) {
    val most = left.coerceAtMost(20)
    val bitmap = remember(photo) {
        if (photo.isBlank()) null
        else runCatching { android.util.Base64.decode(photo, android.util.Base64.DEFAULT).let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap() }.getOrNull()
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (bitmap != null) {
            androidx.compose.foundation.Image(bitmap, contentDescription = name, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.size(56.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)))
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            val tagTexts = tags.map { tagLabel(it) }
            Text(if (tags.isEmpty()) name else name + "  " + tagTexts.joinToString(" · "), fontWeight = if (tags.isEmpty()) null else FontWeight.SemiBold)
            if (desc.isNotBlank()) Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("$priceSom ${t("сом", "сом")} · ${t("есть $left шт.", "$left даана бар")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (count > 0) {
            IconButton(onClick = { onCount(count - 1) }) { Icon(Icons.Default.Remove, contentDescription = t("Убрать", "Алып салуу")) }
            Text("$count", fontWeight = FontWeight.Bold)
        }
        FilledIconButton(
            onClick = { onCount(count + 1) }, enabled = count < most,
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = com.example.ui.theme.UberGreen, contentColor = androidx.compose.ui.graphics.Color.White),
            modifier = Modifier.size(36.dp).testTag("menu_add")
        ) { Icon(Icons.Default.Add, contentDescription = t("Добавить", "Кошуу")) }
    }
    HorizontalDivider()
}

/** The venue's marks, in the language of the app. */
@Composable
private fun tagLabel(tag: String): String = when (tag) {
    "Хит" -> t("Хит", "Хит")
    "Острое" -> t("Острое", "Ачуу")
    "Новинка" -> t("Новинка", "Жаңы")
    "Без мяса" -> t("Без мяса", "Этсиз")
    else -> tag
}
