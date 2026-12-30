package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.GeoPoint
import com.example.i18n.t
import com.example.ui.theme.KgInk
import com.example.ui.theme.KgTurquoise
import com.example.util.LocationAndVoiceHelper
import com.example.util.MyData
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** Where the car comes. The first order explains once what to do with the pin. */
@Composable
fun PickupPointDialog(start: GeoPoint, onPicked: (GeoPoint) -> Unit, onDismiss: () -> Unit) = MapPointPickerDialog(
    title = t("Откуда", "Кайдан"),
    note = t("Заберём вас отсюда", "Сизди ушул жерден алып кетебиз"),
    start = start,
    pinColor = KgTurquoise,
    onPicked = onPicked,
    onDismiss = onDismiss,
    lesson = true
)

/**
 * Full-screen map with a pin in the middle: the map moves under the pin.
 * While it moves the pin is up and nothing can be chosen; when it stops, the address of the place is below.
 */
@Composable
fun MapPointPickerDialog(
    title: String,
    /** What happens at this place, over the pin. */
    note: String,
    start: GeoPoint,
    pinColor: Color,
    onPicked: (GeoPoint) -> Unit,
    onDismiss: () -> Unit,
    lesson: Boolean = false
) {
    var center by remember { mutableStateOf(start) }
    var moving by remember { mutableStateOf(false) }
    // "My location": the first tap finds the phone and moves there, the second zooms in closer, and so on.
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var gps by remember { mutableStateOf<GeoPoint?>(null) }
    var locateTaps by remember { mutableIntStateOf(0) }
    var locating by remember { mutableStateOf(false) }
    var learning by remember { mutableStateOf(lesson && !MyData.knowsPin(context)) }
    var address by remember { mutableStateOf<String?>(null) }
    // On bad internet the address may never come: the place can be chosen without it.
    var waitedEnough by remember { mutableStateOf(false) }
    LaunchedEffect(center, moving) {
        address = null
        waitedEnough = false
        if (moving) return@LaunchedEffect
        launch { delay(3_000); waitedEnough = true }
        address = LocationAndVoiceHelper.addressOf(context, center)
    }
    // The map covers the screen: the keyboard of the field behind it must not stay on top of it.
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(Unit) {
        focus.clearFocus(force = true)
        keyboard?.hide()
    }
    // The window starts under the clock but is as tall as the whole screen: its lower end is hidden by that much and by the phone's buttons.
    val hidden = WindowInsets.systemBars.asPaddingValues().let { it.calculateTopPadding() + it.calculateBottomPadding() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize().testTag("map_point_picker")) {
            var page by remember { mutableIntStateOf(0) }
            var panel by remember { mutableIntStateOf(0) }
            var lessonHeight by remember { mutableIntStateOf(0) }
            val lessonGap = with(LocalDensity.current) { 24.dp.roundToPx() }
            val pinTop = with(LocalDensity.current) { 88.dp.roundToPx() }
            Box(modifier = Modifier.fillMaxSize().onSizeChanged { page = it.height }) {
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
                    onCenterChanged = { center = it; moving = false },
                    onMoving = { moving = true },
                    creditBottom = with(LocalDensity.current) { panel.toDp() },
                    modifier = Modifier.fillMaxSize()
                )
                SmallFloatingActionButton(
                    onClick = onDismiss,
                    containerColor = Color.White,
                    contentColor = KgInk,
                    shape = CircleShape,
                    modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(12.dp).testTag("map_picker_back")
                ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t("Назад", "Артка")) }
                Column(Modifier.align(Alignment.BottomCenter)) {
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
                        shape = CircleShape,
                        modifier = Modifier.align(Alignment.End).padding(end = 16.dp, bottom = 12.dp).testTag("map_picker_locate")
                    ) {
                        if (locating) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = KgTurquoise)
                        else Icon(Icons.Default.MyLocation, contentDescription = t("Моё местоположение", "Менин жайгашкан жерим"))
                    }
                    PlacePanel(
                        title = title,
                        address = address.takeUnless { moving },
                        color = pinColor,
                        ready = !moving && (address != null || waitedEnough),
                        onChoose = { onPicked(center) },
                        hidden = hidden,
                        modifier = Modifier.onSizeChanged { panel = it.height }
                    )
                }
                if (learning) Box(
                    // The map under the lesson does not move.
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.66f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                )
                StandingPin(pinColor, moving = moving && !learning)
                if (learning) {
                    PinRing()
                    // Under the pin, or over it (without the arrows) on a small phone, where the panel leaves no room there.
                    var under by remember { mutableStateOf(true) }
                    LaunchedEffect(page, panel, lessonHeight) {
                        if (page > 0 && panel > 0 && page / 2 - panel < lessonHeight + lessonGap) under = false
                    }
                    PinLesson(
                        arrows = under,
                        onUnderstood = { learning = false; MyData.setKnowsPin(context) },
                        modifier = Modifier.align(Alignment.Center).onSizeChanged { lessonHeight = it.height }.offset { IntOffset(0, if (under) lessonHeight / 2 + lessonGap else -lessonHeight / 2 - pinTop) }
                    )
                } else if (!moving) PinNote(note)
            }
        }
    }
}

/** The address of the place under the pin and the button that takes it. */
@Composable
private fun PlacePanel(title: String, address: String?, color: Color, ready: Boolean, onChoose: () -> Unit, hidden: androidx.compose.ui.unit.Dp, modifier: Modifier) {
    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 12.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp + hidden)) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp).background(MaterialTheme.colorScheme.outlineVariant, CircleShape))
            Spacer(Modifier.height(12.dp))
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(14.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(5.dp).background(Color.White, CircleShape))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            address ?: t("Определяем адрес…", "Дарек аныкталууда…"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (address == null) 0.5f else 1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("map_point_address")
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onChoose,
                enabled = ready,
                colors = ButtonDefaults.buttonColors(
                    containerColor = KgTurquoise, contentColor = Color.White,
                    disabledContainerColor = KgTurquoise.copy(alpha = 0.35f), disabledContentColor = Color.White
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(56.dp).testTag("map_point_done")
            ) { Text(t("Выбрать это место", "Ушул жерди тандоо"), fontWeight = FontWeight.Bold) }
        }
    }
}

/** Where the phone is now, or null when there is no permission, no GPS or no answer. */
@android.annotation.SuppressLint("MissingPermission")
internal suspend fun findPhoneLocation(context: android.content.Context): GeoPoint? {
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
