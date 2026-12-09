package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.GeoPoint
import com.example.data.model.KgGeoCatalog
import com.example.i18n.t
import com.example.util.DriverWorkPrefs

/** "Мой район": move the map under the pin and choose how wide the circle is. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DriverAreaDialog(
    area: DriverWorkPrefs.Area?,
    me: GeoPoint,
    onSave: (GeoPoint, Int) -> Unit,
    onOff: () -> Unit,
    onDismiss: () -> Unit
) {
    val start = remember { area?.center ?: me }
    var center by remember { mutableStateOf(start) }
    var km by remember { mutableStateOf(area?.km ?: 3) }
    // The dialog window starts under the status bar and runs past the screen by as much: keep the buttons above that.
    val hidden = with(LocalDensity.current) { (WindowInsets.statusBars.getTop(this) + WindowInsets.navigationBars.getBottom(this)).toDp() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        DriverPageTheme {
            Surface(color = Color.White, modifier = Modifier.fillMaxSize().testTag("driver_area_dialog")) {
                Column(Modifier.fillMaxSize().padding(bottom = hidden)) {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t("Мой район", "Менин районум"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(t("Двигайте карту, чтобы круг стоял на вашем районе", "Тегерек районуңузда турушу үчүн картаны жылдырыңыз"), style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = t("Закрыть", "Жабуу")) }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        OsmMapLayer(
                            center = start,
                            centerKey = "area",
                            pins = emptyList(),
                            route = emptyList(),
                            routeColor = 0xFF2F7A5B.toInt(),
                            darkTheme = androidx.compose.material3.MaterialTheme.colorScheme.background.let { it.red * 0.3f + it.green * 0.6f + it.blue * 0.1f < 0.5f },
                            fitTo = emptyList(),
                            onTap = null,
                            zoom = ringZoom(km),
                            centerRingKm = km,
                            onCenterChanged = { center = it },
                            modifier = Modifier.fillMaxSize()
                        )
                        // The pin tip points at the middle of the circle.
                        Icon(Icons.Default.Place, contentDescription = null, tint = DriverGreen, modifier = Modifier.align(Alignment.Center).size(44.dp).offset(y = (-22).dp))
                    }
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(t("Заказы приходят, когда вы и пассажир внутри круга", "Сиз жана жүргүнчү тегеректин ичинде болгондо буйрутма келет"), style = MaterialTheme.typography.bodyMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1, 3, 5, 10).forEach { v ->
                                DriverChoiceChip("$v ${t("км", "км")}", km == v, { km = v }, Modifier.testTag("area_km_$v"))
                            }
                        }
                        if (KgGeoCatalog.haversineKm(me, center) > km) Text(
                            t("Вы сейчас не в этом круге — заказы придут, когда будете внутри.", "Азыр бул тегеректе эмессиз — ичине киргенде буйрутма келет."),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFE65100)
                        )
                        Button(
                            onClick = { onSave(center, km) },
                            colors = ButtonDefaults.buttonColors(containerColor = DriverGreen, contentColor = Color.White),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("area_save")
                        ) { Text(t("Работать в этом районе", "Ушул районда иштөө"), fontWeight = FontWeight.Bold) }
                        if (area != null) TextButton(onClick = onOff, modifier = Modifier.fillMaxWidth().testTag("area_off")) {
                            Text(t("Весь город (выключить)", "Бүт шаар (өчүрүү)"))
                        }
                    }
                }
            }
        }
    }
}
