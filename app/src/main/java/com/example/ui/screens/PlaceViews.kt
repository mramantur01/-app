package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Delivery
import com.example.data.model.GeoPoint
import com.example.data.model.Places
import com.example.data.model.Shop
import com.example.i18n.t
import com.example.ui.components.OsmMapLayer
import com.example.ui.components.OsmPin

/** How the places of the open map are shown. */
internal enum class PlacesView { LIST, TILES, MAP }

/** The map has one kind per place; the name tells a bakery or a coffee house apart. */
private fun look(place: Shop): Pair<ImageVector, Color> {
    val n = place.name.lowercase()
    fun has(vararg words: String) = words.any { it in n }
    return when {
        place.kind == "Аптека" -> Icons.Default.LocalPharmacy to Color(0xFF4A90D9)
        has("пицц", "pizza") -> Icons.Default.LocalPizza to Color(0xFFE5734B)
        has("кофе", "coffee") -> Icons.Default.LocalCafe to Color(0xFFB07A4F)
        has("пекар", "булк", "bread", "bakery", "тандыр", "хлеб") -> Icons.Default.BakeryDining to Color(0xFFD99A3D)
        has("конди", "sweet", "торт", "сласт") -> Icons.Default.Cake to Color(0xFFD96A9C)
        place.kind == "Из кафе" -> Icons.Default.Restaurant to Color(0xFF00A3B4)
        else -> Icons.Default.ShoppingCart to Color(0xFF2FA97C)
    }
}

private fun distance(place: Shop, from: GeoPoint): String {
    val km = place.point?.let { Delivery.km(from, it) } ?: return ""
    return if (km < 1) t("${(km * 1000).toInt()} м", "${(km * 1000).toInt()} м") else t("$km км", "$km км")
}

@Composable
private fun status(open: Places.Open?) {
    val (text, color) = when {
        open == null -> t("часы не указаны", "убактысы көрсөтүлгөн эмес") to MaterialTheme.colorScheme.onSurfaceVariant
        open.until.isEmpty() -> t("круглосуточно", "күнү-түнү") to Color(0xFF2FA97C)
        open.now -> t("открыто до ${open.until}", "${open.until} чейин ачык") to Color(0xFF2FA97C)
        else -> t("закрыто до ${open.until}", "${open.until} чейин жабык") to Color(0xFFE5675A)
    }
    Text(text, style = MaterialTheme.typography.bodySmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Mark(place: Shop, size: Int) {
    val (icon, color) = look(place)
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = color)
    }
}

@Composable
private fun PlaceRow(place: Shop, from: GeoPoint, open: Places.Open?, onClick: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth().alpha(if (open?.now == false) 0.55f else 1f).clickable(onClick = onClick).testTag("shop_row")) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Mark(place, 44)
            Column(Modifier.weight(1f)) {
                Text(place.name, fontWeight = FontWeight.Bold)
                if (place.address.isNotBlank()) Text(place.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                status(open)
            }
            Text(distance(place, from), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun PlaceTile(place: Shop, from: GeoPoint, open: Places.Open?, modifier: Modifier, onClick: () -> Unit) {
    val color = look(place).second
    OutlinedCard(modifier.alpha(if (open?.now == false) 0.55f else 1f).clickable(onClick = onClick).testTag("shop_tile")) {
        Box(Modifier.fillMaxWidth().height(72.dp).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(look(place).first, contentDescription = null, tint = color, modifier = Modifier.size(34.dp))
        }
        Column(Modifier.padding(10.dp)) {
            Text(place.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(distance(place, from), style = MaterialTheme.typography.bodySmall)
            status(open)
        }
    }
}

/** The switch between the list, the tiles and the map, and the two filters. */
@Composable
internal fun PlacesBar(view: PlacesView, onView: (PlacesView) -> Unit, openOnly: Boolean, onOpenOnly: () -> Unit, allDay: Boolean, onAllDay: () -> Unit) {
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(PlacesView.LIST to t("Список", "Тизме"), PlacesView.TILES to t("Плитки", "Плиткалар"), PlacesView.MAP to t("Карта", "Карта")).forEach { (v, title) ->
                FilterChip(selected = view == v, onClick = { onView(v) }, label = { Text(title) }, modifier = Modifier.testTag("places_view_${v.name.lowercase()}"))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = openOnly, onClick = onOpenOnly, label = { Text(t("Открыто сейчас", "Азыр ачык")) })
            FilterChip(selected = allDay, onClick = onAllDay, label = { Text(t("24 часа", "24 саат")) })
        }
    }
}

@Composable
internal fun PlaceItems(places: List<Shop>, view: PlacesView, from: GeoPoint, minuteOfDay: Int, onClick: (Shop) -> Unit) {
    if (view == PlacesView.TILES) {
        places.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { p -> PlaceTile(p, from, Places.openAt(p.hours, minuteOfDay), Modifier.weight(1f)) { onClick(p) } }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    } else places.forEach { p -> PlaceRow(p, from, Places.openAt(p.hours, minuteOfDay)) { onClick(p) } }
}

/** The places and the customer on the street map; a tap on a place chooses it. */
@Composable
internal fun PlacesMap(places: List<Shop>, from: GeoPoint, onClick: (Shop) -> Unit) {
    val pins = remember(places, from) {
        places.mapNotNull { p -> p.point?.let { OsmPin(it, "", look(p).second.toArgb(), p.name) } } +
            OsmPin(from, t("Я", "Мен"), 0xFF2F6BFF.toInt(), t("Вы здесь", "Сиз бул жерде"))
    }
    OsmMapLayer(
        center = from,
        centerKey = "places",
        pins = pins,
        route = emptyList(),
        routeColor = 0,
        darkTheme = com.example.ui.theme.isAppDark(),
        fitTo = emptyList(),
        onTap = null,
        zoom = 14.6,
        onPinClick = { pin -> places.firstOrNull { it.point == pin.point && it.name == pin.title }?.let(onClick) },
        modifier = Modifier.fillMaxWidth().height(280.dp).testTag("places_map")
    )
}
