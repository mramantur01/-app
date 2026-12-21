package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firebase.SharedRide
import com.example.data.model.SharedTrip
import com.example.i18n.t

/** Time to departure in words: «через 2 ч 15 мин», or that the car sets off soon. */
internal fun untilDeparture(at: Long?, now: Long = System.currentTimeMillis()): String? {
    val left = (at ?: return null) - now
    return when {
        left <= 0 -> t("время выезда пришло", "чыгуу убактысы келди")
        left < 30 * 60_000L -> t("скоро выезжаем", "жакында чыгабыз")
        left < 60 * 60_000L -> t("выезд через ${left / 60_000} мин", "${left / 60_000} мүнөттөн кийин чыгабыз")
        else -> t("выезд через ${left / 3_600_000} ч ${left % 3_600_000 / 60_000} мин", "${left / 3_600_000} саат ${left % 3_600_000 / 60_000} мүнөттөн кийин чыгабыз")
    }
}

/** The cabin of the car, as on the trip pages: my seats are blue («Вы»), the others' grey, the rest free. */
@Composable
internal fun SeatScheme(mine: Int, others: Int, total: Int = SharedTrip.SEATS) {
    val mySeats = (1..mine.coerceAtMost(total)).toSet()
    TripSeatMap(
        total = total,
        taken = ((mine + 1)..(mine + others).coerceAtMost(total)).toSet(),
        selected = mySeats,
        names = mySeats.associateWith { t("Вы", "Сиз") }
    )
}

/** What a booked pre-order shows: the trip, the driver, how full the car is. */
@Composable
internal fun BookedTripContent(r: SharedRide) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val mine = r.seats ?: 1
    val taken = (r.carSeatsTaken ?: mine).coerceIn(mine, SharedTrip.SEATS)
    val free = SharedTrip.SEATS - taken
    var gallery by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (gallery && r.driverId != null) CarGalleryDialog(r.driverId, onDismiss = { gallery = false })
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("booked_trip_details")) {
        untilDeparture(r.scheduledAtMillis)?.let { Text(it, color = Color(0xFF00838F), fontWeight = FontWeight.Bold) }
        Text(t("Вы забронировали: $mine мест.", "Сиз брондодуңуз: $mine орун"))
        Text("${r.driverName.orEmpty()} • ${r.driverCar.orEmpty()} ${r.driverPlate.orEmpty()}".trim(' ', '•'), fontWeight = FontWeight.SemiBold)
        if (r.driverId != null) OutlinedButton(onClick = { gallery = true }, modifier = Modifier.fillMaxWidth().testTag("booked_car_photos")) { Text(t("Фото машины", "Унаанын сүрөттөрү")) }
        SeatScheme(mine, taken - mine)
        Text(
            if (free == 0) t("Машина заполнена, скоро выезжаем.", "Унаа толду, жакында чыгабыз.")
            else t("В машине занято $taken из ${SharedTrip.SEATS}, свободно $free.", "Унаада $taken / ${SharedTrip.SEATS} орун ээленди, бош: $free."),
            style = MaterialTheme.typography.bodyMedium
        )
        Text(t("Места на схеме условные: водитель посадит вас на месте, которое свободно.", "Схемадагы орундар шарттуу: айдоочу сизди бош орунга отургузат."), style = MaterialTheme.typography.bodySmall)
        if (!r.driverPayPhone.isNullOrBlank()) Button(
            onClick = { runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:${r.driverPayPhone}"))) } },
            modifier = Modifier.fillMaxWidth().testTag("booked_call_driver")
        ) { Text(t("Позвонить водителю", "Айдоочуга чалуу")) }
        else Text(t("Водитель не указал телефон. Напишите в поддержку, если нужно связаться.", "Айдоочу телефонун көрсөткөн жок. Байланышуу керек болсо колдоого жазыңыз."), style = MaterialTheme.typography.bodySmall)
    }
}

/** A booked pre-order opened in a window. */
@Composable
internal fun BookedTripDialog(r: SharedRide, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${r.city} → ${r.dropoffAddress}") },
        text = { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) { BookedTripContent(r) } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(t("Закрыть", "Жабуу")) } }
    )
}

/** The passenger's one order on its own page: the card and, once a driver took it, everything about the trip. */
@Composable
internal fun MyOrderPage(
    r: SharedRide, onDismiss: () -> Unit,
    onCancel: (String) -> Unit, onEdit: (SharedRide, PreorderChange) -> Unit
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize().testTag("my_order_page")) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(onClick = onDismiss) { Icon(androidx.compose.material.icons.Icons.Default.ArrowBack, contentDescription = t("Назад", "Артка")) }
                    Text(t("Ваш заказ", "Сиздин буйрутмаңыз"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                PassengerPreordersCard(listOf(r), onCancel = { onCancel(it); onDismiss() }, onEdit = onEdit)
                if (r.status == com.example.data.firebase.RideStatus.BOOKED) BookedTripContent(r)
            }
        }
    }
}

/** Photos of the driver's car: the sides, the cabin, the trunk. Swipe sideways. */
@Composable
internal fun CarGalleryDialog(driverId: String, onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val repo = androidx.compose.runtime.remember { com.example.data.firebase.IntercityRepository(context) }
    val shots by androidx.compose.runtime.produceState<List<Pair<com.example.data.firebase.RegPhoto, String>>?>(null, driverId) { value = repo.fetchCarShots(driverId) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Фото машины", "Унаанын сүрөттөрү")) },
        text = {
            val list = shots
            when {
                list == null -> CircularProgressIndicator()
                list.isEmpty() -> Text(t("Водитель ещё не добавил фото машины.", "Айдоочу унаанын сүрөтүн азырынча кошкон жок."))
                else -> androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("car_gallery")) {
                    items(list.size) { i ->
                        val (kind, data) = list[i]
                        val bmp by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, data) { value = com.example.util.PhotoDecode.sampledAsync(data, 900) }
                        Column(Modifier.width(240.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.fillMaxWidth().height(170.dp), contentAlignment = Alignment.Center) {
                                bmp?.let { androidx.compose.foundation.Image(it, contentDescription = kind.title, modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
                                    ?: CircularProgressIndicator()
                            }
                            Text(kind.title, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(t("Закрыть", "Жабуу")) } }
    )
}

/** A small photo of the driver's car (the front one) for the corner of a card. */
@Composable
internal fun CarCornerPhoto(driverId: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val repo = androidx.compose.runtime.remember { com.example.data.firebase.IntercityRepository(context) }
    val photo by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, driverId) {
        val data = repo.fetchCarPhoto(driverId) ?: return@produceState
        value = com.example.util.PhotoDecode.sampledAsync(data, 400)
    }
    Box(Modifier.size(width = 130.dp, height = 88.dp).testTag("booked_corner_photo"), contentAlignment = Alignment.Center) {
        photo?.let { androidx.compose.foundation.Image(it, contentDescription = null, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
    }
}
