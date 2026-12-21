package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Delivery
import com.example.data.model.GeoPoint
import com.example.data.model.Places
import com.example.data.model.Shop
import com.example.i18n.t
import com.example.ui.components.OsmMapLayer
import com.example.ui.components.OsmPin

/** How the places of the open map are shown. */
internal enum class PlacesView { LIST, TILES, MAP }

private val CAFE = listOf(
    R.drawable.food_cafe, R.drawable.food_cafe01, R.drawable.food_cafe04, R.drawable.food_cafe07, R.drawable.food_cafe11,
    R.drawable.food_cafe13, R.drawable.food_cafe08, R.drawable.food_cafe06, R.drawable.food_cafe10, R.drawable.food_cafe15,
    R.drawable.food_cafe12, R.drawable.food_cafe16, R.drawable.food_cafe14, R.drawable.food_cafe09, R.drawable.food_cafe02
)
private val PIZZA = listOf(R.drawable.food_pizza, R.drawable.food_pizza1, R.drawable.food_pizza2)
private val COFFEE = listOf(R.drawable.food_coffee, R.drawable.food_coffee1, R.drawable.food_coffee2)
private val SWEETS = listOf(R.drawable.food_sweets, R.drawable.food_sweets1, R.drawable.food_sweets2)
private val PHARMACY = listOf(
    R.drawable.food_pharmacy, R.drawable.food_pharmacy5, R.drawable.food_pharmacy3, R.drawable.food_pharmacy9, R.drawable.food_pharmacy7, R.drawable.food_pharmacy12, R.drawable.food_pharmacy8, R.drawable.food_pharmacy4, R.drawable.food_pharmacy13, R.drawable.food_pharmacy6, R.drawable.food_pharmacy11, R.drawable.food_pharmacy14, R.drawable.food_pharmacy10, R.drawable.food_pharmacy15, R.drawable.food_pharmacy16
)
private val GROCERY = listOf(
    R.drawable.food_grocery, R.drawable.food_grocery5, R.drawable.food_grocery7, R.drawable.food_grocery2, R.drawable.food_grocery6,
    R.drawable.food_grocery4, R.drawable.food_grocery1, R.drawable.food_grocery8, R.drawable.food_grocery3
)

/** How a place is drawn: its sign, its colour and the illustrations of its kind (not photos of the place itself). */
private data class Look(val icon: ImageVector, val color: Color, val photos: List<Int>)

/** The map has one kind per place; the name tells a bakery or a coffee house apart. */
private fun look(place: Shop): Look {
    val n = place.name.lowercase()
    fun has(vararg words: String) = words.any { it in n }
    return when {
        place.kind == "Аптека" -> Look(Icons.Default.LocalPharmacy, Color(0xFF4A90D9), PHARMACY)
        has("пицц", "pizza") -> Look(Icons.Default.LocalPizza, Color(0xFFE5734B), PIZZA)
        has("кофе", "coffee") -> Look(Icons.Default.LocalCafe, Color(0xFFB07A4F), COFFEE)
        has("пекар", "булк", "bread", "bakery", "тандыр", "хлеб") -> Look(Icons.Default.BakeryDining, Color(0xFFD99A3D), listOf(R.drawable.food_bakery))
        has("конди", "sweet", "торт", "сласт") -> Look(Icons.Default.Cake, Color(0xFFD96A9C), SWEETS)
        place.kind == "Из кафе" -> Look(Icons.Default.Restaurant, Color(0xFF00A3B4), when {
            has("суши", "sushi", "nori", "ролл", "roll") -> listOf(R.drawable.food_cafe02)
            has("паст", "pasta", "итал", "ital") -> listOf(R.drawable.food_cafe07, R.drawable.food_cafe08, R.drawable.food_cafe09)
            has("шашлык", "гриль", "мангал", "grill", "bbq", "кебаб", "kebab") -> listOf(R.drawable.food_cafe01)
            has("стейк", "steak") -> listOf(R.drawable.food_cafe06, R.drawable.food_cafe16)
            has("блин", "pancake") -> listOf(R.drawable.food_cafe13, R.drawable.food_cafe14)
            has("плов", "ашкана", "столов", "чайхан") -> listOf(R.drawable.food_cafe)
            else -> CAFE
        })
        else -> Look(Icons.Default.ShoppingCart, Color(0xFF2FA97C), GROCERY)
    }
}

