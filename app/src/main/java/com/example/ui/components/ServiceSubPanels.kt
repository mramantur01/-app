package com.example.ui.components

import com.example.i18n.t
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kgtaxi.shared.res.Res
import com.kgtaxi.shared.res.img_kg_food_hero_1795421299190
import com.kgtaxi.shared.res.img_kyrgyzstan_tour_1795421299618
import com.example.data.model.*
import com.example.i18n.KgStrings
import com.example.ui.KgTaxiUiState
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun HourlyRentalPanel(
    strings: KgStrings,
    state: KgTaxiUiState,
    onSetHours: (Int) -> Unit,
    onSelectExcursion: (ExcursionPreset) -> Unit,
    onRequestTourGuide: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Editorial Kyrgyzstan Tour Hero Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(128.dp)
                .clip(RoundedCornerShape(16.dp))
        ) {
            Image(
                painter = painterResource(Res.drawable.img_kyrgyzstan_tour_1795421299618),
                contentDescription = "Kyrgyzstan mountain excursions",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .padding(14.dp),
                contentAlignment = Alignment.BottomStart
            ) {
                Column {
                    Text(
                        text = "Почасовая аренда • 650 ${strings.currencySom}/час",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Личный водитель или готовые горные туры по КР",
                        color = Color.White.copy(alpha = 0.88f),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        // Hours Stepper
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Длительность: ${state.hourlyHours} ч", fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalIconButton(onClick = { onSetHours(state.hourlyHours - 1) }) {
                    Icon(Icons.Default.Remove, contentDescription = "Decrease hours")
                }
                Text(
                    text = "${state.hourlyHours * 650} ${strings.currencySom}",
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold
                )
                FilledTonalIconButton(onClick = { onSetHours(state.hourlyHours + 1) }) {
                    Icon(Icons.Default.Add, contentDescription = "Increase hours")
                }
            }
        }

        Text("Готовые экскурсионные маршруты", style = MaterialTheme.typography.titleSmall)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            KgGeoCatalog.excursionPresets.forEach { preset ->
                val selected = state.selectedExcursion?.id == preset.id
                Surface(
                    onClick = { onSelectExcursion(preset) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth().testTag("excursion_${preset.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = preset.title,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = preset.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${preset.priceSom} ${strings.currencySom}",
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else UberBlue
                        )
                    }
                }
            }
        }

        // AI Audio Tour Guide for Excursions (Gemini 3.8 Flash + Android TTS)
        AiTourGuideCard(
            language = state.language,
            currentTopic = state.tourGuideTopic,
            storyText = state.tourGuideText,
            isLoading = state.tourGuideLoading,
            onRequestStory = onRequestTourGuide
        )
    }
}

