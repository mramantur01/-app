package com.example.ui.screens

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.example.FeatureFlags
import com.example.i18n.AppLanguage
import com.example.data.model.KgGeoCatalog
import com.example.data.model.effectiveSurge
import com.example.i18n.t
import com.example.ui.KgTaxiUiState
import com.example.ui.components.OsmMapLayer
import com.example.ui.components.OsmPin
import kotlin.math.roundToInt

/** Top of the order screen: the route on the map, trip time at the destination, back and city. */
/** The bar on top of the order panel: drag or tap it to open and close the panel. */
@Composable
fun PanelHandle(level: Int, panel: com.example.ui.components.PanelDrag, onChange: (Int) -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .testTag("order_panel_handle")
            .draggable(
                orientation = androidx.compose.foundation.gestures.Orientation.Vertical,
                state = androidx.compose.foundation.gestures.rememberDraggableState { panel.drag(it) },
                onDragStopped = { velocity -> panel.release(velocity) }
            )
            // A tap: a put-down panel comes back, the usual one opens, the open one closes.
            .clickable(onClickLabel = if (level == 1) t("Свернуть", "Жыйноо") else t("Показать больше", "Көбүрөөк көрсөтүү")) { onChange(if (level == -1 || level == 1) 0 else 1) }
    ) {
        Box(Modifier.width(44.dp).height(5.dp).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f), CircleShape))
    }
}

@Composable
fun OrderRouteMap(state: KgTaxiUiState, onBack: () -> Unit, onLocate: () -> Unit, modifier: Modifier = Modifier, onTapMap: ((com.example.data.model.GeoPoint) -> Unit)? = null) {
    // A tap on "my location" brings the map back to A even when the point has not moved.
    var recenter by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    // Taps by turns: the first shows where you are, the second comes close to the exact spot. A new destination starts over.
    var taps by remember(state.dropoffPoint) { androidx.compose.runtime.mutableIntStateOf(0) }
    val myZoom = if (taps == 0) 15.5 else com.example.ui.components.locateZoom(taps)
    val hasDestination = state.dropoffAddress.isNotBlank()
    val pickup = state.pickupPoint
    val dropoff = state.dropoffPoint
    val pins = buildList {
        state.nearbyDrivers.forEach { add(OsmPin(it.point, "", 0xFF3B82F6.toInt(), "KG Taxi", small = true)) }
        state.waypoints.forEachIndexed { i, wp -> add(OsmPin(wp.point, "${i + 1}", 0xFFFF9500.toInt(), wp.name)) }
        // Pickup time of the nearest free car, shown above A (Yandex-style "4 мин").
        add(
            OsmPin(
                pickup, "A", 0xFF00838F.toInt(), t("Подача", "Отургузуу"),
                bubble = state.pickupEtaMin?.let { t("Подача $it мин", "$it мүн") }
            )
        )
        if (hasDestination) add(
            OsmPin(
                dropoff, "B", 0xFF1F2D30.toInt(), state.dropoffAddress,
                bubble = if (state.routeDurationMin > 0) t("${state.routeDurationMin} мин", "${state.routeDurationMin} мүн") else null
            )
        )
    }
    // On a small phone the map is so low that the city would stand under "my location": there it moves to the left of it.
    var low by remember { mutableStateOf(false) }
    val lowMap = with(androidx.compose.ui.platform.LocalDensity.current) { 114.dp.roundToPx() }
    Box(modifier.onSizeChanged { low = it.height in 1 until lowMap }) {
        OsmMapLayer(
            center = pickup,
            centerKey = "${pickup.lat},${pickup.lng},$hasDestination,$recenter",
            pins = pins,
            route = if (!hasDestination) emptyList() else state.routePolyline.ifEmpty { listOf(pickup, dropoff) },
            routeColor = 0xFF00838F.toInt(),
            darkTheme = com.example.ui.theme.isAppDark(),
            // After a tap on "my location" the route no longer holds the map.
            fitTo = remember(pickup, dropoff, hasDestination, taps > 0) { if (hasDestination && taps == 0) listOf(pickup, dropoff) else emptyList() },
            onTap = onTapMap,
            zoom = myZoom,
            recenterTick = recenter,
            recenterTo = pickup,
            recenterZoom = myZoom,
            bottomCovered = false,
            modifier = Modifier.fillMaxSize()
        )
        Surface(
            onClick = onBack,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 4.dp,
            modifier = Modifier.align(Alignment.TopStart).padding(10.dp).size(42.dp).testTag("order_back_home")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t("Главная", "Башкы бет"))
            }
        }
        // The upper point carries its minutes high up: when it is the right one, the city moves next to the arrow.
        val cityLeft = hasDestination && (if (dropoff.lat > pickup.lat) dropoff.lng > pickup.lng else pickup.lng > dropoff.lng)
        Box(
            if (cityLeft) Modifier.align(Alignment.TopStart).padding(top = 10.dp, start = 60.dp)
            else Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = if (low) 68.dp else 10.dp)
        ) {
            com.example.ui.components.DetectedCityChip(state.selectedCity.name, Modifier.testTag("order_city_picker"), onMap = true)
        }
        Surface(
            onClick = { taps++; recenter++; onLocate() },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 4.dp,
            modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp).size(48.dp).testTag("order_my_location")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(androidx.compose.material.icons.Icons.Default.MyLocation, contentDescription = t("Моё местоположение", "Менин жайгашкан жерим"), tint = com.example.ui.theme.KgTurquoise)
            }
        }
    }
}

