@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.ui.components

import com.example.i18n.t
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.LocalTripEntity
import com.example.data.model.ActiveRideState
import com.example.data.model.DisplayCurrency
import com.example.data.model.ServiceType
import com.example.data.model.TripStatus
import com.example.i18n.KgStrings
import com.example.ui.theme.*
import com.example.util.ExternalMapNavigator

@Composable
fun ActiveTripCard(
    strings: KgStrings,
    ride: ActiveRideState,
    displayCurrency: DisplayCurrency,
    unreadMessages: Int,
    onOpenDriverChat: () -> Unit,
    onTriggerSos: () -> Unit,
    onTriggerRideCheck: () -> Unit,
    onDismissRideCheck: () -> Unit,
    onEditDestination: (String) -> Unit,
    onCompleteNow: () -> Unit,
    onCancelRide: (String?) -> Unit,
    modifier: Modifier = Modifier,
    /** Real rides: ask the driver to change the route (new address and optional stop). */
    onRequestRouteChange: ((com.example.data.model.GeoPoint, com.example.data.model.GeoPoint?) -> Unit)? = null,
    routeRequestStatus: String? = null,
    /** Phones of close people who should get the trip. */
    closePhones: List<String> = emptyList(),
    /** Real rides: no driver yet, the passenger offers a higher price. */
    onRaisePrice: ((Int) -> Unit)? = null,
    /** Real rides: link to the live tracking page for loved ones. */
    trackingLink: (() -> String?)? = null,
    /** Owner's fee for cancelling after the driver arrived (paid to the driver), 0 = none. */
    lateCancelSom: Int = 0,
    /** Switch the payment: true = to the driver's card, false = cash. */
    onSetPayment: (Boolean) -> Unit = {},
    /** Pay this ride by card; null while card payment is off. */
    onPayCard: (() -> Unit)? = null,
    hasLinkedCard: Boolean = false
) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(true) }
    // The card stays open all the time; a tap on the header folds it, another tap opens it again.
    LaunchedEffect(ride.status) { open = true }
    // The arrival time goes on while the car stands in traffic.
    var clockTick by remember { mutableStateOf(0) }
    LaunchedEffect(ride.status) { while (ride.status == TripStatus.ASSIGNED) { kotlinx.coroutines.delay(20_000); clockTick++ } }
    var sosServices by remember { mutableStateOf(false) }
    val triggerSos = { onTriggerSos(); sosServices = true }
    if (sosServices) SosServicesDialog(onDismiss = { sosServices = false })
    var showEditDestDialog by remember { mutableStateOf(false) }
    var showRouteChange by remember { mutableStateOf(false) }
    var showCancelDialog by remember { mutableStateOf(false) }
    // true = switch to a transfer, false = switch to cash; null = no question open.
    var pendingPayment by remember { mutableStateOf<Boolean?>(null) }
    var newDestText by remember(ride.dropoffAddress) { mutableStateOf(ride.dropoffAddress) }

    val statusText = if (ride.serviceType == ServiceType.FOOD) {
        when (ride.status) {
            TripStatus.SEARCHING -> t("Ищем курьера рядом...", "Жакын жерден курьер издеп жатабыз...")
            TripStatus.ASSIGNED -> t("Курьер принял заказ и покупает", "Курьер буйрутманы алып, сатып жатат")
            TripStatus.ARRIVED -> t("Курьер у вас!", "Курьер сизде!")
            TripStatus.IN_PROGRESS -> if (ride.progress < 0.01f) t("Курьер в пути", "Курьер жолдо") else t("Курьер в пути • ${(ride.progress * 100).toInt()}%", "Курьер жолдо • ${(ride.progress * 100).toInt()}%")
            TripStatus.COMPLETED -> t("Заказ доставлен!", "Буйрутма жеткирилди!")
            TripStatus.CANCELLED -> t("Заказ отменён", "Буйрутма жокко чыгарылды")
        }
    } else {
        when (ride.status) {
            TripStatus.SEARCHING -> t("Ищем ближайшего водителя...", "Эң жакын айдоочуну издеп жатабыз...")
            TripStatus.ASSIGNED -> if (ride.driverEtaMin > 0) {
                val at = remember(ride.driverEtaMin, clockTick) { java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date(System.currentTimeMillis() + ride.driverEtaMin * 60_000L)) }
                t("Водитель будет через ${ride.driverEtaMin} ${strings.minUnit} (в $at)", "Айдоочу ${ride.driverEtaMin} ${strings.minUnit} кийин келет ($at)")
            } else t("Водитель в пути • уточняем время", "Айдоочу жолдо • убактысын тактап жатабыз")
            TripStatus.ARRIVED -> t("Водитель прибыл на точку подачи!", "Айдоочу отургузуу жерине келди!")
            TripStatus.IN_PROGRESS -> if (ride.progress < 0.01f) t("В поездке", "Сапарда") else t("В поездке • ${(ride.progress * 100).toInt()}%", "Сапарда • ${(ride.progress * 100).toInt()}%")
            TripStatus.COMPLETED -> t("Поездка завершена", "Сапар аяктады")
            TripStatus.CANCELLED -> t("Отменено", "Жокко чыгарылды")
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // RideCheck Safety Alert Banner
            if (ride.rideCheckAlert) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = UberAmber.copy(alpha = 0.2f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Shield, contentDescription = null, tint = UberRed)
                            Text(
                                text = strings.rideCheckTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onDismissRideCheck,
                                colors = ButtonDefaults.buttonColors(containerColor = UberGreen, contentColor = Color.White),
                                modifier = Modifier.weight(1f).testTag("ridecheck_ok_button")
                            ) {
                                Text(strings.rideCheckAllGood)
                            }
                            Button(
                                // Same full SOS as the main button: 112 dialer, SMS to contacts, dispatcher alert.
                                onClick = {
                                    onDismissRideCheck()
                                    triggerSos()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = UberRed, contentColor = Color.White),
                                modifier = Modifier.weight(1f).testTag("ridecheck_sos_button")
                            ) {
                                Text(strings.sosEmergency)
                            }
                        }
                    }
                }
            }

            // Status Header + 4-Digit Safety PIN
            Row(
                modifier = Modifier.fillMaxWidth().clickable { open = !open }.testTag("trip_card_header"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    // How long until the car is here, readable at a glance.
                    if (ride.status == TripStatus.ASSIGNED && ride.driverEtaMin > 0) Text(
                        text = "${ride.driverEtaMin} ${strings.minUnit}",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Black,
                        color = KgTurquoise,
                        modifier = Modifier.testTag("big_driver_eta")
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${com.example.i18n.tariffShown(ride.tariffName)} • ${displayCurrency.formatSom(ride.totalPriceSom)}" +
                            if (ride.splitCount > 1) " (÷${ride.splitCount})" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // For a delivery the same code is told to the courier when the bag is handed over.
                // 4-Digit Safety PIN Pill
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (ride.serviceType == ServiceType.FOOD) t("Код курьеру", "Курьерге код") else "PIN",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f)
                        )
                        Text(
                            text = ride.safetyPin,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("safety_pin_value")
                        )
                    }
                }
            }

            // Everything below the header stays open; tap the header to fold it.
            if (open) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // How the PIN check works, so both sides understand it the same way.
            if (ride.status == TripStatus.ASSIGNED || ride.status == TripStatus.ARRIVED) {
                Text(
                    t("PIN-код помогает пассажиру и водителю убедиться, что они нашли друг друга", "PIN-код жүргүнчү менен айдоочуга бири-бирин туура тапканын ырастоого жардам берет"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("pin_hint_passenger")
                )
            }

            LinearProgressIndicator(
                // The first quarter is the way of the car to the passenger.
                progress = { (if (ride.status == TripStatus.IN_PROGRESS) 0.25f + 0.75f * ride.progress else ride.progress).coerceIn(0.05f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = if (ride.serviceType == ServiceType.FOOD) UberGreen else UberBlue,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            // Free / Paid Waiting Countdown Timer when driver has arrived
            if (ride.status == TripStatus.ARRIVED) {
                val freeLimit = if (!ride.meetAndGreetSignText.isNullOrBlank()) 45 * 60 else com.example.data.model.FREE_WAIT_SECONDS
                val remaining = (freeLimit - ride.waitingSeconds).coerceAtLeast(0)
                val paidMin = ((ride.waitingSeconds - freeLimit).coerceAtLeast(0) + 59) / 60
                val mm = remaining / 60
                val ss = remaining % 60
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (paidMin > 0) UberRed.copy(alpha = 0.14f) else UberGreen.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth().testTag("waiting_timer_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Timer, contentDescription = null, tint = if (paidMin > 0) UberRed else UberGreen, modifier = Modifier.size(18.dp))
                            Text(
                                text = if (paidMin > 0) t("Платное ожидание (+${paidMin * 8} сом)", "Акы төлөнүүчү күтүү (+${paidMin * 8} сом)") else t("Бесплатное ожидание", "Акысыз күтүү"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (paidMin > 0) UberRed else UberGreen
                            )
                        }
                        Text(
                            text = if (paidMin > 0) t("+8 с/мин", "+8 с/мүн") else String.format(java.util.Locale.US, "%02d:%02d", mm, ss),
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (paidMin > 0) UberRed else UberGreen
                        )
                    }
                }
            }

            // Nobody took the order for 5 minutes: offer to wait, pay more or cancel.
            if (ride.status == TripStatus.SEARCHING && ride.searchStartedAt > 0L && onRaisePrice != null) {
                var now by remember { mutableStateOf(System.currentTimeMillis()) }
                var askAfter by remember(ride.tripId) { mutableStateOf(ride.searchStartedAt + 5 * 60_000L) }
                LaunchedEffect(ride.tripId) {
                    while (true) {
                        kotlinx.coroutines.delay(5_000)
                        now = System.currentTimeMillis()
                    }
                }
                if (now >= askAfter) {
                    val raised = (ride.totalPriceSom * 1.1).toInt().let { ((it + 9) / 10) * 10 }.coerceAtLeast(ride.totalPriceSom + 10)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(UberAmber.copy(alpha = 0.12f))
                            .padding(12.dp)
                            .testTag("no_driver_panel"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (ride.serviceType == ServiceType.FOOD) t("Курьер пока не найден", "Курьер азырынча табылган жок") else t("Водитель пока не найден", "Айдоочу азырынча табылган жок"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = t("Можно подождать ещё, предложить цену выше или отменить заказ.", "Дагы күтсөңүз, баасын көтөрсөңүз же буйрутманы жокко чыгарсаңыз болот."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { onRaisePrice(raised); askAfter = System.currentTimeMillis() + 5 * 60_000L },
                            modifier = Modifier.fillMaxWidth().testTag("raise_price_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text(t("Поднять цену: $raised сом (+10%)", "Бааны көтөрүү: $raised сом (+10%)"), fontWeight = FontWeight.Bold) }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { askAfter = System.currentTimeMillis() + 5 * 60_000L },
                                modifier = Modifier.weight(1f).testTag("wait_more_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) { Text(t("Ждать ещё", "Дагы күтөм")) }
                            OutlinedButton(
                                onClick = { onCancelRide(t("Долго нет водителя", "Айдоочу көпкө чейин жок")) },
                                modifier = Modifier.weight(1f).testTag("no_driver_cancel_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) { Text(t("Отменить", "Жокко чыгаруу")) }
                        }
                    }
                }
            }

            // Food Delivery Step-by-Step Live Timeline
            if (ride.serviceType == ServiceType.FOOD) {
                val stepIndex = when (ride.status) {
                    TripStatus.SEARCHING -> 0
                    TripStatus.ASSIGNED -> 1
                    TripStatus.ARRIVED -> 2
                    TripStatus.IN_PROGRESS, TripStatus.COMPLETED -> 3
                    TripStatus.CANCELLED -> 0
                }
                val foodSteps = listOf(t("Принят", "Кабыл алынды"), t("Готовится", "Даярдалууда"), t("У курьера", "Курьерде"), t("В пути", "Жолдо"))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    foodSteps.forEachIndexed { idx, label ->
                        val active = idx <= stepIndex
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = if (active) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (active) UberGreen else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                color = if (active) UberGreen else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Driver & Vehicle Info
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    // Driver face photo (after approval by the owner); a person icon until then.
                    val driverBitmap by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, ride.driverPhoto) {
                        value = ride.driverPhoto?.let { com.example.util.PhotoDecode.sampledAsync(it, 320) }
                    }
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .testTag("driver_photo"),
                        contentAlignment = Alignment.Center
                    ) {
                        val shownDriver = driverBitmap
                        if (shownDriver != null) androidx.compose.foundation.Image(
                            bitmap = shownDriver,
                            contentDescription = t("Фото водителя", "Айдоочунун сүрөтү"),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        ) else if (ride.status != com.example.data.model.TripStatus.SEARCHING) androidx.compose.foundation.Image(
                            // Sample picture until the driver has an approved photo.
                            painter = androidx.compose.ui.res.painterResource(com.example.R.drawable.ic_driver_placeholder),
                            contentDescription = t("Водитель", "Айдоочу"),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        ) else Icon(
                            Icons.Default.Person,
                            contentDescription = "Driver",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                    Column {
                        Text(
                            text = if (ride.status == com.example.data.model.TripStatus.SEARCHING) ride.driverName else "${ride.driverName} ${com.example.data.model.ratingLabel(ride.driverRating, ride.driverTrips)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = ride.driverCar,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (ride.businessTrip) {
                    Surface(shape = RoundedCornerShape(8.dp), color = UberBlue.copy(alpha = 0.15f)) {
                        Text(
                            text = "B2B",
                            style = MaterialTheme.typography.labelSmall,
                            color = UberBlue,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Route Summary + Edit Destination In-Trip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "A: ${ride.pickupAddress}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    if (!ride.pickupSpotNote.isNullOrBlank()) {
                        Text(
                            text = t("Точка встречи: ${ride.pickupSpotNote}", "Жолугушуу жери: ${ride.pickupSpotNote}"),
                            style = MaterialTheme.typography.labelSmall,
                            color = UberBlue,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    ride.waypoints.forEachIndexed { idx, wp ->
                        Text(
                            text = t("Остановка ${idx + 1}: ${wp.name}", "${idx + 1}-аялдама: ${wp.name}"),
                            style = MaterialTheme.typography.labelSmall,
                            color = UberAmber,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "B: ${ride.dropoffAddress}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    if (!ride.recipientName.isNullOrBlank()) {
                        Text(
                            text = t("Получатель: ${ride.recipientName} ${ride.recipientPhone.orEmpty()}", "Алуучу: ${ride.recipientName} ${ride.recipientPhone.orEmpty()}"),
                            style = MaterialTheme.typography.labelSmall,
                            color = UberGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (!ride.meetAndGreetSignText.isNullOrBlank()) {
                        Text(
                            text = t("✈ Meet & Greet табличка: «${ride.meetAndGreetSignText}» (45 мин ож.)", "✈ Тосуп алуу тактайчасы: «${ride.meetAndGreetSignText}» (45 мүн күтүү)"),
                            style = MaterialTheme.typography.labelSmall,
                            color = UberBlue,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (!ride.courierParcelPhotoUri.isNullOrBlank()) {
                        Text(
                            text = t("📷 Фото-чек посылки прикреплён", "📷 Посылканын сүрөтү тиркелди"),
                            style = MaterialTheme.typography.labelSmall,
                            color = UberGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                val canChange = ride.status == TripStatus.SEARCHING || ride.status == TripStatus.ASSIGNED || ride.status == TripStatus.ARRIVED || ride.status == TripStatus.IN_PROGRESS
                // Paid once on the bank's page: a new price could not be taken, so the route stays.
                val paidOnce = ride.paymentMethod == com.example.data.model.PaymentMethod.CARD && !hasLinkedCard
                if (onRequestRouteChange == null || (canChange && !paidOnce)) TextButton(
                    onClick = { if (onRequestRouteChange != null) showRouteChange = true else showEditDestDialog = true },
                    enabled = routeRequestStatus != "pending",
                    modifier = Modifier.testTag("edit_destination_in_trip_button")
                ) {
                    Icon(Icons.Default.EditLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (onRequestRouteChange != null) t("Изменить маршрут", "Маршрутту өзгөртүү") else strings.editDestination, style = MaterialTheme.typography.labelMedium)
                }
            }
            if (onRequestRouteChange != null && routeRequestStatus != null) {
                Text(
                    when (routeRequestStatus) {
                        "pending" -> t("Ждём ответа водителя на новый маршрут…", "Жаңы маршрут боюнча айдоочунун жообун күтүп жатабыз…")
                        "accepted" -> t("Водитель согласился на новый маршрут", "Айдоочу жаңы маршрутка макул болду")
                        else -> t("Водитель не смог изменить маршрут", "Айдоочу маршрутту өзгөртө алган жок")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = when (routeRequestStatus) { "pending" -> UberAmber; "accepted" -> UberGreen; else -> UberRed },
                    modifier = Modifier.testTag("route_request_status")
                )
            }

            if (ride.driverDeaf) {
                Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFFFF8E1), contentColor = Color(0xFF5D4037), modifier = Modifier.fillMaxWidth().testTag("driver_deaf_notice")) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.HearingDisabled, contentDescription = null, tint = Color(0xFFF9A825))
                        Spacer(Modifier.width(8.dp))
                        Text(t("Водитель плохо слышит — пишите ему в чат, а не звоните.", "Айдоочу начар угат — чалбай, чатка жазыңыз."), style = MaterialTheme.typography.bodySmall, color = Color(0xFF4E3B00))
                    }
                }
            }

            // Direct call to the assigned driver (courier).
            val callPhone = ride.driverPayPhone
            if (ride.status != TripStatus.SEARCHING && !callPhone.isNullOrBlank()) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:$callPhone")))
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(46.dp).testTag("call_driver_button")
                ) {
                    Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (ride.serviceType == ServiceType.FOOD) t("Позвонить курьеру", "Курьерге чалуу") else t("Позвонить водителю", "Айдоочуга чалуу"), fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }

            // Nobody to write to and nothing to navigate to while the driver is still being searched.
            if (ride.status != TripStatus.SEARCHING) FilledTonalButton(
                onClick = onOpenDriverChat,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(46.dp).testTag("open_driver_chat_button")
            ) {
                Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(18.dp), tint = UberBlue)
                Spacer(Modifier.width(8.dp))
                Text((if (ride.serviceType == ServiceType.FOOD) t("Чат с курьером", "Курьер менен чат") else t("Чат с водителем", "Айдоочу менен чат")), fontWeight = FontWeight.Bold, maxLines = 1)
                if (unreadMessages > 0) {
                    Spacer(Modifier.width(6.dp))
                    Badge(containerColor = Color(0xFFD32F2F), contentColor = Color.White, modifier = Modifier.testTag("passenger_chat_badge")) { Text("$unreadMessages") }
                }
            }

            // Turn-by-Turn External Navigation Strip (Google Maps, 2GIS, Yandex)
            if (ride.status != TripStatus.SEARCHING) Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("GOOGLE" to "Google", "2GIS" to "2GIS", "YANDEX" to "Яндекс").forEach { (provider, title) ->
                    AssistChip(
                        onClick = {
                            ExternalMapNavigator.openTurnByTurnNavigation(
                                context = context,
                                destination = ride.dropoffPoint,
                                label = ride.dropoffAddress,
                                preferredProvider = provider
                            )
                        },
                        label = { Text(title, style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = {
                            Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(14.dp), tint = UberBlue)
                        },
                        modifier = Modifier.weight(1f).testTag("nav_${provider.lowercase()}_chip")
                    )
                }
            }

            // Payment: cash, or a direct transfer to the driver's MBank / O!Деньги number.
            if (ride.status != TripStatus.SEARCHING) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth().testTag("driver_payment_card")
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val paidByCard = ride.paymentMethod == com.example.data.model.PaymentMethod.CARD
                        Text(
                            if (paidByCard) t("Оплачено картой: ${ride.totalPriceSom} сом", "Карта менен төлөндү: ${ride.totalPriceSom} сом")
                            else t("К оплате: ${ride.totalPriceSom} сом", "Төлөө керек: ${ride.totalPriceSom} сом"),
                            fontWeight = FontWeight.Bold
                        )
                        val transfer = ride.paymentMethod == com.example.data.model.PaymentMethod.MBANK
                        val started = ride.status == TripStatus.IN_PROGRESS
                        if (ride.status != TripStatus.COMPLETED && ride.paymentMethod != com.example.data.model.PaymentMethod.CARD) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = !transfer,
                                    // During the trip a transfer cannot be changed back to cash.
                                    enabled = !(started && transfer),
                                    onClick = { if (transfer) pendingPayment = false },
                                    label = { Text(t("Наличные", "Накталай")) },
                                    modifier = Modifier.testTag("trip_pay_cash")
                                )
                                FilterChip(
                                    selected = transfer,
                                    onClick = { if (!transfer) pendingPayment = true },
                                    label = { Text(if (onPayCard != null) t("Переводом водителю", "Айдоочуга которуу") else t("Картой", "Карта менен")) },
                                    modifier = Modifier.testTag("trip_pay_transfer")
                                )
                            }
                        }
                        if (onPayCard != null && ride.status != TripStatus.COMPLETED && !paidByCard) {
                            Button(onClick = onPayCard, modifier = Modifier.fillMaxWidth().testTag("trip_pay_online")) {
                                Text(t("Оплатить картой", "Карта менен төлөө"), fontWeight = FontWeight.Bold)
                            }
                        }
                        if (paidByCard) {
                            Text(t("Водителю платить не нужно. Деньги списаны, способ оплаты уже не меняется.", "Айдоочуга төлөөнүн кереги жок. Акча алынды, төлөм ыкмасы өзгөрбөйт."), style = MaterialTheme.typography.bodySmall)
                        } else if (!transfer) {
                            Text(
                                if (ride.serviceType == ServiceType.FOOD) t("Оплата наличными курьеру при получении.", "Алганда курьерге накталай төлөнөт.")
                                else t("Оплата наличными водителю после поездки.", "Сапардан кийин айдоочуга накталай төлөнөт."),
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else {
                            Text(
                                if (ride.serviceType == ServiceType.FOOD) t("Оплата курьеру: наличными или переводом по его QR.", "Курьерге төлөм: накталай же анын QR боюнча которуу.")
                                else t("Оплата водителю: наличными или переводом по его QR после поездки.", "Айдоочуга төлөм: накталай же сапардан кийин анын QR боюнча которуу."),
                                style = MaterialTheme.typography.bodySmall
                            )
                            ride.driverId?.let { DriverPayQr(it) }
                        }
                    }
                }
            }

            // Safety Bar: SOS 112 + RideCheck + Share trip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    // The ViewModel opens the 112 dialer, the SMS to contacts and alerts the dispatcher.
                    onClick = triggerSos,
                    colors = ButtonDefaults.buttonColors(containerColor = UberRed, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("sos_102_button")
                ) {
                    Icon(Icons.Default.Emergency, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.sosEmergency, fontWeight = FontWeight.Bold, maxLines = 1)
                }

                FilledTonalIconButton(
                    onClick = onTriggerRideCheck,
                    modifier = Modifier.size(48.dp).testTag("trigger_ridecheck_button")
                ) {
                    Icon(Icons.Default.Shield, contentDescription = "RideCheck safety check", tint = UberBlue)
                }

                OutlinedButton(
                    onClick = {
                        val etaRemaining = ((1f - ride.progress).coerceAtLeast(0.1f) * ride.durationMin).toInt().coerceAtLeast(1)
                        val routeLink = String.format(
                            java.util.Locale.US,
                            "https://www.google.com/maps/dir/?api=1&origin=%.6f,%.6f&destination=%.6f,%.6f",
                            ride.pickupPoint.lat, ride.pickupPoint.lng, ride.dropoffPoint.lat, ride.dropoffPoint.lng
                        )
                        val shareText = buildString {
                            append(t("Я еду на KG Taxi • ${ride.city}\n", "KG Taxi менен баратам • ${ride.city}\n"))
                            append(t("Статус: $statusText (осталось ~$etaRemaining мин)\n", "Абалы: $statusText (~$etaRemaining мүн калды)\n"))
                            append(t("Откуда: ${ride.pickupAddress}\nКуда: ${ride.dropoffAddress}\n", "Кайдан: ${ride.pickupAddress}\nКайда: ${ride.dropoffAddress}\n"))
                            if (ride.driverCar.isNotBlank()) append(t("Водитель: ${ride.driverName} • ${ride.driverCar}\n", "Айдоочу: ${ride.driverName} • ${ride.driverCar}\n"))
                            val live = trackingLink?.invoke()
                            if (live != null) append(t("Следить за поездкой онлайн: $live\n", "Сапарды онлайн көрүү: $live\n"))
                            else append(t("Маршрут: $routeLink\n", "Маршрут: $routeLink\n"))
                            append(t("Если что-то не так — звоните 112.", "Бир нерсе туура эмес болсо — 112ге чалыңыз."))
                        }
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(send, strings.shareRoute))
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("share_route_button")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(t("Поделиться", "Бөлүшүү"), maxLines = 1)
                }
            }

            if (closePhones.isNotEmpty()) {
                OutlinedButton(
                    onClick = {
                        val text = t("Я еду на KG Taxi: ${ride.pickupAddress} → ${ride.dropoffAddress}. ", "KG Taxi менен баратам: ${ride.pickupAddress} → ${ride.dropoffAddress}.") +
                            (if (ride.driverCar.isNotBlank()) t("Водитель ${ride.driverName}, ${ride.driverCar}. ", "Айдоочу ${ride.driverName}, ${ride.driverCar}.") else "") +
                            (trackingLink?.invoke()?.let { t("Следить онлайн: $it", "Онлайн көрүү: $it") }
                                ?: t("Маршрут: https://www.google.com/maps/dir/?api=1&destination=${ride.dropoffPoint.lat},${ride.dropoffPoint.lng}", "Маршрут: https://www.google.com/maps/dir/?api=1&destination=${ride.dropoffPoint.lat},${ride.dropoffPoint.lng}"))
                        val sms = Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:" + closePhones.joinToString(";"))).apply {
                            putExtra("sms_body", text)
                        }
                        runCatching { context.startActivity(sms) }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("send_trip_to_close")
                ) {
                    Icon(Icons.Default.FamilyRestroom, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(t("Отправить поездку близким (${closePhones.size})", "Сапарды жакындарга жөнөтүү (${closePhones.size})"))
                }
            }

            // Fast-complete / Cancel controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // No cancelling once the trip has started.
                if (ride.status != TripStatus.IN_PROGRESS) OutlinedButton(
                    onClick = { showCancelDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).testTag("cancel_ride_button")
                ) {
                    Text(t("Отменить заказ", "Буйрутманы жокко чыгаруу"), color = UberRed, fontWeight = FontWeight.SemiBold)
                }
                // In real rides the driver finishes the trip; this shortcut is demo-only.
                if (!com.example.FeatureFlags.REAL_RIDES) {
                    Button(
                        onClick = onCompleteNow,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("complete_ride_demo_button")
                    ) {
                        Text(t("Завершить и чек", "Аяктоо жана чек"))
                    }
                }
            }
        }
        }
    }

    pendingPayment?.let { toTransfer ->
        AlertDialog(
            onDismissRequest = { pendingPayment = null },
            title = { Text(t("Сменить способ оплаты?", "Төлөм ыкмасын алмаштырасызбы?")) },
            text = {
                Text(
                    if (toTransfer) t("Вместо наличных вы заплатите водителю переводом на карту. Переключить?", "Накталайдын ордуна айдоочуга картага которуп төлөйсүз. Алмаштырабызбы?")
                    else t("Вместо перевода вы заплатите водителю наличными. Переключить?", "Которуунун ордуна айдоочуга накталай төлөйсүз. Алмаштырабызбы?")
                )
            },
            confirmButton = {
                TextButton(onClick = { val v = toTransfer; pendingPayment = null; onSetPayment(v) }, modifier = Modifier.testTag("pay_switch_yes")) { Text(t("Да, переключить", "Ооба, алмаштыруу")) }
            },
            dismissButton = { TextButton(onClick = { pendingPayment = null }, modifier = Modifier.testTag("pay_switch_no")) { Text(t("Нет", "Жок")) } }
        )
    }

    if (showCancelDialog) {
        val reasons = listOf(
            "Долго ждать",
            "Водитель попросил отменить",
            "Изменились планы",
            "Заказал по ошибке",
            "Другая причина"
        )
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text(t("Отменить заказ?", "Буйрутманы жокко чыгарасызбы?")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (ride.status == TripStatus.ARRIVED) t("Водитель уже на месте и ждёт вас. Укажите причину:", "Айдоочу келип, сизди күтүп жатат. Себебин көрсөтүңүз:")
                        else t("Укажите причину — это поможет нам стать лучше:", "Себебин көрсөтүңүз — бул жакшырууга жардам берет:"),
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (ride.status == TripStatus.ARRIVED && lateCancelSom > 0) {
                        Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFFFFF3E0), modifier = Modifier.testTag("late_cancel_fee")) {
                            Text(
                                t(
                                    "Водитель уже приехал. По правилам сервиса за отмену сейчас нужно заплатить водителю $lateCancelSom сом за вызов.",
                                    "Айдоочу келип калды. Кызматтын эрежеси боюнча азыр жокко чыгаруу үчүн айдоочуга $lateCancelSom сом төлөш керек."
                                ),
                                color = Color(0xFFE65100),
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    reasons.forEach { r ->
                        OutlinedButton(
                            onClick = {
                                showCancelDialog = false
                                onCancelRide(r)
                            },
                            modifier = Modifier.fillMaxWidth().testTag("cancel_reason_${reasons.indexOf(r)}")
                        ) { Text(t(r, cancelReasonKg(r))) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showCancelDialog = false }) { Text(t("Не отменять", "Жокко чыгарбоо")) }
            }
        )
    }

    if (showRouteChange && onRequestRouteChange != null) {
        RouteChangeDialog(
            needsConsent = ride.status == TripStatus.IN_PROGRESS,
            ride = ride,
            onSend = { drop, stop ->
                showRouteChange = false
                onRequestRouteChange(drop, stop)
            },
            onDismiss = { showRouteChange = false }
        )
    }

    if (showEditDestDialog) {
        AlertDialog(
            onDismissRequest = { showEditDestDialog = false },
            title = { Text(strings.editDestination) },
            text = {
                OutlinedTextField(
                    value = newDestText,
                    onValueChange = { newDestText = it },
                    label = { Text(strings.dropoffPoint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (newDestText.isNotBlank()) onEditDestination(newDestText.trim())
                    showEditDestDialog = false
                }) {
                    Text(strings.save)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDestDialog = false }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
fun PostTripReceiptDialog(
    strings: KgStrings,
    trip: LocalTripEntity,
    displayCurrency: DisplayCurrency,
    companyName: String,
    companyInn: String,
    driverId: String?,
    favorites: Set<String>,
    blocked: Set<String>,
    onToggleFavoriteDriver: (String) -> Unit,
    onToggleBlockedDriver: (String) -> Unit,
    onExportPdf: (LocalTripEntity) -> Unit,
    onConfirmElqrPaid: (Int, String) -> Unit,
    onSubmitReview: (rating: Int, tipSom: Int, lostItemNote: String) -> Unit,
    onTagsChanged: (List<String>) -> Unit = {},
    onRateVenue: ((Int) -> Unit)? = null,
    onCommentVenue: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var rating by remember { mutableIntStateOf(5) }
    var tipSom by remember { mutableIntStateOf(0) }
    var tags by remember { mutableStateOf(setOf<String>()) }
    LaunchedEffect(tags) { onTagsChanged(tags.toList()) }
    var showLostItem by remember { mutableStateOf(false) }
    var lostItemNote by remember { mutableStateOf("") }
    var showQrDialog by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.electronicReceipt, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Surface(shape = RoundedCornerShape(8.dp), color = UberGreen.copy(alpha = 0.15f)) {
                    Text(
                        text = displayCurrency.formatSom(trip.totalPriceSom + tipSom),
                        fontFamily = JetBrainsMono,
                        color = UberGreen,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Official Receipt Summary Card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("${com.example.i18n.tariffShown(trip.tariffName)} • ${trip.city}", fontWeight = FontWeight.Bold)
                        Text(t("Откуда: ${trip.pickupAddress}", "Кайдан: ${trip.pickupAddress}"), style = MaterialTheme.typography.bodySmall)
                        Text(t("Куда: ${trip.dropoffAddress}", "Кайда: ${trip.dropoffAddress}"), style = MaterialTheme.typography.bodySmall)
                        Text(t("Водитель: ${trip.driverName} (${trip.driverCar})", "Айдоочу: ${trip.driverName} (${trip.driverCar})"), style = MaterialTheme.typography.bodySmall)
                        Text(
                            t("Оплата: ${paymentLabelRu(trip.paymentMethod)} • PIN: ${trip.safetyPin}", "Төлөм: ${paymentLabelRu(trip.paymentMethod)} • PIN: ${trip.safetyPin}") +
                                if (trip.businessTrip) t(" • Корпоративный чек B2B", " • Корпоративдик чек B2B") else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = UberBlue
                        )
                    }
                }

                // 5-Star Rating
                Text(strings.rateDriver, style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    (1..5).forEach { star ->
                        IconButton(onClick = { rating = star; tags = emptySet() }) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = "Star $star",
                                tint = if (star <= rating) UberAmber else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }

                // Five stars: nothing to add. Every lower mark has its own list of what went wrong.
                val tagOptions = driverComplaintsFor(rating)
                if (tagOptions.isNotEmpty()) Text(t("Что пошло не так?", "Эмнеси жаккан жок?"), style = MaterialTheme.typography.titleSmall)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    tagOptions.forEach { t ->
                        FilterChip(
                            selected = t in tags,
                            onClick = { tags = if (t in tags) tags - t else (tags.filter { it in tagOptions }.toSet() + t) },
                            label = { Text(rateTagLabel(t), style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.testTag("rate_tag_$t")
                        )
                    }
                }

                // A delivery from a venue: the venue gets its own mark, separate from the courier's.
                if (onRateVenue != null) {
                    var venueStars by remember { mutableIntStateOf(0) }
                    Text(if (venueStars == 0) t("Оцените кафе или магазин", "Кафени же дүкөндү баалаңыз") else t("Спасибо за оценку!", "Бааңыз үчүн рахмат!"), style = MaterialTheme.typography.titleSmall)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        (1..5).forEach { star ->
                            IconButton(enabled = venueStars == 0, onClick = { venueStars = star; onRateVenue(star) }, modifier = Modifier.testTag("venue_star_$star")) {
                                Icon(Icons.Default.Star, contentDescription = "Star $star", tint = if (star <= venueStars) UberAmber else MaterialTheme.colorScheme.outline, modifier = Modifier.size(32.dp))
                            }
                        }
                    }
                    // After the mark: a short review the venue can read and answer.
                    if (venueStars > 0 && onCommentVenue != null) {
                        var review by remember { mutableStateOf("") }
                        var sent by remember { mutableStateOf(false) }
                        if (sent) Text(t("Отзыв отправлен", "Пикир жөнөтүлдү"), style = MaterialTheme.typography.bodyMedium)
                        else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            androidx.compose.material3.OutlinedTextField(
                                value = review, onValueChange = { review = it.take(200) }, modifier = Modifier.weight(1f).testTag("venue_review"),
                                placeholder = { Text(t("Что понравилось или нет (необязательно)", "Эмне жакты же жакпады (милдеттүү эмес)")) }, maxLines = 3
                            )
                            androidx.compose.material3.TextButton(enabled = review.isNotBlank(), onClick = { onCommentVenue(review); sent = true }) { Text(t("Отправить", "Жөнөтүү")) }
                        }
                    }
                }

                // Tips
                Text(strings.tipDriver, style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 50, 100, 200).forEach { amount ->
                        FilterChip(
                            selected = tipSom == amount,
                            onClick = { tipSom = amount },
                            label = { Text(if (amount == 0) "0" else "+$amount") }
                        )
                    }
                }

                // Favourite / do not assign this driver again.
                if (driverId != null) DriverMarkChips(
                    driverId, trip.driverName,
                    favorites, blocked,
                    onToggleFavoriteDriver, onToggleBlockedDriver
                )

                // ELQR / MBank QR payment: only when online payments are switched on.
                if (com.example.FeatureFlags.ONLINE_PAYMENTS) {
                    FilledTonalButton(
                        onClick = { showQrDialog = true },
                        modifier = Modifier.fillMaxWidth().testTag("receipt_elqr_pay_button")
                    ) {
                        Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp), tint = UberBlue)
                        Spacer(Modifier.width(6.dp))
                        Text(t("Оплатить по ELQR / MBank (${trip.totalPriceSom + tipSom} сом)", "ELQR / MBank менен төлөө (${trip.totalPriceSom + tipSom} сом)"), fontWeight = FontWeight.Bold)
                    }
                } else {
                    val byCard = trip.paymentMethod.uppercase() in setOf("MBANK", "TRANSFER")
                    val delivery = trip.tariffName.startsWith("Доставка")
                    Text(
                        if (trip.paymentMethod.uppercase() == "CARD") t("Оплачено картой: ${trip.totalPriceSom} сом", "Карта менен төлөндү: ${trip.totalPriceSom} сом")
                        else if (delivery && byCard) t("Оплата на карту курьера: ${trip.totalPriceSom + tipSom} сом", "Курьердин картасына төлөө: ${trip.totalPriceSom + tipSom} сом")
                        else if (delivery) t("Оплата наличными курьеру: ${trip.totalPriceSom + tipSom} сом", "Курьерге накталай төлөө: ${trip.totalPriceSom + tipSom} сом")
                        else if (byCard) t("Оплата на карту водителя: ${trip.totalPriceSom + tipSom} сом", "Айдоочунун картасына төлөө: ${trip.totalPriceSom + tipSom} сом")
                        else t("Оплата наличными водителю: ${trip.totalPriceSom + tipSom} сом", "Айдоочуга накталай төлөө: ${trip.totalPriceSom + tipSom} сом"),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                // PDF Export, B2B Text Receipt Share & Lost Item Flow
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { onExportPdf(trip.copy(rating = rating, tipSom = tipSom)) },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.weight(1f).testTag("export_receipt_pdf_button")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("PDF", maxLines = 1, style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = {
                            val totalWithTip = trip.totalPriceSom + tipSom
                            val b2bText = buildString {
                                appendLine(t("КВИТАНЦИЯ / АКТ KG TAXI", "KG TAXI КВИТАНЦИЯСЫ / АКТЫСЫ"))
                                if (trip.businessTrip) {
                                    appendLine(t("Компания: $companyName (ИНН: $companyInn)", "Компания: $companyName (ИСН: $companyInn)"))
                                }
                                appendLine(t("Чек #${trip.id.takeLast(8)} • ${trip.city}", "Чек #${trip.id.takeLast(8)} • ${trip.city}"))
                                appendLine(t("Маршрут: ${trip.pickupAddress} → ${trip.dropoffAddress}", "Маршрут: ${trip.pickupAddress} → ${trip.dropoffAddress}"))
                                appendLine(t("Тариф: ${trip.tariffName} • Водитель: ${trip.driverName} (${trip.driverCar})", "Тариф: ${trip.tariffName} • Айдоочу: ${trip.driverName} (${trip.driverCar})"))
                                appendLine(t("Итого: $totalWithTip сом (${displayCurrency.formatShort(totalWithTip)}) • Оплата: ${paymentLabelRu(trip.paymentMethod)}", "Жалпы: $totalWithTip сом (${displayCurrency.formatShort(totalWithTip)}) • Төлөм: ${paymentLabelRu(trip.paymentMethod)}"))
                            }
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, t("Квитанция KG Taxi #${trip.id.takeLast(6)}", "KG Taxi квитанциясы #${trip.id.takeLast(6)}"))
                                putExtra(Intent.EXTRA_TEXT, b2bText)
                            }
                            context.startActivity(Intent.createChooser(share, t("Поделиться квитанцией", "Квитанцияны бөлүшүү")))
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.weight(1f).testTag("share_b2b_receipt_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(t("Чек", "Чек"), maxLines = 1, style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = { showLostItem = !showLostItem },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.weight(1f).testTag("lost_item_toggle_button")
                    ) {
                        Icon(Icons.Default.WorkOutline, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(t("Вещь", "Буюм"), maxLines = 1, style = MaterialTheme.typography.labelSmall)
                    }
                }

                if (showLostItem) {
                    OutlinedTextField(
                        value = lostItemNote,
                        onValueChange = { lostItemNote = it },
                        label = { Text(t("Что вы забыли в авто?", "Унаада эмнени унутуп калдыңыз?")) },
                        placeholder = { Text(t("Например: телефон, сумка, ключи...", "Мисалы: телефон, сумка, ачкыч...")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmitReview(rating, tipSom, lostItemNote) },
                modifier = Modifier.testTag("submit_trip_review_button")
            ) {
                Text(t("Готово", "Даяр"))
            }
        }
    )

    if (showQrDialog) {
        ElqrPaymentDialog(
            title = t("Оплата поездки (ELQR)", "Сапар акысын төлөө (ELQR)"),
            amountSom = trip.totalPriceSom + tipSom,
            referenceCode = trip.id.takeLast(6),
            onConfirmPaid = {
                onConfirmElqrPaid(trip.totalPriceSom + tipSom, t("Оплата поездки • ${trip.tariffName}", "Сапар акысы • ${trip.tariffName}"))
                showQrDialog = false
            },
            onDismiss = { showQrDialog = false }
        )
    }
}


/** Human label for a stored payment code. */
private fun paymentLabelRu(code: String): String = when (code.uppercase()) {
    "CASH" -> t("наличные или QR", "накталай же QR")
    "CARD" -> t("карта", "карта")
    "MBANK", "TRANSFER" -> t("на карту водителя", "айдоочунун картасына")
    else -> code
}


/** Passenger picks a new address (and optionally a stop) on the map; the driver must agree. */
@Composable
private fun RouteChangeDialog(
    needsConsent: Boolean,
    ride: ActiveRideState,
    onSend: (com.example.data.model.GeoPoint, com.example.data.model.GeoPoint?) -> Unit,
    onDismiss: () -> Unit
) {
    var drop by remember { mutableStateOf<com.example.data.model.GeoPoint?>(null) }
    var stop by remember { mutableStateOf<com.example.data.model.GeoPoint?>(null) }
    var picking by remember { mutableStateOf<String?>(null) }
    var dropText by remember { mutableStateOf("") }
    var stopText by remember { mutableStateOf("") }
    when (picking) {
        "drop" -> MapPointPickerDialog(
            title = t("Куда теперь едем?", "Эми кайда барабыз?"),
            note = t("Едем сюда", "Ушул жерге барабыз"),
            start = drop ?: ride.dropoffPoint,
            pinColor = UberRed,
            onPicked = { drop = it; picking = null },
            onDismiss = { picking = null }
        )
        "stop" -> MapPointPickerDialog(
            title = t("Где остановиться по пути?", "Жолдо кайда токтойбуз?"),
            note = t("Остановимся здесь", "Ушул жерде токтойбуз"),
            start = stop ?: ride.pickupPoint,
            pinColor = UberAmber,
            onPicked = { stop = it; picking = null },
            onDismiss = { picking = null }
        )
    }
    if (picking != null) return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Изменить маршрут", "Маршрутту өзгөртүү")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (needsConsent) t("Водитель увидит новый адрес и новую цену. Маршрут изменится, только если он согласится.", "Айдоочу жаңы дарек менен жаңы бааны көрөт. Ал макул болсо гана маршрут өзгөрөт.")
                    else t("Поездка ещё не началась: адрес и цена изменятся сразу.", "Сапар баштала элек: дарек менен баа дароо өзгөрөт."),
                    style = MaterialTheme.typography.bodySmall
                )
                RouteAddressField(
                    label = t("Новый адрес", "Жаңы дарек"),
                    text = dropText,
                    onText = { dropText = it; drop = null },
                    city = ride.city,
                    chosen = drop != null,
                    onChosen = { drop = it.point; dropText = it.address.ifBlank { it.name } },
                    testTag = "route_change_drop_text"
                )
                OutlinedButton(onClick = { picking = "drop" }, modifier = Modifier.fillMaxWidth().testTag("route_change_pick_drop")) {
                    Icon(if (drop != null) Icons.Default.CheckCircle else Icons.Default.Place, contentDescription = null, tint = if (drop != null) UberGreen else UberRed)
                    Spacer(Modifier.width(6.dp))
                    Text(if (drop != null) t("Новый адрес выбран", "Жаңы дарек тандалды") else t("Или указать на карте", "Же картадан көрсөтүү"))
                }
                RouteAddressField(
                    label = t("Остановка по пути (не обязательно)", "Жолдогу аялдама (милдеттүү эмес)"),
                    text = stopText,
                    onText = { stopText = it; stop = null },
                    city = ride.city,
                    chosen = stop != null,
                    onChosen = { stop = it.point; stopText = it.address.ifBlank { it.name } },
                    testTag = "route_change_stop_text"
                )
                OutlinedButton(onClick = { picking = "stop" }, modifier = Modifier.fillMaxWidth().testTag("route_change_pick_stop")) {
                    Icon(if (stop != null) Icons.Default.CheckCircle else Icons.Default.AddLocationAlt, contentDescription = null, tint = if (stop != null) UberGreen else UberAmber)
                    Spacer(Modifier.width(6.dp))
                    Text(if (stop != null) t("Остановка выбрана", "Аялдама тандалды") else t("Остановку указать на карте", "Аялдаманы картадан көрсөтүү"))
                }
            }
        },
        confirmButton = {
            // Only a stop chosen: the destination stays as it is.
            Button(onClick = { if (drop != null || stop != null) onSend(drop ?: ride.dropoffPoint, stop) }, enabled = drop != null || stop != null, modifier = Modifier.testTag("route_change_send")) {
                Text(if (needsConsent) t("Отправить водителю", "Айдоочуга жөнөтүү") else if (drop == null) t("Добавить остановку", "Аялдама кошуу") else t("Изменить адрес", "Даректи өзгөртүү"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("Отмена", "Жокко чыгаруу")) } }
    )
}


/** A field to type an address: results from the map appear under it, a tap on one fills the point. */
@Composable
private fun RouteAddressField(
    label: String,
    text: String,
    onText: (String) -> Unit,
    city: String,
    chosen: Boolean,
    onChosen: (com.example.data.model.KgPlace) -> Unit,
    testTag: String
) {
    var results by remember { mutableStateOf<List<com.example.data.model.KgPlace>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    LaunchedEffect(text, chosen) {
        results = emptyList()
        if (chosen || text.trim().length < 3) { searching = false; return@LaunchedEffect }
        searching = true
        kotlinx.coroutines.delay(500)
        results = runCatching {
            com.example.util.KyrgyzstanRoutingClient.searchKyrgyzstanAddresses(text.trim(), city, false, com.example.data.model.KgGeoCatalog.cityByName(city).center)
        }.getOrDefault(emptyList()).take(5)
        searching = false
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = onText,
            label = { Text(label) },
            singleLine = true,
            trailingIcon = { if (chosen) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = UberGreen) },
            modifier = Modifier.fillMaxWidth().testTag(testTag)
        )
        if (searching) Text(t("Ищем адрес…", "Даректи издеп жатабыз…"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        results.forEach { place ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth().clickable { onChosen(place) }
            ) {
                Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Text(place.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    if (place.address.isNotBlank() && place.address != place.name) Text(place.address, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
        }
    }
}

val DRIVER_COMPLIMENTS = listOf("Вежливый", "Аккуратное вождение", "Чистый салон", "Знает город", "Помог с багажом", "Приятная музыка")
val DRIVER_COMPLAINTS = listOf("Опоздал", "Грубил", "Опасно ехал", "Грязно в машине", "Не тот маршрут", "Говорил по телефону")

/** What can be ticked for each mark; five stars have no list. */
fun driverComplaintsFor(stars: Int): List<String> = when (stars) {
    1 -> listOf("Опасно ехал", "Грубил", "Нетрезвый водитель", "Не довёз", "Другое")
    2 -> listOf("Грубил", "Грязно в машине", "Не тот маршрут", "Говорил по телефону", "Другое")
    3 -> listOf("Опоздал", "Не тот маршрут", "Говорил по телефону", "Громкая музыка", "Другое")
    4 -> listOf("Немного опоздал", "Не очень чисто", "Громкая музыка", "Другое")
    else -> emptyList()
}

/** Tags are stored in Russian; this is only what the screen shows. */
fun rateTagLabel(tag: String): String = t(
    tag,
    when (tag) {
        "Вежливый" -> "Сылык"
        "Аккуратное вождение" -> "Этият айдайт"
        "Чистый салон" -> "Салону таза"
        "Знает город" -> "Шаарды билет"
        "Помог с багажом" -> "Жүккө жардам берди"
        "Приятная музыка" -> "Жагымдуу музыка"
        "Опоздал" -> "Кечикти"
        "Грубил" -> "Орой сүйлөдү"
        "Опасно ехал" -> "Кооптуу айдады"
        "Грязно в машине" -> "Унаа кир"
        "Не тот маршрут" -> "Башка жол менен жүрдү"
        "Говорил по телефону" -> "Телефондо сүйлөштү"
        "Нетрезвый водитель" -> "Айдоочу мас"
        "Не довёз" -> "Жеткирген жок"
        "Громкая музыка" -> "Музыка катуу"
        "Немного опоздал" -> "Бир аз кечикти"
        "Не очень чисто" -> "Анча таза эмес"
        "Другое" -> "Башка"
        else -> tag
    }
)

/** The reason is stored in Russian; this is only what the button shows. */
private fun cancelReasonKg(reason: String) = when (reason) {
    "Долго ждать" -> "Күтүү узакка созулду"
    "Водитель попросил отменить" -> "Айдоочу жокко чыгарууну өтүндү"
    "Изменились планы" -> "Пландар өзгөрдү"
    "Заказал по ошибке" -> "Жаңылышып буйрутма бердим"
    "Другая причина" -> "Башка себеп"
    else -> reason
}


/** The driver's bank QR in the order: a small picture; a tap enlarges it, and it can be saved to the gallery. */
@Composable
private fun DriverPayQr(driverId: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val data by produceState<String?>(null, driverId) { value = com.example.data.firebase.PayQrRepository(context).fetch(driverId) ?: "" }
    val bitmap = remember(data) {
        data?.takeIf { it.isNotEmpty() }?.let { runCatching { val b = android.util.Base64.decode(it, android.util.Base64.DEFAULT); android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size) }.getOrNull() }
    }
    var open by remember { mutableStateOf(false) }
    when {
        data == null -> Text(t("QR загружается…", "QR жүктөлүүдө…"), style = MaterialTheme.typography.bodySmall)
        // The place for the QR is always on the card, so the passenger knows where it will be.
        bitmap == null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(110.dp).testTag("driver_pay_qr_empty")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                }
            }
            Text(t("QR водителя для оплаты. Водитель ещё не загрузил QR: платите наличными.", "Айдоочунун төлөм QR. Айдоочу QR жүктөгөн жок: накталай төлөңүз."), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        }
        else -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            androidx.compose.foundation.Image(
                bitmap.asImageBitmap(), contentDescription = null,
                modifier = Modifier.size(110.dp).clickable { open = true }.testTag("driver_pay_qr_small")
            )
            Text(t("QR водителя для оплаты. Нажмите, чтобы увеличить и сохранить.", "Айдоочунун төлөм QR. Чоңойтуу жана сактоо үчүн басыңыз."), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        }
    }
    if (open && bitmap != null) androidx.compose.material3.AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(t("QR для оплаты", "Төлөм үчүн QR")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.foundation.Image(bitmap.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxWidth())
                Text(t("Отсканируйте в приложении банка или сохраните в галерею и выберите картинку в банке.", "Банк тиркемесинде сканерлеңиз же галереяга сактап, банктан сүрөттү тандаңыз."), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val ok = savePayQr(context, bitmap)
                android.widget.Toast.makeText(context, if (ok) t("QR сохранён в галерею", "QR галереяга сакталды") else t("Не получилось сохранить. Сделайте скриншот.", "Сактоо мүмкүн болгон жок. Скриншот тартыңыз."), android.widget.Toast.LENGTH_LONG).show()
            }, modifier = Modifier.testTag("save_driver_pay_qr")) { Text(t("Сохранить в галерею", "Галереяга сактоо")) }
        },
        dismissButton = { TextButton(onClick = { open = false }) { Text(t("Закрыть", "Жабуу")) } }
    )
}

private fun savePayQr(context: android.content.Context, bitmap: android.graphics.Bitmap): Boolean = runCatching {
    val name = "KGTaxi-QR-${System.currentTimeMillis()}.jpg"
    if (android.os.Build.VERSION.SDK_INT >= 29) {
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
            put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/KGTaxi")
        }
        val uri = context.contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
        context.contentResolver.openOutputStream(uri)?.use { bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, it) } ?: return@runCatching false
        true
    } else {
        @Suppress("DEPRECATION")
        android.provider.MediaStore.Images.Media.insertImage(context.contentResolver, bitmap, name, null) != null
    }
}.getOrDefault(false)
