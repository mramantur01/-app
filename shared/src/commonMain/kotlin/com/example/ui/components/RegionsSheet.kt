package com.example.ui.components

import com.example.i18n.t
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.KgSettlements
import com.example.data.model.SettlementType
import com.example.ui.theme.KgTurquoise
import com.example.ui.theme.KgTurquoiseDark

/** Read-only chip with the city detected by GPS; tap opens the list of regions and cities. */
@Composable
fun DetectedCityChip(cityName: String, modifier: Modifier = Modifier, onMap: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    AssistChip(
        onClick = { open = true },
        label = { Text(cityName, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp), tint = if (onMap) KgTurquoiseDark else com.example.ui.theme.tealInk) },
        colors = if (onMap) AssistChipDefaults.assistChipColors(containerColor = androidx.compose.ui.graphics.Color.White, labelColor = androidx.compose.ui.graphics.Color(0xFF1F2D30)) else AssistChipDefaults.assistChipColors(),
        elevation = if (onMap) AssistChipDefaults.assistChipElevation(elevation = 4.dp) else null,
        modifier = modifier.testTag("detected_city_chip")
    )
    if (open) RegionsSheet(currentCity = cityName, onDismiss = { open = false })
}

/** All regions, districts, cities and urban-type settlements of Kyrgyzstan (view only). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegionsSheet(currentCity: String, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var openRegion by remember { mutableStateOf<String?>(KgSettlements.byName(currentCity)?.region) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Text(t("Регионы и города", "Аймактар жана шаарлар"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
            Surface(shape = RoundedCornerShape(14.dp), color = KgTurquoise.copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.MyLocation, contentDescription = null, tint = com.example.ui.theme.tealInk)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(t("Вы здесь: $currentCity", "Сиз бул жердесиз: $currentCity"), fontWeight = FontWeight.Bold)
                        Text(
                            t("Город определяется автоматически по геолокации телефона — заказы и водители рядом с вами.", "Шаар телефондун геолокациясы боюнча өзү аныкталат — буйрутмалар жана айдоочулар жаныңызда."),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(t("Поиск: город, район, село", "Издөө: шаар, район, айыл")) },
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).testTag("regions_search")
            )
            val q = query.trim()
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
                if (q.isNotEmpty()) {
                    val found = KgSettlements.all.filter {
                        it.name.contains(q, ignoreCase = true) || it.district.contains(q, ignoreCase = true) || it.region.contains(q, ignoreCase = true)
                    }
                    if (found.isEmpty()) item { Text(t("Ничего не найдено", "Эч нерсе табылган жок"), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    items(found) { s -> SettlementRow(s.name, typeLabel(s.type, s.districtCenter), "${com.example.i18n.regionShown(s.region)}${if (s.district.isNotBlank()) " • ${s.district}" else ""}", s.name == currentCity) }
                } else {
                    // One flat list of all cities and villages, the current one first, then A to Я.
                    val flat = KgSettlements.all.sortedWith(compareBy({ it.name != currentCity }, { it.name }))
                    items(flat) { s -> SettlementRow(s.name, typeLabel(s.type, s.districtCenter), com.example.i18n.regionShown(s.region), s.name == currentCity) }
                }
            }
        }
    }
}

private fun typeLabel(t: SettlementType, dc: Boolean): String {
    val type = com.example.i18n.settlementTypeShown(t.label)
    return if (dc && t != SettlementType.DISTRICT_CENTER) t("$type, районный центр", "$type, район борбору") else type
}

@Composable
private fun SettlementRow(name: String, type: String, place: String, current: Boolean) {
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (current) Icons.Default.MyLocation else Icons.Default.Place,
            contentDescription = null,
            tint = if (current) KgTurquoiseDark else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(if (current) t("$name — вы здесь", "$name — сиз бул жердесиз") else name, fontWeight = if (current) FontWeight.Bold else FontWeight.Normal)
            Text(listOf(type, place).filter { it.isNotBlank() }.joinToString(" • "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}


/** All cities and villages in one list with a search box (for the passenger home page). */
@Composable
fun RegionsBrowser(currentCity: String) {
    var query by remember { mutableStateOf("") }
    var showAll by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().testTag("regions_browser")) {
        Text(
            t("Вы здесь: $currentCity — город определяется по геолокации.", "Сиз бул жердесиз: $currentCity — шаар геолокация боюнча аныкталат."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(t("Поиск: город, район, село", "Издөө: шаар, район, айыл")) },
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        )
        val q = query.trim()
        val list = KgSettlements.all
            .filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) || it.district.contains(q, ignoreCase = true) || it.region.contains(q, ignoreCase = true) }
            .sortedWith(compareBy({ it.name != currentCity }, { it.name }))
        val shown = if (q.isEmpty() && !showAll) list.take(30) else list
        shown.forEach { st -> SettlementRow(st.name, typeLabel(st.type, st.districtCenter), com.example.i18n.regionShown(st.region), st.name == currentCity) }
        if (q.isEmpty() && !showAll && list.size > shown.size) {
            TextButton(onClick = { showAll = true }) { Text(t("Показать все (${list.size})", "Баарын көрсөтүү (${list.size})")) }
        }
        if (list.isEmpty()) Text(t("Ничего не найдено", "Эч нерсе табылган жок"), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