/** A picture for every place of the list: the least used one that fits, so neighbouring tiles differ. */
internal fun tilePhotos(places: List<Shop>): List<Int> {
    val used = HashMap<Int, Int>()
    return places.map { place ->
        val photo = look(place).photos.minBy { used[it] ?: 0 }
        used[photo] = (used[photo] ?: 0) + 1
        photo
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
    val (icon, color, _) = look(place)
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
private fun PlaceTile(place: Shop, photo: Int, from: GeoPoint, open: Places.Open?, modifier: Modifier, onClick: () -> Unit) {
    OutlinedCard(modifier.alpha(if (open?.now == false) 0.55f else 1f).clickable(onClick = onClick).testTag("shop_tile")) {
        Image(painterResource(photo), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(104.dp))
        Column(Modifier.padding(10.dp)) {
            Text(place.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(distance(place, from), style = MaterialTheme.typography.bodySmall)
            status(open)
        }
    }
}

/** One row of quick filters (all, open now, 24 h), the map switch, and a "Filters" button with the rest. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun PlacesBar(view: PlacesView, onView: (PlacesView) -> Unit, openOnly: Boolean, onOpenOnly: () -> Unit, allDay: Boolean, onAllDay: () -> Unit) {
    var dialog by remember { mutableStateOf(false) }
    val active = (if (openOnly) 1 else 0) + (if (allDay) 1 else 0) + (if (view == PlacesView.LIST) 1 else 0)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        FilterChip(selected = !openOnly && !allDay, onClick = { if (openOnly) onOpenOnly(); if (allDay) onAllDay() }, label = { Text(t("Все", "Баары")) }, modifier = Modifier.testTag("places_all"))
        FilterChip(selected = openOnly, onClick = onOpenOnly, label = { Text(t("Открыто сейчас", "Азыр ачык")) })
        FilterChip(selected = allDay, onClick = onAllDay, label = { Text(t("24 часа", "24 саат")) })
        AssistChip(
            onClick = { dialog = true },
            label = { Text(if (active > 0) t("Фильтры · $active", "Чыпкалар · $active") else t("Фильтры", "Чыпкалар")) },
            leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp)) },
            modifier = Modifier.testTag("places_filters")
        )
        FilterChip(
            selected = view == PlacesView.MAP,
            onClick = { onView(if (view == PlacesView.MAP) PlacesView.TILES else PlacesView.MAP) },
            label = { Text(t("Карта", "Карта")) },
            leadingIcon = { Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(18.dp)) },
            modifier = Modifier.testTag("places_view_map")
        )
    }
    if (dialog) AlertDialog(
        onDismissRequest = { dialog = false },
        title = { Text(t("Фильтры", "Чыпкалар")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(t("Как показывать места", "Жерлерди кантип көрсөтүү"), style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(PlacesView.LIST to t("Список", "Тизме"), PlacesView.TILES to t("Плитки", "Плиткалар"), PlacesView.MAP to t("Карта", "Карта")).forEach { (v, title) ->
                        FilterChip(selected = view == v, onClick = { onView(v) }, label = { Text(title) }, modifier = Modifier.testTag("places_view_${v.name.lowercase()}"))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("Открыто сейчас", "Азыр ачык"), Modifier.weight(1f))
                    Switch(checked = openOnly, onCheckedChange = { onOpenOnly() })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("Круглосуточно", "Күнү-түнү"), Modifier.weight(1f))
                    Switch(checked = allDay, onCheckedChange = { onAllDay() })
                }
            }
        },
        confirmButton = { TextButton(onClick = { dialog = false }) { Text(t("Готово", "Даяр")) } }
    )
}

@Composable
internal fun PlaceItems(places: List<Shop>, view: PlacesView, from: GeoPoint, minuteOfDay: Int, onClick: (Shop) -> Unit) {
    if (view == PlacesView.TILES) {
        val photos = remember(places) { tilePhotos(places) }
        places.indices.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { i -> val p = places[i]; PlaceTile(p, photos[i], from, Places.openAt(p.hours, minuteOfDay), Modifier.weight(1f)) { onClick(p) } }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    } else places.forEach { p -> PlaceRow(p, from, Places.openAt(p.hours, minuteOfDay)) { onClick(p) } }
}

/** The places and the customer on the street map; a tap on a place chooses it. */
@Composable
internal fun PlacesMap(places: List<Shop>, from: GeoPoint, onClick: (Shop) -> Unit) {
    val pins = remember(places, from) {
        places.mapNotNull { p -> p.point?.let { OsmPin(it, "", look(p).color.toArgb(), p.name) } } +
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
