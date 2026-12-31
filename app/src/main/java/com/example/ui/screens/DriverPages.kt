package com.example.ui.screens

import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.data.firebase.RegPhoto
import com.example.data.model.AppThemeMode
import com.example.i18n.AppLanguage
import com.example.i18n.t
import com.example.ui.components.swipeSideways
import com.example.ui.KgTaxiUiState
import com.example.ui.KgTaxiViewModel
import com.example.ui.components.DriverChoiceChip
import com.example.ui.components.DriverMenuRow
import com.example.ui.components.DriverPageTheme
import com.example.util.DriverPriority
import com.example.util.DriverWorkPrefs
import java.util.Locale

private val OkGreen = Color(0xFF2E9E5B)
private val TodoOrange = Color(0xFFE8703A)
private val StarYellow = Color(0xFFF5A623)

/** A full screen with a back arrow, used by the driver's own pages. */
@Composable
internal fun DriverFullPage(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val hidden = com.example.ui.components.dialogHiddenBottom()
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        DriverPageTheme(darkCards = true) {
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize().swipeSideways(onRight = onClose)) {
                Column(Modifier.fillMaxSize().padding(bottom = hidden)) {
                    Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onClose, modifier = Modifier.testTag("driver_page_back")) {
                            Icon(Icons.Default.ArrowBack, contentDescription = t("Назад", "Артка"))
                        }
                        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        content = content
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
}

@Composable
internal fun LineCard(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

// ---------- Фотоконтроль ----------

private class PhotoGroup(val tag: String, val title: String, val icon: ImageVector, val kinds: List<RegPhoto>)

private fun photoGroups() = listOf(
    PhotoGroup("selfie", t("Селфи", "Селфи"), Icons.Default.Person, listOf(RegPhoto.DRIVER_FACE)),
    PhotoGroup("passport", t("Паспорт", "Паспорт"), Icons.Default.Badge, listOf(RegPhoto.PASSPORT, RegPhoto.PASSPORT_BACK, RegPhoto.SELFIE_DOC)),
    PhotoGroup("license", t("Права", "Күбөлүк"), Icons.Default.CreditCard, listOf(RegPhoto.LICENSE, RegPhoto.LICENSE_BACK, RegPhoto.NO_CRIMINAL)),
    PhotoGroup("car", t("Машина", "Унаа"), Icons.Default.DirectionsCar, RegPhoto.CAR)
)

/** Big tiles: what is done, what is left, and when the next monthly check is. */
@Composable
internal fun DriverPhotoControlPage(state: KgTaxiUiState, viewModel: KgTaxiViewModel, onClose: () -> Unit) {
    DriverFullPage(t("Фотоконтроль", "Фотоконтроль"), onClose) { PhotoControlTiles(state, viewModel) }
}

/** The four tiles with the date of the next check; the same on the photo check page and in the profile. */
@Composable
internal fun PhotoControlTiles(state: KgTaxiUiState, viewModel: KgTaxiViewModel) {
    var steps by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { viewModel.loadDriverDocPhotos() }
    val overdue = state.registration?.type == "driver" && viewModel.photoCheckOverdue()
    val daysLeft = state.registration?.photoCheckAt?.let {
        Math.floorDiv(it + com.example.ui.PHOTO_CHECK_DAYS * 24 * 3600_000L - System.currentTimeMillis(), 24 * 3600_000L).toInt()
    }
    fun sent(g: PhotoGroup) = g.kinds.filterNot { it in RegPhoto.PHOTO_CHECK_OPTIONAL }.all { it.id in state.driverDocPhotos }
    val groups = photoGroups()
    // The tiles sit on a green card in the profile and on the plain page elsewhere: take the colours from where they are.
    val ink = LocalContentColor.current
    val onDark = ink.luminance() > 0.5f
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (overdue) Text(
            t("Пора пройти фотоконтроль заново: без него нельзя выйти на линию.", "Фотоконтролдон кайра өтүү керек: ансыз линияга чыгууга болбойт."),
            color = TodoOrange, fontWeight = FontWeight.SemiBold
        ) else if (daysLeft != null && daysLeft >= 0) Text(
            t("Следующая проверка через $daysLeft дн.", "Кийинки текшерүү $daysLeft күндөн кийин."),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        groups.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { g ->
                    val done = sent(g) && !overdue
                    val color = if (done) (if (onDark) Color(0xFFA8F0C4) else OkGreen) else (if (onDark) Color(0xFFFFB38C) else TodoOrange)
                    Surface(
                        onClick = { steps = if (overdue) "all" else g.tag },
                        enabled = !state.driverPhotoCheckSending,
                        shape = RoundedCornerShape(18.dp),
                        color = ink.copy(alpha = 0.08f),
                        contentColor = ink,
                        border = BorderStroke(1.5.dp, color),
                        modifier = Modifier.weight(1f).height(128.dp).testTag("photo_tile_${g.tag}")
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Icon(g.icon, contentDescription = null, tint = color, modifier = Modifier.size(38.dp))
                            Spacer(Modifier.height(6.dp))
                            Text(g.title, fontWeight = FontWeight.Bold)
                            Text(
                                if (done) t("готово", "даяр") else if (overdue) t("обновить", "жаңыртуу") else t("снять", "тартуу"),
                                color = color, style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
        if (state.driverPhotoCheckSending) Text(t("Отправляем фото…", "Сүрөттөр жөнөтүлүүдө…"), fontWeight = FontWeight.SemiBold)
        else if (overdue || groups.any { !sent(it) }) Button(
            onClick = { steps = "all" },
            colors = ButtonDefaults.buttonColors(containerColor = OkGreen, contentColor = Color.White),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(52.dp).testTag("photo_check_all")
        ) { Text(t("Пройти всё по шагам", "Баарын кадам менен өтүү"), fontWeight = FontWeight.Bold) }
    }
    steps?.let { tag ->
        DriverPhotoCheckDialog(
            state = state, viewModel = viewModel, onClose = { steps = null },
            steps = groups.firstOrNull { it.tag == tag }?.kinds ?: RegPhoto.PHOTO_CHECK
        )
    }
}

// ---------- Диагностика ----------

/** How many things the driver has to fix before orders can arrive. */
@Composable
internal fun driverProblemCount(viewModel: KgTaxiViewModel): Int =
    viewModel.driverLineBlocks().size + com.example.ui.components.rememberPhoneChecks().count { !it.ok }

@Composable
private fun ProblemCard(tag: String, title: String, text: String?, color: Color, action: String? = null, onAction: () -> Unit = {}) {
    LineCard(Modifier.testTag(tag)) {
        Icon(if (color == OkGreen) Icons.Default.CheckCircle else Icons.Default.Warning, contentDescription = null, tint = color)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            if (text != null) Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (action != null) TextButton(onClick = onAction) { Text(action, color = color) }
    }
}

/** One list of everything that keeps the driver off the line or away from orders. */
@Composable
internal fun DriverDiagnosticsPage(state: KgTaxiUiState, viewModel: KgTaxiViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    var photo by rememberSaveable { mutableStateOf(false) }
    val blocks = viewModel.driverLineBlocks()
    val phone = com.example.ui.components.rememberPhoneChecks()
    val now = System.currentTimeMillis()
    val expired = listOfNotNull(
        state.osagoUntilMillis?.takeIf { it < now }?.let { t("ОСАГО", "ОСАГО") },
        state.inspectionUntilMillis?.takeIf { it < now }?.let { t("Техосмотр", "Техкароо") }
    )
    val bad = Color(0xFFE5484D)
    DriverFullPage(t("Диагностика", "Диагностика"), onClose) {
        if (blocks.isEmpty() && expired.isEmpty() && phone.all { it.ok }) Text(
            t("Всё в порядке, можно выходить на линию.", "Баары жайында, линияга чыгууга болот."),
            color = OkGreen, fontWeight = FontWeight.SemiBold
        )
        if (blocks.isNotEmpty()) SectionTitle(t("Не даёт выйти на линию", "Линияга чыгарбайт"))
        blocks.forEach { block ->
            ProblemCard("diag_${block.id}", block.title, block.text, bad,
                action = if (block.id == "photo") t("Пройти", "Өтүү") else null, onAction = { photo = true })
        }
        if (expired.isNotEmpty() || phone.any { !it.ok }) SectionTitle(t("Мешает работе", "Иштөөгө тоскоол"))
        expired.forEach { name ->
            ProblemCard("diag_doc", name, t("Срок закончился. Обновите дату во вкладке «Авто».", "Мөөнөтү бүттү. «Унаа» бөлүмүнөн күнүн жаңыртыңыз."), TodoOrange)
        }
        phone.filterNot { it.ok }.forEach { check ->
            ProblemCard("diag_phone", check.title, check.problem, TodoOrange,
                action = t("Исправить", "Оңдоо"), onAction = { runCatching { context.startActivity(check.fix) } })
        }
        if (phone.any { it.ok }) SectionTitle(t("В порядке", "Жайында"))
        phone.filter { it.ok }.forEach { ProblemCard("diag_ok", it.title, null, OkGreen) }
    }
    if (photo) DriverPhotoControlPage(state = state, viewModel = viewModel, onClose = { photo = false })
}

// ---------- Рейтинг ----------

/**
 * One screen: the average, then each star with how many times it was given and, right under it,
 * what passengers ticked with that mark.
 */
@Composable
internal fun DriverRatingPage(marks: List<Pair<Int, List<String>>>, onClose: () -> Unit) {
    DriverFullPage(t("Мой рейтинг", "Менин рейтингим"), onClose) {
        if (marks.isEmpty()) {
            Text(t("Оценок пока нет. Они появятся после первых поездок.", "Баалар азырынча жок. Алар алгачкы сапарлардан кийин пайда болот."))
        } else {
            val average = marks.map { it.first }.average()
            Text(String.format(Locale.US, "%.2f", average), fontSize = 52.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text(
                com.example.ui.components.ratingLevelName(average) + " · " + t("всего оценок: ${marks.size}", "бардык баалар: ${marks.size}"),
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
            )
            for (mark in 5 downTo 1) {
                val given = marks.filter { it.first == mark }
                val words = given.flatMap { it.second }.groupingBy { it }.eachCount().toList().sortedByDescending { it.second }.take(6)
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().testTag("rating_stars_$mark")) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("★".repeat(mark), color = StarYellow)
                            Text("★".repeat(5 - mark), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f))
                            Spacer(Modifier.weight(1f))
                            Text("${given.size}", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                        words.forEach { (word, count) ->
                            Row {
                                Text(word, Modifier.weight(1f))
                                Text("$count", color = if (mark >= 4) com.example.ui.components.DriverGreenBright else Color(0xFFFFB38C))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------- Приоритет ----------

private fun priorityName(item: String): String = when (item) {
    DriverPriority.PHOTO_CHECK -> t("Фотоконтроль пройден", "Фотоконтролдон өттүңүз")
    DriverPriority.INSURANCE -> t("Страховой полис (фото)", "Камсыздандыруу полиси (сүрөт)")
    DriverPriority.TAXI_LICENSE -> t("Лицензия такси", "Такси лицензиясы")
    DriverPriority.NEW_CAR -> t("Машина не старше ${DriverPriority.MAX_CAR_AGE} лет", "Унаа ${DriverPriority.MAX_CAR_AGE} жылдан эски эмес")
    DriverPriority.NO_CRIMINAL -> t("Справка о несудимости", "Соттолбогондугу тууралуу справка")
    DriverPriority.TECH_PASSPORT -> t("Техпаспорт (фото)", "Техпаспорт (сүрөт)")
    DriverPriority.ACCEPTANCE -> t("Принимаете от ${DriverPriority.MIN_ACCEPTANCE}% заказов", "Буйрутмалардын ${DriverPriority.MIN_ACCEPTANCE}%дан көбүн кабыл аласыз")
    DriverPriority.FEW_CANCELS -> t("Отмен не больше ${DriverPriority.MAX_CANCEL_PERCENT}% (после ${DriverPriority.MIN_TRIPS_FOR_CANCELS} поездок)", "Жокко чыгаруу ${DriverPriority.MAX_CANCEL_PERCENT}%дан аз (${DriverPriority.MIN_TRIPS_FOR_CANCELS} сапардан кийин)")
    DriverPriority.TRIPS -> t("Выполнено поездок: ${DriverPriority.MIN_TRIPS} и больше", "Аткарылган сапар: ${DriverPriority.MIN_TRIPS} жана андан көп")
    else -> t("Рейтинг от 4,9 (минимум ${DriverPriority.MIN_RATINGS} оценок)", "Рейтинг 4,9дан жогору (кеминде ${DriverPriority.MIN_RATINGS} баа)")
}

/** Level and priority together: two tiles switch between them, a ring shows the points, the details follow. */
@Composable
internal fun DriverRankPage(state: KgTaxiUiState, viewModel: KgTaxiViewModel, startOnPriority: Boolean, onClose: () -> Unit) {
    var document by rememberSaveable { mutableStateOf("") }
    var photo by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { viewModel.loadDriverDocPhotos() }
    val earned = viewModel.driverPriorityEarned()
    val points = DriverPriority.points(earned)
    val camera = com.example.ui.components.rememberFrameCamera { uri ->
        RegPhoto.values().firstOrNull { it.id == document }?.let { viewModel.uploadDriverDocPhoto(it, uri) }
    }
    var onPriority by rememberSaveable { mutableStateOf(startOnPriority) }
    val status = levelStatus(state)
    DriverFullPage(t("Уровень и приоритет", "Деңгээл жана артыкчылык"), onClose) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RankTile(Icons.Default.WorkspacePremium, levelName(status.level), t("${status.points} из ${status.needed}", "${status.needed} ичинен ${status.points}"),
                !onPriority, Modifier.weight(1f).testTag("rank_level")) { onPriority = false }
            RankTile(Icons.Default.Bolt, t("$points из ${DriverPriority.MAX}", "${DriverPriority.MAX} ичинен $points"), t("приоритет", "артыкчылык"),
                onPriority, Modifier.weight(1f).testTag("rank_priority")) { onPriority = true }
        }
        if (onPriority) ScoreRing(points, DriverPriority.MAX) else ScoreRing(status.points, status.needed)
        if (!onPriority) {
            LevelDetails(state)
            return@DriverFullPage
        }
        Text(
            t("Чем больше баллов, тем раньше вы видите новый заказ.", "Балл канчалык көп болсо, жаңы буйрутманы ошончолук эрте көрөсүз."),
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
        )
        val (got, can) = DriverPriority.POINTS.keys.partition { it in earned }
        if (can.isNotEmpty()) SectionTitle(t("Можно получить", "Алууга болот"))
        can.forEach { item ->
            val isDoc = item in DriverPriority.DOCS
            val press = if (isDoc) Modifier.clickable {
                document = item
                RegPhoto.values().firstOrNull { it.id == item }?.let(camera)
            } else if (item == DriverPriority.PHOTO_CHECK) Modifier.clickable { photo = true }
            else Modifier
            LineCard(press.testTag("priority_$item")) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(priorityName(item))
                    if (isDoc) Text(
                        if (state.driverDocSending == item) t("отправка…", "жөнөтүлүүдө…") else t("Нажмите, чтобы снять камерой", "Камера менен тартуу үчүн басыңыз"),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text("+${DriverPriority.POINTS[item]}", fontWeight = FontWeight.Bold)
                if (isDoc || item == DriverPriority.PHOTO_CHECK) Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (got.isNotEmpty()) SectionTitle(t("Получено", "Алынды"))
        got.forEach { item ->
            LineCard(Modifier.testTag("priority_$item")) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = com.example.ui.components.DriverGreenBright, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text(priorityName(item), Modifier.weight(1f))
                Text("+${DriverPriority.POINTS[item]}", color = com.example.ui.components.DriverGreenBright, fontWeight = FontWeight.Bold)
            }
        }
    }
    if (photo) DriverPhotoControlPage(state = state, viewModel = viewModel, onClose = { photo = false })
}

@Composable
private fun RankTile(icon: ImageVector, value: String, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick, shape = RoundedCornerShape(16.dp),
        color = if (selected) Color.White else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (selected) com.example.ui.components.DriverPageGreen else MaterialTheme.colorScheme.onSurface,
        modifier = modifier.height(100.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp))
            Text(value, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(label, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ScoreRing(value: Int, of: Int) {
    Box(Modifier.fillMaxWidth().height(170.dp), contentAlignment = Alignment.Center) {
        val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
        Canvas(Modifier.size(150.dp)) {
            val width = 14.dp.toPx()
            val at = Offset(width / 2, width / 2)
            val box = Size(size.width - width, size.height - width)
            drawArc(track, 0f, 360f, false, at, box, style = Stroke(width))
            if (value > 0) drawArc(com.example.ui.components.DriverGreenBright, -90f, 360f * (value.toFloat() / of).coerceAtMost(1f), false, at, box, style = Stroke(width, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$value", fontSize = 40.sp, fontWeight = FontWeight.Black, modifier = Modifier.testTag("priority_points"))
            Text(t("из $of", "$of баллдан"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------- Настройки ----------

private fun themeName(mode: AppThemeMode) = when (mode) {
    AppThemeMode.LIGHT -> t("Светлая", "Жарык")
    AppThemeMode.DARK -> t("Тёмная", "Караңгы")
    AppThemeMode.SYSTEM -> t("Как в телефоне", "Телефондогудай")
    AppThemeMode.SUN -> t("По солнцу", "Күнгө жараша")
}

private fun languageName(language: AppLanguage) = when (language) {
    AppLanguage.RU -> "Русский"
    AppLanguage.KG -> "Кыргызча"
    AppLanguage.EN -> "English"
}

@Composable
private fun SettingTile(icon: ImageVector, value: String, label: String, open: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick, shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceVariant,
        border = if (open) BorderStroke(1.5.dp, OkGreen) else null, modifier = modifier.height(108.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(30.dp))
            Text(value, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SwitchLine(title: String, note: String, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    LineCard {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.testTag(tag))
    }
}

/** Language and theme as big tiles, then the switches and the pages about the app. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DriverSettingsPage(state: KgTaxiUiState, viewModel: KgTaxiViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    var choosing by rememberSaveable { mutableStateOf("") }
    var versions by rememberSaveable { mutableStateOf(false) }
    var vibration by remember { mutableStateOf(DriverWorkPrefs.orderVibration(context)) }
    var autoArrive by remember { mutableStateOf(DriverWorkPrefs.autoArrive(context)) }
    var autoStart by remember { mutableStateOf(DriverWorkPrefs.autoStart(context)) }
    var navigator by remember { mutableStateOf(DriverWorkPrefs.navigator(context)) }
    fun open(intent: android.content.Intent) { runCatching { context.startActivity(intent) } }
    fun page(url: String) = open(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
    val hidden = DriverWorkPrefs.hideIncome(context)
    DriverFullPage(t("Настройки", "Жөндөөлөр"), onClose) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingTile(Icons.Default.Language, languageName(state.language), t("язык", "тил"), choosing == "language", Modifier.weight(1f).testTag("setting_language")) {
                choosing = if (choosing == "language") "" else "language"
            }
            SettingTile(Icons.Default.DarkMode, themeName(state.themeMode), t("тема", "тема"), choosing == "theme", Modifier.weight(1f).testTag("setting_theme")) {
                choosing = if (choosing == "theme") "" else "theme"
            }
        }
        if (choosing == "language") FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppLanguage.values().forEach { language ->
                DriverChoiceChip(languageName(language), state.language == language, onClick = { viewModel.setLanguage(language); choosing = "" })
            }
        }
        if (choosing == "theme") FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppThemeMode.values().forEach { mode ->
                DriverChoiceChip(themeName(mode), state.themeMode == mode, onClick = { viewModel.setThemeMode(mode); choosing = "" })
            }
        }
        SectionTitle(t("Заказы", "Буйрутмалар"))
        LineCard {
            Column(Modifier.weight(1f)) {
                Text(t("Скрывать доход", "Кирешени жашыруу"))
                Text(t("Сумма за день не видна на карте", "Күндүк сумма картада көрүнбөйт"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = hidden, onCheckedChange = { DriverWorkPrefs.setHideIncome(context, it) }, modifier = Modifier.testTag("setting_hide_income"))
        }
        SwitchLine(
            t("Сам отмечать «На месте»", "«Жеттим» өзү белгиленсин"), t("Когда вы у точки подачи", "Алуу чекитине келгенде"),
            autoArrive, "setting_auto_arrive"
        ) { autoArrive = it; DriverWorkPrefs.setAutoArrive(context, it) }
        SwitchLine(
            t("Сам отмечать «Поехали»", "«Кеттик» өзү белгиленсин"),
            t("Когда отъехали от точки подачи. После этого пассажир не может отменить заказ.", "Алуу чекитинен алыстаганда. Андан кийин жүргүнчү буйрутманы жокко чыгара албайт."),
            autoStart, "setting_auto_start"
        ) { autoStart = it; DriverWorkPrefs.setAutoStart(context, it) }
        LineCard {
            Text(t("Вибрация нового заказа", "Жаңы буйрутмада дирилдөө"), Modifier.weight(1f))
            Switch(checked = vibration, onCheckedChange = { vibration = it; DriverWorkPrefs.setOrderVibration(context, it) }, modifier = Modifier.testTag("setting_vibration"))
        }
        LineCard {
            Text(t("Звук уведомлений", "Билдирүү үнү"), Modifier.weight(1f))
            Switch(checked = state.soundEnabled, onCheckedChange = { viewModel.toggleSound() }, modifier = Modifier.testTag("setting_sound"))
        }
        LineCard { com.example.ui.components.SoundChoices(driver = true) }
        SectionTitle(t("Навигация", "Навигация"))
        Text(t("Навигатор во время заказа", "Буйрутма учурундагы навигатор"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("" to t("Спрашивать", "Сурасын"), "2GIS" to "2GIS", "YANDEX" to "Яндекс", "GOOGLE" to "Google").forEach { (id, name) ->
                DriverChoiceChip(name, navigator == id, onClick = { navigator = id; DriverWorkPrefs.setNavigator(context, id) })
            }
        }
        SectionTitle(t("О приложении", "Тиркеме жөнүндө"))
        DriverMenuRow(Icons.Default.Info, t("Версии приложения", "Тиркеменин версиялары"), note = BuildConfig.VERSION_NAME,
            modifier = Modifier.testTag("setting_versions"), onClick = { versions = true })
        DriverMenuRow(Icons.Default.Policy, t("Политика конфиденциальности", "Купуялык саясаты"), onClick = { page("https://mramantur-site.vercel.app/privacy.html") })
        DriverMenuRow(Icons.Default.Description, t("Публичная оферта", "Ачык оферта"), onClick = { page("https://mramantur-site.vercel.app/offer.html") })
        DriverMenuRow(Icons.Default.Security, t("Доступы для приложения", "Тиркеменин уруксаттары"), modifier = Modifier.testTag("setting_permissions"), onClick = {
            open(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}")))
        })
    }
    if (versions) DriverVersionsPage(onClose = { versions = false })
}

/** What changed in each version, newest first. */
private fun versionHistory() = listOf(
    "3.80" to t("Водителю: открытая вкладка больше не закрывается сама сразу после запуска. Пока данные идут с сервера, на странице «Деньги» написано «Загружаем ваши поездки…», а не пример.", "Айдоочуга: ачылган бөлүм колдонмо ишке киргенден кийин өзү жабылбайт. Маалымат серверден келгенче «Акча» барагында мисал эмес, «Сапарларыңыз жүктөлүүдө…» деп жазылат."),
    "3.79" to t("Если пропал интернет, приложение предупредит и отправит всё само, когда связь вернётся. На карте поездки виден весь путь. Пассажиру больше не нужен паспорт. Водитель видит всю сумму, комиссию и сколько остаётся ему, а рейс с несколькими пассажирами всегда под рукой.", "Интернет үзүлсө, колдонмо эскертет жана байланыш келгенде баарын өзү жөнөтөт. Сапардын картасында бүт жол көрүнөт. Жүргүнчүгө паспорт керек эмес. Айдоочу жалпы сумманы, комиссияны жана өзүнө канча калганын көрөт, бир нече жүргүнчүсү бар рейс дайыма кол алдында."),
    "3.78" to t("Войдите на новом телефоне той же почтой или через Google: имя, номер, адреса и поездки вернутся. Экран заказа и чат стали аккуратнее, метка на карте подсказывает, куда приедет машина.", "Жаңы телефондо ошол эле почта же Google менен кириңиз: атыңыз, номериңиз, даректер жана сапарлар кайтып келет. Буйрутма экраны жана чат тыкан болду, картадагы белги унаа кайда келерин көрсөтөт."),
    "3.77" to t("Кнопки «Домой» и «На работу» и повтор поездки ведут точно по вашему адресу. SOS без сигнала GPS не называет центр города вашим местом. Водителю: «На месте» включается само рядом с пассажиром, очередь на вокзале и «Мой район» считают точно. Кнопки «Далее» в фотоконтроле, съёмки и «Начать рейс» больше не прячутся под краем экрана.", "«Үйгө», «Жумушка» баскычтары жана сапарды кайталоо так сиздин дарекке алып барат. GPS сигналы жокто SOS шаардын борборун сиздин ордуңуз деп көрсөтпөйт. Айдоочуга: жүргүнчүнүн жанында «Жеттим» өзү күйөт, вокзалдагы кезек жана «Менин районум» так эсептейт. Фотоконтролдогу «Кийинки», тартуу жана «Рейсти баштоо» баскычтары экрандын четине жашынбайт."),
    "3.76" to t("Исправлено: кнопки справа на карте водителя (предзаказы, спрос, район, домой, местоположение, направление) снова на месте.", "Оңдолду: айдоочунун картасындагы оң жактагы баскычтар (алдын ала буйрутмалар, суроо-талап, район, үйгө, жайгашкан жер, багыт) кайра ордунда."),
    "3.75" to t("Кнопка SOS и без заказа. Новый вход: «Кто вы?» (водитель или курьер), телефон с кодом из SMS и карта; заказы откроются после полной регистрации, а до неё разделы только для просмотра. У курьера три раздела. Вместо самоката электромопед. Заказы курьерам раздаются по расстоянию и размеру заказа. В анкете нужна почта.", "SOS баскычы буйрутмасыз да бар. Жаңы кирүү: «Сиз кимсиз?» (айдоочу же курьер), SMS код менен телефон жана карта; буйрутмалар толук каттоодон кийин ачылат, ага чейин бөлүмдөр көрүү үчүн гана. Курьерде үч бөлүм. Самокаттын ордуна электромопед. Курьерлерге буйрутмалар аралыкка жана көлөмгө жараша бөлүнөт. Анкетада почта керек."),
    "3.74" to t("Вызов о помощи у водителей: настоящая сирена на полную громкость, длинная вибрация и окно поверх экрана блокировки, даже когда приложение закрыто.", "Айдоочулардын жардам чакырыгы: чыныгы сирена толук үн менен, узун дирилдөө жана бөгөттөлгөн экрандын үстүндө терезе, тиркеме жабык болсо да."),
    "3.73" to t("SOS стал надёжнее: тревога сначала идёт таксопарку, затем близким; кнопки служб 112, 102, 103, 101. Водитель может позвать водителей рядом и выбрать причину. Вибрация длиннее и сильнее. Регистрация только с номером +996.", "SOS ишенимдүү болду: тынчсыздануу алгач таксопаркка, анан жакындарга барат; 112, 102, 103, 101 кызматтарынын баскычтары. Айдоочу жакын айдоочуларды чакырып, себебин тандай алат. Дирилдөө узунураак жана күчтүүрөөк. Каттоо +996 номери менен гана."),
    "3.72" to t("Тёмная карта ночью. Еда: новый верх экрана с крупными зелёными категориями и фильтрами, страница заведения с шапкой. Общая корзина из нескольких заведений: один курьер, заказ каждому заведению. Доставку получают курьеры и водители с включённой доставкой, ближайшие к заведению.", "Түнкүсүн караңгы карта. Тамак: чоң жашыл категориялар жана чыпкалар менен жаңы экран, мекеменин баракчасы. Бир нече мекемеден жалпы себет: бир курьер, ар бир мекемеге өз буйрутмасы. Жеткирүүнү курьерлер жана жеткирүү күйгүзүлгөн айдоочулар алат, мекемеге эң жакындары."),
    "3.71" to t("Карточка заказа не сворачивается. Место под QR водителя всегда на карточке. В смене маршрута адрес можно писать с подсказками, остановку можно добавить без нового адреса. Оплата картой пробуется до начала поездки: не получилось списать, остаётся наличными.", "Буйрутма карточкасы жыйылбайт. Айдоочунун QR үчүн орун карточкада дайыма бар. Маршрутту өзгөртүүдө даректи жазса болот, жаңы дарексиз аялдама кошууга болот. Карта менен төлөө сапар башталганга чейин сыналат: алынбаса, накталай калат."),
    "3.70" to t("Google карта вместо обычной: маршрут, метки, ваша точка, пробки. Кнопка «моё местоположение» при выборе точки на карте. Карточка поиска водителя не сворачивается. Заказ приходит водителям с сервера по очереди, начиная с ближайшего. Регистрация пассажира без выбора роли.", "Кадимки картанын ордуна Google карта: маршрут, белгилер, сиздин чекит, тыгындар. Картадан чекит тандоодо «менин жайгашкан жерим» баскычы. Айдоочуну издөө карточкасы жыйылбайт. Буйрутма айдоочуларга серверден кезек менен, эң жакындан баштап келет. Жүргүнчүнү каттоо ролду тандабастан."),
    "3.69" to t("Оплата по QR водителя: водитель загружает QR из банка, пассажир видит его в заказе, увеличивает и сохраняет. Номер водителя больше не показывается. Один номер в регистрации, подтверждение телефона по SMS (когда включено).", "QR аркылуу төлөм: айдоочу банктын QR жүктөйт, жүргүнчү аны буйрутмада көрүп, чоңойтуп, сактайт. Айдоочунун номери көрсөтүлбөйт. Каттоодо бир номер, телефонду SMS менен тастыктоо (иштетилгенде)."),
    "3.68" to t("Кнопка «Позвонить» в заказе всегда видна. Готовность к подтверждению телефона кодом из SMS при регистрации водителя.", "Буйрутмада «Чалуу» баскычы дайыма көрүнөт. Айдоочуну каттоодо телефонду SMS-код менен тастыктоого даярдык."),
    "3.67" to t("Карточка заказа пассажира: схема мест, детали и фото машины внутри. Водитель указывает число мест в машине, схема строится по нему.", "Жүргүнчүнүн буйрутма карточкасы: орундар схемасы, чоо-жайы жана унаанын сүрөтү ичинде. Айдоочу унаадагы орундардын санын көрсөтөт, схема ошого жараша түзүлөт."),
    "3.66" to t("Межгород: у пассажира заказ виден наверху главной с меткой «Забронировано». У водителя заказ пассажира помечается «Забронировано», видно занятые места и кнопку «Взять ещё пассажиров». Пассажиры одного рейса собраны в одну карточку, «Выехать со всеми».", "Шаарлар аралык: жүргүнчүнүн буйрутмасы «Брондолду» деп белгиленет, ээленген орундар жана «Дагы жүргүнчү алуу» баскычы көрүнөт. Бир рейстин жүргүнчүлөрү бир карточкада, «Баары менен чыгуу»."),
    "3.65" to t("Водитель выбирает таксопарк из списка при регистрации. Кнопка «Повторить прошлый заказ» в кафе.", "Айдоочу катталууда таксопаркты тизмеден тандайт. Кафеде «Мурунку буйрутманы кайталоо» баскычы."),
    "3.64" to t("Меню кафе с фото, описанием и метками. Промокоды, наборы со скидкой, минимальный заказ. Кафе открываются и закрываются по графику.", "Кафенин менюсу сүрөт, сүрөттөмө жана белгилер менен. Промокоддор, арзандатуу менен топтомдор, минималдуу буйрутма. Кафелер график боюнча ачылат жана жабылат."),
    "3.63" to t("Скидки от кафе и магазинов: «Мы скучали» и постоянным клиентам. Короткий отзыв после доставки.", "Кафе жана дүкөндөрдүн арзандатуулары: «Сагындык» жана туруктуу кардарларга. Жеткирүүдөн кийин кыска пикир."),
    "3.62" to t("Водителю: вход по телефону, почте или Google, регистрация по шагам с сохранением. Заказы доступны после регистрации.", "Айдоочуга: телефон, почта же Google менен кирүү, этап-этабы менен каттоо жана сактоо. Буйрутмалар катталгандан кийин жеткиликтүү."),
    "3.61" to t("Мелодии на выбор и вибрация. «Мои данные», фото, дом и работа. «Еду по делам» для водителя. Уведомления о заказах, свайп назад, дата и время на межгород.", "Обондорду тандоо жана дирилдөө. «Менин маалыматтарым», сүрөт, үй жана жумуш. Айдоочуга «Жумуш боюнча баратам». Буйрутма билдирмелери, артка сүрүү, шаар аралыкка күн жана убакыт."),
    "3.60" to t("Поездка на межгород: «Поехали» и смена времени. Заказ по городу: 10 секунд, чтобы взять. Водителю: чистый доход за месяц, бензин, напоминания. Исправления клавиатуры и кнопок.", "Шаар аралык сапар: «Кеттик» жана убакытты өзгөртүү. Шаар ичиндеги буйрутма: алууга 10 секунд. Айдоочуга: айлык таза киреше, бензин, эскертмелер. Клавиатура жана баскычтар оңдолду."),
    "3.59" to t("Все города и районы в выборе направления. Заказ не исчезает после вашего предложения.", "Багыт тандоодо бардык шаарлар жана райондор. Сунуштан кийин буйрутма жоголбойт."),
    "3.58" to t("Межгород: вкладки, свёрнутые карточки. Предзаказы: по городу и межгород.", "Шаар аралык: бөлүмдөр, жыйылган карточкалар. Алдын ала буйрутмалар: шаар ичинде жана шаар аралык."),
    "3.57" to t("Небольшие исправления и улучшения стабильности.", "Кичине оңдоолор жана туруктуулукту жакшыртуу."),
    "3.56" to t("Межгород: заказ машины виден водителям на странице «Заказы пассажиров», завершение рейса и оценка, карта идёт до города назначения.", "Шаар аралык: унаа буйрутмасы айдоочуларга «Жүргүнчү буйрутмалары» бетинде көрүнөт, рейсти аяктоо жана баа, карта баратуу шаарына чейин."),
    "3.55" to t("Чаты переводят сообщения сами, плашки подсказок сверху, панели водителя и пассажира опускаются сами, фото грузятся без зависаний.", "Чаттар билдирүүлөрдү өзү которот, кеңеш тактайчалары жогортодо, айдоочу менен жүргүнчүнүн панелдери өзү түшөт, сүрөттөр катпай жүктөлөт."),
    "3.54" to t("Межгород: водитель видит заказы пассажиров из всех городов, выбранное направление сразу видно в заказе.", "Шаар аралык: айдоочу бардык шаарлардын жүргүнчү буйрутмаларын көрөт, тандалган багыт буйрутмада дароо көрүнөт."),
    "3.53" to t("Межгород: заказы пассажиров и предложения водителей, выбор мест на схеме, скидки, чат без телефонов до брони, фото машины в плитках.", "Шаар аралык: жүргүнчүлөрдүн буйрутмалары жана айдоочулардын сунуштары, схемадан орун тандоо, арзандатуу, брондоого чейин телефонсуз чат, плиткаларда унаанын сүрөтү."),
    "3.52" to t("Межгород: выбор машины на 4 или 7 мест, места с названиями, весь салон, своя цена и пожелания. В аптеках больше разных фото.", "Шаар аралык: 4 же 7 орундуу унаа, орундардын аттары, бүт салон, өз баа жана каалоолор. Дарыканаларда сүрөттөр көбүрөөк."),
    "3.51" to t("Межгород: вкладка у водителя, «Мой рейс», изменение поездки, 7 мест. Корзина в разделе «Еда», новые фото аптек.", "Шаар аралык: айдоочуда өзүнчө бөлүм, «Менин рейсим», сапарды өзгөртүү, 7 орун. «Тамак» бөлүмүндө себет, дарыканалардын жаңы сүрөттөрү."),
    "3.50" to t("Еда: у заведений разные фотографии на плитках.", "Тамак: жайлардын плиткаларында ар башка сүрөттөр."),
    "3.49" to t("Еда: фотографии на плитках, плитки открываются сразу.", "Тамак: плиткаларда сүрөттөр бар, плиткалар дароо ачылат."),
    "3.48" to t("Еда: заведения списком, плитками и на карте, с расстоянием и часами работы. Исправлены километры до клиента и доплата при смене маршрута.", "Тамак: жайлар тизме, плитка жана карта түрүндө, аралыгы жана иш убактысы менен. Кардарга чейинки километр жана маршрут өзгөргөндөгү кошумча төлөм оңдолду."),
    "3.47" to t("Доставка: цена по расстоянию, код при вручении, оценка кафе; заказ еды откроется после подключения оплаты. В такси видно время до клиента и до конца поездки.", "Жеткирүү: баасы аралыкка жараша, тапшырууда код, кафеге баа; тамак буйрутмасы төлөм кошулгандан кийин ачылат. Таксиде кардарга чейинки жана сапардын аягына чейинки убакыт көрүнөт."),
    "3.46" to t("Ночная тема водителя: номер лицевого счёта и ссылки читаются. Окошко QR больше не грузится бесконечно.", "Айдоочунун түнкү темасы: жеке эсептин номери жана шилтемелер окулат. QR терезеси эми түбөлүк жүктөлбөйт."),
    "3.45" to t("Следующий заказ предлагается за 10 минут до конца поездки, на ответ 7 секунд. Время в пути учитывает пробки.", "Кийинки буйрутма сапар бүтөрүнө 10 мүнөт калганда сунушталат, жоопко 7 секунд. Жолдогу убакыт тыгынды эске алат."),
    "3.44" to t("7 секунд на ответ на заказ. При заказе другому человеку звонок идёт получателю. Маршруты надёжнее, меньше расход связи.", "Буйрутмага жооп берүүгө 7 секунд. Башка адамга буйрутма берилсе, чалуу алуучуга барат. Каттамдар ишенимдүү, байланыш азыраак сарпталат."),
    "3.43" to t("Кнопка-стрелка на карте водителя: карта поворачивается по направлению движения. Кнопки поездки не закрываются панелью.", "Айдоочунун картасында жебе баскычы: карта жүрүү багытына бурулат. Сапар баскычтары панель астында калбайт."),
    "3.42" to t("Панель заказа идёт за пальцем, второе нажатие на кнопку местоположения приближает карту.", "Буйрутма панели манжа менен жылат, жайгашкан жер баскычын экинчи жолу басканда карта жакындайт."),
    "3.41" to t("Зелёные страницы водителя, уровень и приоритет на одной странице, новая карточка машины с фото из галереи, раздел «Обучение».", "Айдоочунун жашыл барактары, деңгээл менен артыкчылык бир баракта, галереядан сүрөт кошулган жаңы унаа карточкасы, «Окутуу» бөлүмү."),
    "3.40" to t("Фотоконтроль плитками, приоритет на 100 баллов, уровни водителя, диагностика, новые настройки.", "Плиткалуу фотоконтроль, 100 баллдык артыкчылык, айдоочунун деңгээлдери, диагностика, жаңы жөндөөлөр."),
    "3.39" to t("Своя камера с рамками, фотоконтроль по шагам, фото водителя, рейтинг по уровням, английский язык.", "Алкактуу өз камерасы, кадам менен фотоконтроль, айдоочунун сүрөтү, деңгээл боюнча рейтинг, англис тили."),
    "3.38" to t("Крупная кнопка «Навигатор», значки «Последний заказ» и «Домой», кнопки реагируют сразу.", "Чоң «Навигатор» баскычы, «Акыркы буйрутма» жана «Үйгө» белгилери, баскычтар дароо иштейт."),
    "3.37" to t("Панели закрываются касанием карты, один ночной режим, проще настройки заказов.", "Панелдер картага тийгенде жабылат, бир түнкү режим, буйрутма жөндөөлөрү жөнөкөй."),
    "3.36" to t("Новые кнопки на карте, тарифы переключателями, все маршруты межгорода.", "Картада жаңы баскычтар, тарифтер которгуч менен, шаарлар аралык бардык каттамдар."),
    "3.35" to t("Любимые пассажиры, мелодия и вибрация заказа, светлая карта днём.", "Сүйүктүү жүргүнчүлөр, буйрутманын обону жана дирилдөөсү, күндүз жарык карта."),
    "3.33" to t("Чат с переводом, оценки с причинами, «Последний заказ», новый лицевой счёт.", "Котормосу бар чат, себептүү баалар, «Акыркы буйрутма», жаңы эсеп.")
)

@Composable
private fun DriverVersionsPage(onClose: () -> Unit) {
    DriverFullPage(t("Версии приложения", "Тиркеменин версиялары"), onClose) {
        Text(t("У вас версия ${BuildConfig.VERSION_NAME}", "Сизде ${BuildConfig.VERSION_NAME} версиясы"), color = MaterialTheme.colorScheme.onSurfaceVariant)
        versionHistory().forEach { (number, text) ->
            LineCard {
                Column {
                    Text(number, fontWeight = FontWeight.Bold)
                    Text(text, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