private fun tariffIcon(id: String): ImageVector = when (id) {
    "minivan", "microbus" -> Icons.Default.AirportShuttle
    "child" -> Icons.Default.ChildCare
    "lady" -> Icons.Default.Woman
    "green_ev" -> Icons.Default.ElectricCar
    "courier" -> Icons.Default.Inventory2
    "sober_driver" -> Icons.Default.Key
    "cargo_15", "cargo_35" -> Icons.Default.LocalShipping
    "cargo_5", "cargo_10" -> Icons.Default.FireTruck
    "tow" -> Icons.Default.CarRepair
    "business", "premium" -> Icons.Default.Star
    "airport" -> Icons.Default.Flight
    "hourly" -> Icons.Default.Schedule
    "inva" -> Icons.Default.Accessible
    "wedding" -> Icons.Default.Favorite
    "cargo_loaders" -> Icons.Default.Groups
    else -> Icons.Default.DirectionsCar
}

private fun tariffPrice(state: KgTaxiUiState, tariff: com.example.data.model.TaxiTariff): Int {
    val priced = state.priced(tariff)
    return ((priced.baseSom + state.routeDistanceKm * priced.perKmSom) * state.selectedCity.effectiveSurge * (1 + state.appConfig.timeSurchargePercent() / 100.0)).roundToInt()
}

private fun tariffName(state: KgTaxiUiState, tariff: com.example.data.model.TaxiTariff) = when (state.language) {
    AppLanguage.RU -> tariff.nameRu
    AppLanguage.KG -> tariff.nameKg
    AppLanguage.EN -> tariff.nameEn
}

/** Tariffs in one row, four on the screen: car, name, price. [asList]: one per line with a description. */
@Composable
fun TariffStrip(state: KgTaxiUiState, onSelect: (String) -> Unit, asList: Boolean = false) {
    val tariffs = KgGeoCatalog.taxiTariffs.filter { it.id in FeatureFlags.ENABLED_TARIFF_IDS }
    if (asList) {
        Column(Modifier.fillMaxWidth().testTag("tariff_list"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            tariffs.forEach { tariff ->
                val selected = state.selectedTariffId == tariff.id
                Surface(
                    onClick = { onSelect(tariff.id) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    border = if (selected) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                    modifier = Modifier.fillMaxWidth().testTag("tariff_${tariff.id}")
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            tariffIcon(tariff.id),
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(30.dp)
                        )
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(tariffName(state, tariff), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                tariff.shownSubtitle + " · " + t("мест: ${tariff.seats}", "орун: ${tariff.seats}"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(state.displayCurrency.formatShort(tariffPrice(state, tariff)), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    }
                }
            }
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 6.dp
        val cardWidth = ((maxWidth - gap * 3) / 4).coerceIn(80.dp, 112.dp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(gap)) {
            tariffs.forEach { tariff ->
                val selected = state.selectedTariffId == tariff.id
                val price = tariffPrice(state, tariff)
                val name = tariffName(state, tariff)
                Surface(
                    onClick = { onSelect(tariff.id) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .width(cardWidth)
                        .border(
                            width = if (selected) 2.dp else 0.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .testTag("tariff_${tariff.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            tariffIcon(tariff.id),
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        Text(if (state.dropoffAddress.isBlank()) t("от ${state.displayCurrency.formatShort(price)}", "${state.displayCurrency.formatShort(price)}+") else state.displayCurrency.formatShort(price), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    }
                }
            }
        }
    }
}

// Stored in the order in Russian, like other values the driver receives.
private val ENTRANCE = Regex("^Подъезд (\\d{1,3})(, )?")

/** "Подъезд" next to the pickup address: the number goes to the start of the note for the driver. */
@Composable
fun EntranceChip(comment: String, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val number = ENTRANCE.find(comment)?.groupValues?.get(1).orEmpty()
    AssistChip(
        onClick = { open = true },
        label = {
            Text(
                if (number.isBlank()) t("Подъезд", "Подъезд") else t("Подъезд $number", "$number-подъезд"),
                maxLines = 1
            )
        },
        modifier = Modifier.testTag("pickup_entrance_chip")
    )
    if (open) {
        var draft by remember { mutableStateOf(number) }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(t("Номер подъезда", "Подъезддин номери")) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.filter(Char::isDigit).take(3) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("pickup_entrance_field")
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val rest = comment.replaceFirst(ENTRANCE, "")
                    onChange(listOf(if (draft.isBlank()) "" else "Подъезд $draft", rest).filter { it.isNotBlank() }.joinToString(", "))
                    open = false
                }) { Text(t("Готово", "Даяр")) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(t("Отмена", "Жокко чыгаруу")) } }
        )
    }
}