@Composable
fun CourierPanel(
    state: KgTaxiUiState,
    onUpdateCourier: (String, String) -> Unit,
    onAttachParcelPhoto: (String?) -> Unit
) {
    // Zero-permission Android Photo Picker (Google Play policy compliant)
    val context = LocalContext.current
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAttachParcelPhoto(uri.toString())
        }
    }

    var shot by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) shot?.let { onAttachParcelPhoto(it) }
    }
    val openCamera = {
        val dir = java.io.File(context.cacheDir, "delivery").apply { mkdirs() }
        val file = java.io.File(dir, "parcel_${System.currentTimeMillis()}.jpg")
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        shot = uri.toString()
        takePhoto.launch(uri)
    }
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) openCamera() }

    var parcelThumb by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(state.courierParcelPhotoUri) {
        val rawUri = state.courierParcelPhotoUri
        parcelThumb = if (!rawUri.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                try {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    context.contentResolver.openInputStream(Uri.parse(rawUri))?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, opts)?.asImageBitmap()
                    }
                } catch (_: Exception) {
                    null
                }
            }
        } else null
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Курьерская доставка от двери до двери", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            value = state.courierRecipient,
            onValueChange = { onUpdateCourier(it, state.courierComment) },
            label = { Text("Телефон и имя получателя") },
            placeholder = { Text("+996 555 ... • Азат") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = state.courierComment,
            onValueChange = { onUpdateCourier(state.courierRecipient, it) },
            label = { Text("Что передаём / комментарий курьеру") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        // Parcel Photo Confirmation Strip
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    val thumb = parcelThumb
                    if (thumb != null) {
                        Image(
                            bitmap = thumb,
                            contentDescription = "Фото посылки",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    } else if (!state.courierParcelPhotoUri.isNullOrBlank()) {
                        Icon(Icons.Default.CheckCircle, contentDescription = "Фото посылки прикреплено", tint = UberGreen)
                    } else {
                        Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = UberBlue)
                    }
                    Column {
                        Text(
                            text = if (state.courierParcelPhotoUri != null) "Фото посылки прикреплено" else "Фото-чек посылки",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Подтверждение состояния при отправке",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = {
                            val allowed = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) ==
                                android.content.pm.PackageManager.PERMISSION_GRANTED
                            if (allowed) openCamera() else askCamera.launch(android.Manifest.permission.CAMERA)
                        },
                        modifier = Modifier.testTag("courier_camera_button")
                    ) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = t("Снять на камеру", "Камерага тартуу"))
                    }
                    FilledTonalButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.testTag("courier_pick_photo_button")
                    ) {
                        Text(if (state.courierParcelPhotoUri != null) "Сменить" else "Выбрать")
                    }
                    if (state.courierParcelPhotoUri != null) {
                        IconButton(onClick = { onAttachParcelPhoto(null) }) {
                            Icon(Icons.Default.Delete, contentDescription = t("Удалить фото", "Сүрөттү өчүрүү"), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CargoPanel(
    strings: KgStrings,
    state: KgTaxiUiState,
    onUpdateCargo: (String, Int) -> Unit
) {
    val vehicles = listOf("Портер (до 1.5 т)", "Спринтер (до 2.5 т)", "Газель (до 3.5 т)")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Грузовое такси по Кыргызстану", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            vehicles.forEach { v ->
                FilterChip(
                    selected = state.cargoVehicle == v,
                    onClick = { onUpdateCargo(v, state.cargoLoaders) },
                    label = { Text(v) }
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Грузчики (+350 ${strings.currencySom} / чел): ${state.cargoLoaders}", fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalIconButton(onClick = { onUpdateCargo(state.cargoVehicle, state.cargoLoaders - 1) }) {
                    Icon(Icons.Default.Remove, contentDescription = "Fewer loaders")
                }
                FilledTonalIconButton(onClick = { onUpdateCargo(state.cargoVehicle, state.cargoLoaders + 1) }) {
                    Icon(Icons.Default.Add, contentDescription = "More loaders")
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun IntercitySeatPickerPanel(
    strings: KgStrings,
    state: KgTaxiUiState,
    onSelectRoute: (IntercityRoute) -> Unit,
    onSetDeparture: (Long?) -> Unit,
    onToggleSeat: (Int) -> Unit,
    onRequestTourGuide: (String) -> Unit,
    onOptions: ((IntercityOptions) -> IntercityOptions) -> Unit,
    onSeatCount: (Int) -> Unit
) {
    val opts = state.intercityOptions
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val cur = state.selectedIntercityRoute
        // "From" is the pickup card on top; here only the destination.
        androidx.compose.runtime.LaunchedEffect(state.pickupPoint) {
            val from = com.example.data.model.pickupTown(state.pickupPoint) ?: return@LaunchedEffect
            if (from == cur.fromCity) return@LaunchedEffect
            val to = if (from != cur.toCity) cur.toCity else if (from == "Бишкек") "Ош" else "Бишкек"
            onSelectRoute(KgGeoCatalog.routeFor(from, to))
        }
        com.example.ui.screens.CityField(t("Куда поедем", "Кайда барабыз"), cur.toCity, cur.toCity, "order_to", card = true) { name ->
            if (name.isNotBlank() && name != cur.fromCity) onSelectRoute(KgGeoCatalog.routeFor(cur.fromCity, name))
        }
        Text(t("${state.pricedRoute(cur).seatPriceSom} сом за место", "бир орун ${state.pricedRoute(cur).seatPriceSom} сом"), fontWeight = FontWeight.Bold)

        IntercityDeparturePicker(
            departureMillis = state.intercityDepartureMillis,
            onSetDeparture = onSetDeparture
        )

        IntercityCarAndMode(state, onOptions, onSeatCount)

        // Seat picker: how many seats and which ones.
        Text(t("Выберите места (${state.selectedIntercitySeats.size})", "Орундарды тандаңыз (${state.selectedIntercitySeats.size})"), style = MaterialTheme.typography.titleSmall)
        Text(
            if (opts.wholeCabin) t("Весь салон ваш: все места заняты вами.", "Бүт салон сизге: бардык орун сизде.")
            else t("Нажмите на свободные места. Серые заняты другими пассажирами.", "Бош орундарды басыңыз. Боз орундар башка жүргүнчүлөрдүн."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = t("ПЕРЕДНЯЯ ЧАСТЬ САЛОНА", "САЛОНДУН АЛДЫҢКЫ БӨЛҮГҮ"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Row 1: Driver + Front Seat #1
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 110.dp, height = 56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Default.DirectionsCar, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(t("Водитель", "Айдоочу"), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    SeatBox(
                        seatNumber = 1,
                        label = t("Спереди\n+${state.selectedIntercityRoute.frontSeatExtraSom} сом", "Алдыда\n+${state.selectedIntercityRoute.frontSeatExtraSom} сом"),
                        occupied = 1 in state.occupiedIntercitySeats,
                        selected = 1 in state.selectedIntercitySeats,
                        onClick = { onToggleSeat(1) },
                        modifier = Modifier.width(136.dp)
                    )
                }

                // Row 2: Seats 2, 3, 4
                Text(
                    text = if (opts.car7) t("ВТОРОЙ РЯД", "ЭКИНЧИ КАТАР") else t("ЗАДНИЙ РЯД", "АРТКЫ КАТАР"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf(2, 3, 4).forEach { seat ->
                        SeatBox(
                            seatNumber = seat,
                            label = t("Место $seat\n${seatSide(seat, false)}", "Орун $seat\n${seatSide(seat, true)}"),
                            occupied = seat in state.occupiedIntercitySeats,
                            selected = seat in state.selectedIntercitySeats,
                            onClick = { onToggleSeat(seat) },
                            modifier = Modifier.width(84.dp)
                        )
                    }
                }

                // Row 3: Seats 5, 6, 7 (a four-seat car has none)
                if (opts.car7) Text(
                    text = t("ТРЕТИЙ РЯД", "ҮЧҮНЧҮ КАТАР"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (opts.car7) Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf(5, 6, 7).forEach { seat ->
                        SeatBox(
                            seatNumber = seat,
                            label = t("Место $seat\n${seatSide(seat, false)}", "Орун $seat\n${seatSide(seat, true)}"),
                            occupied = seat in state.occupiedIntercitySeats,
                            selected = seat in state.selectedIntercitySeats,
                            onClick = { onToggleSeat(seat) },
                            modifier = Modifier.width(84.dp)
                        )
                    }
                }

                // Legend
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    LegendDot(UberBlue, t("Выбрано", "Тандалды"))
                    LegendDot(MaterialTheme.colorScheme.surface, t("Свободно", "Бош"))
                    LegendDot(MaterialTheme.colorScheme.outline, t("Занято", "Бош эмес"))
                }
            }
        }

        IntercityPriceAndWishes(state, onOptions)

        // Mountain pass statuses are sample data for now: shown only in demo builds.
        if (com.example.FeatureFlags.DEMO_EXTRAS) {
            MountainPassesStatusCard(passes = state.mountainPasses)
        }

        // AI guide moved to the passenger home screen (under the map).
        if (com.example.FeatureFlags.DEMO_EXTRAS) AiTourGuideCard(
            language = state.language,
            currentTopic = state.tourGuideTopic,
            storyText = state.tourGuideText,
            isLoading = state.tourGuideLoading,
            onRequestStory = onRequestTourGuide
        )
    }
}

/** Side of a seat in its row, as the passenger sees it facing forward. */
private fun seatSide(seat: Int, kg: Boolean): String = when (seat) {
    2, 5 -> if (kg) "сол жакта" else "слева"
    3, 6 -> if (kg) "ортодо" else "в центре"
    else -> if (kg) "оң жакта" else "справа"
}

/** Full name of a seat for the price lines: row and side. */
private fun seatFullName(seat: Int, car7: Boolean): String = when {
    seat == 1 -> t("Спереди, рядом с водителем", "Алдыда, айдоочунун жанында")
    !car7 -> t("Сзади ${seatSide(seat, false)}", "Артта ${seatSide(seat, true)}")
    seat <= 4 -> t("2-й ряд ${seatSide(seat, false)}", "2-катар ${seatSide(seat, true)}")
    else -> t("3-й ряд ${seatSide(seat, false)}", "3-катар ${seatSide(seat, true)}")
}

/** Car (4 or 7 seats), seats or the whole cabin, and how many people ride. */
@Composable
private fun IntercityCarAndMode(state: KgTaxiUiState, onOptions: ((IntercityOptions) -> IntercityOptions) -> Unit, onSeatCount: (Int) -> Unit) {
    val o = state.intercityOptions
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(t("Какая машина", "Кандай унаа"), style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilterChip(selected = !o.car7, onClick = { onOptions { it.copy(car7 = false) } }, modifier = Modifier.weight(1f).testTag("intercity_car4"),
                label = { Text(t("4-местная (седан)", "4 орундуу (седан)"), maxLines = 1) })
            FilterChip(selected = o.car7, onClick = { onOptions { it.copy(car7 = true) } }, modifier = Modifier.weight(1f).testTag("intercity_car7"),
                label = { Text(t("7-местная (минивэн)", "7 орундуу (минивэн)"), maxLines = 1) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilterChip(selected = !o.wholeCabin, onClick = { onOptions { it.copy(wholeCabin = false) } }, modifier = Modifier.weight(1f).testTag("intercity_mode_seats"),
                label = { Text(t("Места", "Орундар")) })
            FilterChip(selected = o.wholeCabin, onClick = { onOptions { it.copy(wholeCabin = true) } }, enabled = state.occupiedIntercitySeats.isEmpty(), modifier = Modifier.weight(1f).testTag("intercity_mode_whole"),
                label = { Text(t("Весь салон", "Бүт салон")) })
        }
        val people = if (o.wholeCabin) o.people else state.selectedIntercitySeats.size
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
        ) {
            Text(t("Сколько человек: $people", "Канча адам: $people"), fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalIconButton(onClick = { if (o.wholeCabin) onOptions { it.copy(people = it.people - 1) } else onSeatCount(people - 1) }, modifier = Modifier.testTag("intercity_people_minus")) {
                    Icon(Icons.Default.Remove, contentDescription = "Fewer people")
                }
                FilledTonalIconButton(onClick = { if (o.wholeCabin) onOptions { it.copy(people = it.people + 1) } else onSeatCount(people + 1) }, modifier = Modifier.testTag("intercity_people_plus")) {
                    Icon(Icons.Default.Add, contentDescription = "More people")
                }
            }
        }
    }
}

/** The passenger's own price (inside a fair range) and small wishes for the driver. */
@Composable
private fun IntercityPriceAndWishes(state: KgTaxiUiState, onOptions: ((IntercityOptions) -> IntercityOptions) -> Unit) {
    val o = state.intercityOptions
    val route = state.pricedRoute(state.selectedIntercityRoute)
    val seats = state.selectedIntercitySeats
    val allowed = o.allowed(route, seats)
    val unit = o.ownPriceSom ?: o.recommendedUnit(route, seats)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (o.wholeCabin) t("Ваша цена за весь салон", "Бүт салон үчүн сиздин баа") else t("Ваша цена за одно место", "Бир орун үчүн сиздин баа"), style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            value = o.ownPriceSom?.toString() ?: "",
            onValueChange = { v -> onOptions { it.copy(ownPriceSom = v.filter(Char::isDigit).take(6).toIntOrNull()) } },
            placeholder = { Text("${o.recommendedUnit(route, seats)}") },
            suffix = { Text(if (o.wholeCabin) t("сом за салон", "сом салон үчүн") else t("сом за место", "сом бир орун үчүн")) },
            singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag("intercity_own_price")
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(onClick = { onOptions { it.copy(ownPriceSom = (unit - 50).coerceIn(allowed)) } }, label = { Text("− 50") })
            AssistChip(onClick = { onOptions { it.copy(ownPriceSom = null) } }, label = { Text(t("Рекомендуемая", "Сунушталган")) })
            AssistChip(onClick = { onOptions { it.copy(ownPriceSom = (unit + 50).coerceIn(allowed)) } }, label = { Text("+ 50") })
        }
        val own = o.ownPriceSom
        if (own != null && own !in allowed) Text(
            t("Так нельзя: можно от ${allowed.first} до ${allowed.last} сом. Сейчас берём ${own.coerceIn(allowed)} сом.", "Мындай болбойт: ${allowed.first}дан ${allowed.last}го чейин. Азыр ${own.coerceIn(allowed)} сом алабыз."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error
        )
        Text(
            t("Рекомендуем ${o.recommendedUnit(route, seats)} сом. Можно от ${allowed.first} до ${allowed.last}. Водители видят вашу цену и соглашаются.",
                "Сунуш: ${o.recommendedUnit(route, seats)} сом. ${allowed.first}дан ${allowed.last}го чейин болот. Айдоочулар баанызды көрүп, макул болушат."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // What is being paid: one line per seat and the total.
        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(14.dp).testTag("intercity_price_lines"),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (!o.wholeCabin) seats.sorted().forEach { seat ->
                val price = o.ownPriceSom?.coerceIn(allowed) ?: (route.seatPriceSom + if (seat == 1) route.frontSeatExtraSom else 0)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(seatFullName(seat, o.car7))
                    Text("$price ${t("сом", "сом")}")
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    if (o.wholeCabin) t("Весь салон, ${o.people} чел.", "Бүт салон, ${o.people} адам") else t("Итого, ${seats.size} чел.", "Бардыгы, ${seats.size} адам"),
                    fontWeight = FontWeight.Bold
                )
                Text("${o.total(route, seats)} ${t("сом", "сом")}", fontWeight = FontWeight.Bold)
            }
        }

        Text(t("Дополнительно", "Кошумча"), style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
        ) {
            Text(t("Багаж: ${o.luggage}", "Жүк: ${o.luggage}"), fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalIconButton(onClick = { onOptions { it.copy(luggage = it.luggage - 1) } }) { Icon(Icons.Default.Remove, contentDescription = "Less luggage") }
                FilledTonalIconButton(onClick = { onOptions { it.copy(luggage = it.luggage + 1) } }) { Icon(Icons.Default.Add, contentDescription = "More luggage") }
            }
        }
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = o.childSeat, onClick = { onOptions { it.copy(childSeat = !it.childSeat) } }, label = { Text(t("Детское кресло", "Балдар отургучу")) })
            FilterChip(selected = o.pet, onClick = { onOptions { it.copy(pet = !it.pet) } }, label = { Text(t("С животным", "Жаныбар менен")) })
            FilterChip(selected = o.doorPickup, onClick = { onOptions { it.copy(doorPickup = !it.doorPickup) } }, label = { Text(t("Заберите у двери", "Эшиктен алыңыз")) })
            FilterChip(selected = o.noSmoking, onClick = { onOptions { it.copy(noSmoking = !it.noSmoking) } }, label = { Text(t("Не курить", "Тамеки чекпеңиз")) })
            FilterChip(selected = o.airCon, onClick = { onOptions { it.copy(airCon = !it.airCon) } }, label = { Text(t("Кондиционер", "Кондиционер")) })
            if (o.wholeCabin) FilterChip(selected = o.allowCompany, onClick = { onOptions { it.copy(allowCompany = !it.allowCompany) } }, label = { Text(t("Можно подсадить попутчиков", "Жолдошторду алууга болот")) })
        }
    }
}

/** "Когда ехать": now, or any date (calendar) and time (clock), up to 14 days ahead. */
@Composable
private fun IntercityDeparturePicker(
    departureMillis: Long?,
    onSetDeparture: (Long?) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val now = System.currentTimeMillis()
    val earliest = now + 30 * 60_000L
    val latest = now + 14L * 24 * 60 * 60_000L - 60 * 60_000L
    // What the dialogs open with: the chosen time, or tomorrow at 8:00.
    fun current(): java.util.Calendar = java.util.Calendar.getInstance().apply {
        timeInMillis = departureMillis ?: com.example.util.departureMillis(1, 8, now)
    }
    fun choose(c: java.util.Calendar) {
        if (c.timeInMillis < earliest) android.widget.Toast.makeText(context, t("Выберите время минимум через 30 минут", "Кеминде 30 мүнөттөн кийинки убакытты тандаңыз"), android.widget.Toast.LENGTH_LONG).show()
        else onSetDeparture(c.timeInMillis.coerceAtMost(latest))
    }
    fun pickTime(c: java.util.Calendar) {
        android.app.TimePickerDialog(context, { _, h, min ->
            c.set(java.util.Calendar.HOUR_OF_DAY, h); c.set(java.util.Calendar.MINUTE, min); choose(c)
        }, c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE), true).show()
    }
    fun pickDate() {
        val c = current()
        android.app.DatePickerDialog(context, { _, y, m, d -> c.set(y, m, d); choose(c) },
            c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH), c.get(java.util.Calendar.DAY_OF_MONTH))
            .apply { datePicker.minDate = now - 1000; datePicker.maxDate = latest }
            .show()
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(t("Когда ехать", "Качан жөнөйбүз"), style = MaterialTheme.typography.titleSmall)
        FilterChip(
            selected = departureMillis == null,
            onClick = { onSetDeparture(null) },
            label = { Text(t("Сейчас", "Азыр")) },
            modifier = Modifier.testTag("intercity_when_now")
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = ::pickDate, modifier = Modifier.weight(1f).testTag("intercity_date")) {
                Text(departureMillis?.let { com.example.util.dayMonth(it) } ?: t("Выбрать дату", "Күндү тандоо"))
            }
            OutlinedButton(onClick = { pickTime(current()) }, modifier = Modifier.weight(1f).testTag("intercity_time")) {
                Text(departureMillis?.let { java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(it) } ?: t("Выбрать время", "Убакытты тандоо"))
            }
        }
        Text(
            if (departureMillis != null) t("Предзаказ на ${com.example.util.formatDeparture(departureMillis)}. Водители увидят его заранее, вы получите уведомление, когда кто-то возьмёт заказ.", "Алдын ала буйрутма: ${com.example.util.formatDeparture(departureMillis)}. Айдоочулар аны алдын ала көрөт, кимдир бирөө алганда билдирүү келет.")
            else t("Ищем водителя прямо сейчас.", "Айдоочуну азыр эле издейбиз."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SeatBox(
    seatNumber: Int,
    label: String,
    occupied: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = when {
        occupied -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        selected -> UberBlue
        else -> MaterialTheme.colorScheme.surface
    }
    val fg = when {
        occupied -> MaterialTheme.colorScheme.onSurfaceVariant
        selected -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    Box(
        modifier = modifier
            .height(58.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) UberBlue else MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(enabled = !occupied) { onClick() }
            .padding(horizontal = 6.dp)
            .testTag("intercity_seat_$seatNumber"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (occupied) "Занято" else label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 2
        )
    }
}

@Composable
private fun LegendDot(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color)
                .border(0.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(3.dp))
        )
        Text(text, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun FoodDeliveryPanel(
    strings: KgStrings,
    state: KgTaxiUiState,
    onSelectVenue: (String) -> Unit,
    onAddFood: (FoodVenue, FoodMenuItem) -> Unit,
    onRemoveFood: (String) -> Unit
) {
    val filteredVenues = KgGeoCatalog.foodVenues.filter {
        it.rating >= state.filterMinRating && it.priceLevel <= state.filterMaxPriceLevel
    }.ifEmpty { KgGeoCatalog.foodVenues }
    val activeVenue = filteredVenues.firstOrNull { it.id == state.selectedVenueId } ?: filteredVenues.first()

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Editorial Kyrgyz Food Hero Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .clip(RoundedCornerShape(16.dp))
        ) {
            Image(
                painter = painterResource(Res.drawable.img_kg_food_hero_1795421299190),
                contentDescription = "Kyrgyz food delivery",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(14.dp),
                contentAlignment = Alignment.BottomStart
            ) {
                Column {
                    Text(
                        text = "KG Eats • Доставка из любимых заведений",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (state.profile.kgOneActive) "KG One активен: бесплатная доставка 0 сом!" else "Доставка от 20 мин • Бесплатно с KG One",
                        color = if (state.profile.kgOneActive) UberGreenDark else Color.White.copy(alpha = 0.9f),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Venues Carousel
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            filteredVenues.forEach { venue ->
                val selected = venue.id == activeVenue.id
                Surface(
                    onClick = { onSelectVenue(venue.id) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.testTag("venue_${venue.id}")
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            text = venue.name,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "★ ${venue.rating} (${venue.reviewCount}) • ${venue.deliveryMin} мин",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Menu Items
        activeVenue.menu.forEach { item ->
            val qty = state.foodCart.firstOrNull { it.item.id == item.id }?.quantity ?: 0
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.name, fontWeight = FontWeight.Bold)
                        Text(
                            text = item.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${item.priceSom} ${strings.currencySom} • ${item.weightGrams} г",
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            color = UberBlue,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (qty > 0) {
                            IconButton(onClick = { onRemoveFood(item.id) }) {
                                Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Remove")
                            }
                            Text("$qty", fontWeight = FontWeight.Bold)
                        }
                        IconButton(
                            onClick = { onAddFood(activeVenue, item) },
                            modifier = Modifier.testTag("add_food_${item.id}")
                        ) {
                            Icon(Icons.Default.AddCircle, contentDescription = "Add", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }

        if (state.foodCart.isNotEmpty()) {
            val count = state.foodCart.sumOf { it.quantity }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = UberGreen.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "В корзине: $count поз. • Нажмите «${strings.orderRide}» ниже для оформления",
                    color = UberGreen,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}
