package com.example.ui.components

import com.example.i18n.t
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.GeoPoint
import com.example.ui.theme.KgInk
import com.example.ui.theme.KgTurquoise
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Full-screen map with a pin in the middle: move the map under the pin and press "Готово".
 * Used for "Откуда" and "Куда" now that the order screen has no map.
 */
@Composable
fun MapPointPickerDialog(
    title: String,
    start: GeoPoint,
    pinColor: Color,
    onPicked: (GeoPoint) -> Unit,
    onDismiss: () -> Unit
) {
    var center by remember { mutableStateOf(start) }
    // "My location": the first tap finds the phone and moves there, the second zooms in closer, and so on.
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var gps by remember { mutableStateOf<GeoPoint?>(null) }
    var locateTaps by remember { mutableIntStateOf(0) }
    var locating by remember { mutableStateOf(false) }
    // The map covers the screen: the keyboard of the field behind it must not stay on top of it.
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    androidx.compose.runtime.LaunchedEffect(Unit) {
        focus.clearFocus(force = true)
        keyboard?.hide()
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = Color.White, modifier = Modifier.fillMaxSize().testTag("map_point_picker")) {
            Box(modifier = Modifier.fillMaxSize()) {
                OsmMapLayer(
                    center = start,
                    centerKey = "picker",
                    pins = emptyList(),
                    route = emptyList(),
                    routeColor = 0xFF0097A7.toInt(),
                    darkTheme = com.example.ui.theme.isAppDark(),
                    fitTo = emptyList(),
                    onTap = null,
                    zoom = 16.0,
                    recenterTick = locateTaps,
                    recenterZoom = locateZoom(locateTaps),
                    recenterTo = gps,
                    onCenterChanged = { center = it },
                    modifier = Modifier.fillMaxSize()
                )
                // Fixed pin in the middle of the screen (its tip points at the center).
                Icon(
                    Icons.Default.Place,
                    contentDescription = null,
                    tint = pinColor,
                    modifier = Modifier.align(Alignment.Center).size(52.dp).offset(y = (-26).dp)
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFC62828),
                    shadowElevation = 6.dp,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(12.dp).fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, fontWeight = FontWeight.Bold, color = Color.White)
                            Text(t("Двигайте карту, чтобы булавка стояла на нужном месте", "Төөнөгүч керектүү жерде турушу үчүн картаны жылдырыңыз"), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.9f))
                        }
                        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = t("Закрыть", "Жабуу"), tint = Color.White) }
                    }
                }
                SmallFloatingActionButton(
                    onClick = {
                        if (gps != null) { locateTaps++; return@SmallFloatingActionButton }
                        if (locating) return@SmallFloatingActionButton
                        locating = true
                        scope.launch {
                            val found = findPhoneLocation(context)
                            locating = false
                            if (found == null) {
                                android.widget.Toast.makeText(context, t("Не удалось определить местоположение. Включите GPS и разрешите доступ к геолокации", "Жайгашкан жерди аныктоо мүмкүн болгон жок. GPS күйгүзүп, уруксат бериңиз"), android.widget.Toast.LENGTH_LONG).show()
                            } else {
                                gps = found
                                locateTaps++
                            }
                        }
                    },
                    containerColor = Color.White,
                    contentColor = KgTurquoise,
                    shape = androidx.compose.foundation.shape.CircleShape,
                    modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 16.dp, bottom = 144.dp).testTag("map_picker_locate")
                ) {
                    if (locating) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = KgTurquoise)
                    else Icon(Icons.Default.MyLocation, contentDescription = t("Моё местоположение", "Менин жайгашкан жерим"))
                }
                Button(
                    onClick = { onPicked(center) },
                    colors = ButtonDefaults.buttonColors(containerColor = KgTurquoise, contentColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 72.dp).fillMaxWidth().height(56.dp).testTag("map_point_done")
                ) { Text(com.example.i18n.t("Готово", "Даяр"), fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** Where the phone is now, or null when there is no permission, no GPS or no answer. */
@android.annotation.SuppressLint("MissingPermission")
private suspend fun findPhoneLocation(context: android.content.Context): GeoPoint? {
    val granted = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
        androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
    if (!granted) return null
    return try {
        val fused = com.google.android.gms.location.LocationServices.getFusedLocationProviderClient(context)
        val loc = fused.getCurrentLocation(com.google.android.gms.location.Priority.PRIORITY_HIGH_ACCURACY, com.google.android.gms.tasks.CancellationTokenSource().token).await()
            ?: fused.lastLocation.await()
        loc?.let { GeoPoint(it.latitude, it.longitude) }
    } catch (_: Exception) {
        null
    }
}
