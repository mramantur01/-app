package com.example.ui.components

import com.example.i18n.t
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.theme.*
import com.example.util.ExternalMapNavigator
import kotlin.math.roundToInt

/**
 * Authentic Uber Driver / Yandex Pro Swipe-to-Confirm slider to prevent accidental
 * single-tap stage changes while driving. Also supports tap-on-pill for accessibility.
 */
/** Every slide of an order has the same height. */
internal val OrderSlideHeight = 64.dp

@Composable
fun SwipeToConfirmSlider(
    text: String,
    containerColor: Color,
    onConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    /** Set while the slider is moving over by itself (the car is at the pickup point). */
    autoSince: Long? = null,
    autoMs: Long = 0L
) {
    val density = LocalDensity.current
    val thumbSizeDp = 56.dp
    val thumbSizePx = with(density) { thumbSizeDp.toPx() }
    val padPx = with(density) { 4.dp.toPx() }

    var trackWidthPx by remember { mutableFloatStateOf(0f) }
    var dragOffsetPx by remember(text) { mutableFloatStateOf(0f) }
    var triggered by remember(text) { mutableStateOf(false) }
    // If the step did not go through (no connection), the slider goes back and can be used again.
    LaunchedEffect(triggered, busy) {
        if (triggered && !busy) {
            kotlinx.coroutines.delay(1200)
            triggered = false
            dragOffsetPx = 0f
        }
    }

    val maxDragPx = (trackWidthPx - thumbSizePx - padPx * 2).coerceAtLeast(1f)
    var auto by remember(text, autoSince) { mutableFloatStateOf(0f) }
    LaunchedEffect(text, autoSince) {
        val since = autoSince ?: return@LaunchedEffect
        // Starts where the countdown already is (the driver may come back to the app half way).
        var passed = (android.os.SystemClock.elapsedRealtime() - since).coerceAtLeast(0L)
        while (auto < 1f) {
            auto = (passed.toFloat() / autoMs).coerceIn(0f, 1f)
            kotlinx.coroutines.delay(50)
            passed += 50
        }
    }
    val secondsLeft = kotlin.math.ceil((1f - auto) * autoMs / 1000f).toInt()

    val animatedOffset by animateFloatAsState(
        targetValue = maxOf(dragOffsetPx, auto * maxDragPx),
        label = "swipeThumb"
    )

    Box(
        modifier = modifier
            .height(OrderSlideHeight)
            .clip(RoundedCornerShape(16.dp))
            .background(containerColor)
            .onSizeChanged { trackWidthPx = it.width.toFloat() }
            .clickable {
                if (!triggered) {
                    triggered = true
                    onConfirmed()
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        // Progress fill behind the thumb
        val progressFraction = (animatedOffset / maxDragPx).coerceIn(0f, 1f)
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction = (0.14f + progressFraction * 0.86f).coerceIn(0f, 1f))
                .background(Color.White.copy(alpha = 0.16f))
        )

        // Centered label
        Text(
            text = when {
                busy -> t("Отправляем…", "Жөнөтүлүүдө…")
                autoSince != null -> "$text · $secondsLeft с"
                else -> "» $text"
            },
            color = Color.White,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.4.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(start = 44.dp, end = 12.dp)
        )

        // Draggable white puck
        Box(
            modifier = Modifier
                .padding(4.dp)
                .offset { IntOffset(animatedOffset.roundToInt(), 0) }
                .size(thumbSizeDp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White)
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        if (!triggered) {
                            dragOffsetPx = (dragOffsetPx + delta).coerceIn(0f, maxDragPx)
                        }
                    },
                    // Grabbed while it moves by itself: the drag goes on from where it is.
                    onDragStarted = { if (!triggered) dragOffsetPx = maxOf(dragOffsetPx, auto * maxDragPx) },
                    onDragStopped = {
                        if (!triggered && dragOffsetPx >= maxDragPx * 0.68f) {
                            triggered = true
                            dragOffsetPx = maxDragPx
                            onConfirmed()
                        } else if (!triggered) {
                            dragOffsetPx = 0f
                        }
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = text,
                tint = containerColor,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * Yandex Pro / Uber Driver Back-to-Back ("По цепочке") next-order banner shown during IN_TRIP.
 */
@Composable
fun DriverBackToBackBanner(
    nextOffer: DriverIncomingOrder,
    onAcceptChain: () -> Unit,
    onDeclineChain: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF101828),
        shadowElevation = 10.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, UberGreen, RoundedCornerShape(18.dp))
            .testTag("driver_back_to_back_banner")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(shape = RoundedCornerShape(6.dp), color = UberGreen) {
                        Text(
                            text = t("ПО ЦЕПОЧКЕ", "ЧЫНЖЫР БОЮНЧА"),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = t("Рядом с высадкой • ${nextOffer.tariffName}", "Түшүрүү жеринин жанында • ${nextOffer.tariffName}"),
                        color = Color.White.copy(alpha = 0.82f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                Text(
                    text = com.example.i18n.t("+${nextOffer.shownSom} с", "+${nextOffer.shownSom} с"),
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Black,
                    color = UberGreen,
                    fontSize = 15.sp
                )
            }
            Text(
                text = "${nextOffer.pickupAddress} → ${nextOffer.dropoffAddress}",
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onDeclineChain,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(40.dp).testTag("driver_chain_decline")
                ) {
                    Text(t("Не брать", "Албайм"), style = MaterialTheme.typography.labelMedium)
                }
                Button(
                    onClick = onAcceptChain,
                    colors = ButtonDefaults.buttonColors(containerColor = UberGreen, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).height(40.dp).testTag("driver_chain_accept")
                ) {
                    Text(t("Взять следующим", "Кийинки катары алуу"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/**
 * Yandex Pro Commission-Free Shift Pass Card (12h / 24h vs 14% commission).
 */
@Composable
fun DriverShiftPassCard(
    activePass: DriverShiftPass,
    onSelectPass: (DriverShiftPass) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.ConfirmationNumber, contentDescription = null, tint = UberBlue)
                    Text(t("Покупка смены (0% комиссии)", "Смена сатып алуу (0% комиссия)"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                if (activePass != DriverShiftPass.NONE) {
                    Surface(shape = RoundedCornerShape(8.dp), color = UberGreen) {
                        Text(
                            text = t("0% АКТИВНА", "0% ИШТЕП ЖАТАТ"),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Text(
                text = t("Как в Яндекс Про: выберите смену без комиссии сервиса или платите стандартные 14% с заказа.", "Кызмат комиссиясы жок смена тандаңыз же ар бир буйрутмадан стандарттык 14% төлөңүз."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DriverShiftPass.entries.forEach { pass ->
                    val selected = activePass == pass
                    Surface(
                        onClick = { onSelectPass(pass) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("driver_shift_pass_${pass.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pass.title,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = pass.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = if (pass.costSom == 0) "14%" else com.example.i18n.t("${pass.costSom} с", "${pass.costSom} с"),
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (selected) UberGreen else UberBlue
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Uber Earnings Trends / Yandex Pro Hourly Demand Forecast Chart + Navigate to Peak Zone.
 */
@Composable
fun DriverHourlyDemandChartCard(
    city: KgCity,
    forecast: List<HourlyDemandPoint>
) {
    val context = LocalContext.current
    val peak = remember(forecast) { forecast.maxByOrNull { it.demandFraction } ?: forecast.first() }
    val peakZone = city.activeSurgeZones.maxByOrNull { it.multiplier }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(t("Прогноз спроса по часам (${city.name})", "Саат боюнча суроо-талап божомолу (${city.name})"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = t("Пик в ${peak.hourLabel} (${peak.surgeLabel}) • ${peak.hotDistrict}", "Эң көп ${peak.hourLabel} (${peak.surgeLabel}) • ${peak.hotDistrict}"),
                        style = MaterialTheme.typography.bodySmall,
                        color = UberPurple,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Icon(Icons.Default.Insights, contentDescription = null, tint = UberPurple)
            }

            Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
                val count = forecast.size.coerceAtLeast(1)
                val slotW = size.width / count
                val barW = slotW * 0.56f
                forecast.forEachIndexed { idx, pt ->
                    val h = size.height * pt.demandFraction.coerceIn(0.18f, 1f)
                    val left = idx * slotW + (slotW - barW) / 2f
                    val color = when {
                        pt.demandFraction >= 0.85f -> UberPurple
                        pt.isCurrentHour -> UberGreen
                        else -> UberBlue.copy(alpha = 0.75f)
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(left, size.height - h),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(10f, 10f)
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                forecast.forEach { pt ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = pt.surgeLabel,
                            fontFamily = JetBrainsMono,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (pt.demandFraction >= 0.85f) UberPurple else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(pt.hourLabel, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if (peakZone != null) {
                FilledTonalButton(
                    onClick = {
                        ExternalMapNavigator.openTurnByTurnNavigation(
                            context = context,
                            destination = peakZone.center,
                            label = t("Зона пика: ${peakZone.name}", "Эң көп талап: ${peakZone.name}"),
                            preferredProvider = "2GIS"
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("driver_navigate_peak_zone")
                ) {
                    Icon(Icons.Default.Navigation, contentDescription = null, tint = UberPurple, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(t("Маршрут к зоне пика: ${peakZone.name} (x${peakZone.multiplier})", "Эң көп талап зонасына маршрут: ${peakZone.name} (x${peakZone.multiplier})"), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Uber Coffee Break & Driving Fatigue Monitor (12h daily limit) + Quick Gas/EV/Cafe chips.
 */
@Composable
fun DriverFatigueAndCoffeeBreakCard(
    city: KgCity,
    drivingMinutesToday: Int,
    coffeeBreakActive: Boolean,
    onToggleCoffeeBreak: () -> Unit
) {
    val context = LocalContext.current
    val maxMinutes = 12 * 60
    val progress = (drivingMinutesToday.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f)
    val hrs = drivingMinutesToday / 60
    val mins = drivingMinutesToday % 60
    val remMins = (maxMinutes - drivingMinutesToday).coerceAtLeast(0)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.LocalCafe, contentDescription = null, tint = if (coffeeBreakActive) UberAmber else UberBlue)
                    Column {
                        Text(t("Отдых и контроль усталости", "Эс алуу жана чарчоону көзөмөлдөө"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = t("За рулём: ${hrs}ч ${mins}м • Осталось ${remMins / 60}ч ${remMins % 60}м из 12ч", "Рулда: ${hrs}с ${mins}м • 12 сааттан ${remMins / 60}с ${remMins % 60}м калды"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FilledTonalButton(
                    onClick = onToggleCoffeeBreak,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (coffeeBreakActive) UberAmber else MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.testTag("driver_coffee_break_toggle")
                ) {
                    Text(
                        text = if (coffeeBreakActive) t("С паузы", "Тыныгуудан") else t("Кофе-брейк", "Кофе тыныгуусу"),
                        color = if (coffeeBreakActive) Color.Black else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                color = if (progress > 0.8f) UberRed else UberGreen,
                trackColor = MaterialTheme.colorScheme.surface
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    Triple(t("АЗС Газпром / Red", "АЗС Газпром / Red"), Icons.Default.LocalGasStation, GeoPoint(city.center.lat + 0.008, city.center.lng - 0.005)),
                    Triple(t("Зарядка EV (60 кВт)", "EV кубаттоо (60 кВт)"), Icons.Default.EvStation, GeoPoint(city.center.lat - 0.006, city.center.lng + 0.009)),
                    Triple(t("Кофейня 24/7", "Кофейня 24/7"), Icons.Default.Coffee, GeoPoint(city.center.lat + 0.004, city.center.lng + 0.006))
                ).forEach { (label, icon, pt) ->
                    AssistChip(
                        onClick = {
                            ExternalMapNavigator.openTurnByTurnNavigation(context, pt, label, "2GIS")
                        },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = { Icon(icon, contentDescription = null, tint = UberBlue, modifier = Modifier.size(15.dp)) }
                    )
                }
            }
        }
    }
}

/** Ready messages to the passenger: on the way to them, or already waiting at the door. */
fun driverQuickPhrases(waiting: Boolean): List<String> = if (waiting) listOf(
    t("Я на месте, выходите", "Мен келдим, чыгыңыз"),
    t("Жду у подъезда", "Подъезддин жанында күтүп турам"),
    t("Не могу вас найти, где вы?", "Сизди таба албай жатам, кайдасыз?")
) else listOf(
    t("Выезжаю к вам", "Сизге жөнөдүм"),
    t("Буду через 5 минут", "5 мүнөттө барам"),
    t("Задержусь из-за пробки", "Тыгындан улам кечигем")
)

/** Which language a short chat text is written in (by its letters). */
internal fun chatLangOf(text: String): String = when {
    text.any { it in "өүңӨҮҢ" } -> "KG"
    text.any { it in 'А'..'я' || it == 'ё' || it == 'Ё' } -> "RU"
    else -> "EN"
}

internal fun langName(code: String): String = when (code) {
    "KG" -> t("кыргызском", "кыргызча")
    "EN" -> t("английском", "англисче")
    else -> t("русском", "орусча")
}

/**
 * Driver-side Chat with Passenger inside Active Order (quick Russian/Kyrgyz/English templates + AI translate).
 */
@Composable
fun DriverSidePassengerChatOverlay(
    passengerName: String,
    messages: List<DriverChatMessage>,
    translateTargetLang: String,
    isTranslating: Boolean,
    onSelectTranslateLang: (String) -> Unit,
    onTranslateAll: () -> Unit,
    onSendDriverMessage: (String) -> Unit,
    onDismiss: () -> Unit,
    translate: suspend (String, String) -> String? = { _, _ -> null }
) {
    BackHandler { onDismiss() }
    var input by remember { mutableStateOf("") }
    val driverTemplates = driverQuickPhrases(waiting = false) + driverQuickPhrases(waiting = true)

    // Everyone reads in the app language: incoming texts are translated at once, the original stays small underneath.
    // My own texts show how they read in the passenger's language (taken from what the passenger writes).
    val appLang = if (com.example.i18n.Lang.kg) "KG" else if (com.example.i18n.Lang.en) "EN" else "RU"
    // The language I read in: the app language until I pick another one with the chips.
    var readLang by remember(appLang) { mutableStateOf(appLang) }
    val myLang = readLang
    fun langOf(text: String): String = chatLangOf(text)
    val passengerLang = messages.lastOrNull { it.fromPassenger }?.let { langOf(it.originalText) }
    fun targetFor(m: DriverChatMessage): String? {
        val target = if (m.fromPassenger) myLang else passengerLang
        return target?.takeIf { it != langOf(m.originalText) }
    }
    val done = remember { mutableStateMapOf<String, String>() }
    LaunchedEffect(messages.map { it.id }, myLang, passengerLang) {
        messages.forEach { m ->
            val target = targetFor(m) ?: return@forEach
            val key = m.id + "|" + target
            if (key !in done) done[key] = translate(m.originalText, target).orEmpty()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primary)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_driver_side_chat")) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.onPrimary)
                    }
                    Column {
                        Text(t("Чат с пассажиром", "Жүргүнчү менен чат"), color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                        Text(
                            passengerName + (passengerLang?.let { " • " + t("пишет на ${langName(it)}", "${langName(it)} жазат") } ?: ""),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(t("Перевести на:", "Которуу:"), style = MaterialTheme.typography.labelSmall)
                listOf("RU", "KG", "EN").forEach { code ->
                    FilterChip(
                        selected = readLang == code,
                        onClick = { readLang = code; onSelectTranslateLang(code) },
                        label = { Text(code, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    val isMeDriver = !msg.fromPassenger
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isMeDriver) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isMeDriver) Color(0xFF2E7D4F) else Color(0xFF00838F),
                            modifier = Modifier.widthIn(max = 290.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = if (isMeDriver) t("Вы", "Сиз") else passengerName,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                                val target = targetFor(msg)
                                val translated = target?.let { done[msg.id + "|" + it] }
                                if (msg.fromPassenger && !translated.isNullOrBlank()) {
                                    Text(text = translated, color = Color.White, style = MaterialTheme.typography.bodyLarge)
                                    Text(t("оригинал: ${msg.originalText}", "түпнуска: ${msg.originalText}"), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f))
                                } else {
                                    Text(text = msg.originalText, color = Color.White, style = MaterialTheme.typography.bodyLarge)
                                    if (target != null && translated == null) Text(t("перевожу…", "которуп жатам…"), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
                                    if (!msg.fromPassenger && !translated.isNullOrBlank()) {
                                        Text(t("на ${langName(target!!)}: $translated", "${langName(target!!)}: $translated"), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 1-Tap Driver Quick Replies
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                driverTemplates.forEach { tpl ->
                    AssistChip(
                        onClick = { onSendDriverMessage(tpl) },
                        label = { Text(tpl, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text(t("Написать пассажиру...", "Жүргүнчүгө жазуу...")) },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("driver_side_chat_input")
                )
                FilledIconButton(
                    onClick = {
                        if (input.isNotBlank()) {
                            onSendDriverMessage(input)
                            input = ""
                        }
                    },
                    modifier = Modifier.size(48.dp).testTag("driver_side_chat_send")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                }
            }
        }
    }
}
