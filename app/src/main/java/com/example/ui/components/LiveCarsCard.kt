package com.example.ui.components

import com.example.i18n.t
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firebase.DriverLocation
import com.example.data.firebase.DriverLocationRepository
import com.example.data.model.GeoPoint
import kotlinx.coroutines.delay

private const val FREE_COLOR = 0xFF05944F.toInt()
private const val BUSY_COLOR = 0xFFE65100.toInt()

/** Owner / dispatcher: where the cars on the line are right now, by city. */
@Composable
fun LiveCarsCard(darkTheme: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repo = remember { DriverLocationRepository(context) }
    val all by remember { repo.observeAll() }.collectAsState(initial = emptyList<DriverLocation>())
    // Re-check staleness even when nothing new arrives.
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = System.currentTimeMillis()
        }
    }
    val online = all.filter { maxOf(now, System.currentTimeMillis()) - it.updatedAtMillis < DriverLocationRepository.STALE_AFTER_MS }
    var city by remember { mutableStateOf("") }
    val byCity = online.groupingBy { it.city }.eachCount().toList().sortedByDescending { it.second }
    val shown = online.filter { city.isBlank() || it.city == city }

    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = modifier.fillMaxWidth().testTag("live_cars_card")) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Машины на линии: ${online.size}", "Линиядагы унаалар: ${online.size}"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(
                "Свободны: ${online.count { !it.busy }} • на заказе: ${online.count { it.busy }}",
                style = MaterialTheme.typography.bodySmall
            )
            if (byCity.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = city.isBlank(), onClick = { city = "" }, label = { Text(t("Все (${online.size})", "Баары (${online.size})")) })
                    byCity.forEach { (name, count) ->
                        FilterChip(selected = city == name, onClick = { city = name }, label = { Text("$name ($count)") })
                    }
                }
            }
            if (shown.isEmpty()) {
                Text(t("Сейчас никого нет на линии.", "Азыр линияда эч ким жок."), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val center = GeoPoint(shown.map { it.lat }.average(), shown.map { it.lng }.average())
                OsmMapLayer(
                    center = center,
                    centerKey = "fleet_$city",
                    pins = shown.map {
                        OsmPin(GeoPoint(it.lat, it.lng), "", if (it.busy) BUSY_COLOR else FREE_COLOR, "${it.name} • ${it.plate}", small = true)
                    },
                    route = emptyList(),
                    routeColor = FREE_COLOR,
                    darkTheme = darkTheme,
                    fitTo = emptyList(),
                    onTap = null,
                    zoom = if (city.isBlank() && byCity.size > 1) 7.0 else 13.0,
                    modifier = Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(14.dp))
                )
                shown.take(30).forEach {
                    Text(
                        "${if (it.busy) "На заказе" else "Свободен"} • ${it.name} • ${it.car} ${it.plate} • ${it.city}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}
