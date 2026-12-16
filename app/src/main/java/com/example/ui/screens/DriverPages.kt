package com.example.ui.screens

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
private fun DriverFullPage(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        DriverPageTheme(darkCards = true) {
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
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
private fun LineCard(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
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
    var steps by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { viewModel.loadDriverDocPhotos() }
    val overdue = state.registration?.type == "driver" && viewModel.photoCheckOverdue()
    val daysLeft = state.registration?.photoCheckAt?.let {
        Math.floorDiv(it + com.example.ui.PHOTO_CHECK_DAYS * 24 * 3600_000L - System.currentTimeMillis(), 24 * 3600_000L).toInt()
    }
    fun sent(g: PhotoGroup) = g.kinds.filterNot { it in RegPhoto.PHOTO_CHECK_OPTIONAL }.all { it.id in state.driverDocPhotos }
    val groups = photoGroups()
    DriverFullPage(t("Фотоконтроль", "Фотоконтроль"), onClose) {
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
                    val color = if (done) OkGreen else TodoOrange
                    Surface(
                        onClick = { steps = if (overdue) "all" else g.tag },
                        enabled = !state.driverPhotoCheckSending,
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = if (done) null else BorderStroke(1.5.dp, color),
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

// ---------- Рейтинг ----------

@Composable
private fun WordCounts(title: String, list: List<String>, color: Color) {
    if (list.isEmpty()) return
    SectionTitle(title)
    list.groupingBy { it }.eachCount().toList().sortedByDescending { it.second }.take(6).forEach { (word, count) ->
        LineCard {
            Text(word, Modifier.weight(1f))
            Text("$count", color = color, fontWeight = FontWeight.Bold)
        }
    }
}

/** One screen: the average, how many of each star, what is praised and what to fix. */
@Composable
internal fun DriverRatingPage(stars: List<Int>, praise: List<String>, notes: List<String>, onClose: () -> Unit) {
    DriverFullPage(t("Мой рейтинг", "Менин рейтингим"), onClose) {
        if (stars.isEmpty()) {
            Text(t("Оценок пока нет. Они появятся после первых поездок.", "Баалар азырынча жок. Алар алгачкы сапарлардан кийин пайда болот."))
        } else {
            val average = stars.average()
            Text(String.format(Locale.US, "%.2f", average), fontSize = 52.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text(
                com.example.ui.components.ratingLevelName(average) + " · " + t("всего оценок: ${stars.size}", "бардык баалар: ${stars.size}"),
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
            )
            for (mark in 5 downTo 1) {
                val count = stars.count { it == mark }
                LineCard(Modifier.testTag("rating_stars_$mark")) {
                    Text("★".repeat(mark), color = StarYellow, modifier = Modifier.width(78.dp))
                    Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))) {
                        if (count > 0) Box(Modifier.fillMaxHeight().fillMaxWidth((count.toFloat() / stars.size).coerceAtLeast(0.04f)).background(if (mark >= 4) OkGreen else TodoOrange))
                    }
                    Text("$count", Modifier.widthIn(min = 34.dp), textAlign = TextAlign.End)
                }
            }
            WordCounts(t("Вас хвалят", "Сизди макташат"), praise, OkGreen)
            WordCounts(t("Что исправить", "Эмнени оңдоо керек"), notes, TodoOrange)
        }
    }
}

// ---------- Приоритет ----------

private fun priorityName(item: String): String = when (item) {
    DriverPriority.INSURANCE -> t("Страховой полис (фото)", "Камсыздандыруу полиси (сүрөт)")
    DriverPriority.TAXI_LICENSE -> t("Лицензия такси", "Такси лицензиясы")
    DriverPriority.ACCEPTANCE -> t("Принимаете от ${DriverPriority.MIN_ACCEPTANCE}% заказов", "Буйрутмалардын ${DriverPriority.MIN_ACCEPTANCE}%дан көбүн кабыл аласыз")
    else -> t("Рейтинг от 4,9 (минимум ${DriverPriority.MIN_RATINGS} оценок)", "Рейтинг 4,9дан жогору (кеминде ${DriverPriority.MIN_RATINGS} баа)")
}

/** A ring with the points, then what can still be earned and what is already counted. */
@Composable
internal fun DriverPriorityPage(state: KgTaxiUiState, viewModel: KgTaxiViewModel, onClose: () -> Unit) {
    var document by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { viewModel.loadDriverDocPhotos() }
    val earned = DriverPriority.earned(state.driverDocPhotos, state.driverAcceptancePercent, state.driverHistory.mapNotNull { it.driverRating })
    val points = DriverPriority.points(earned)
    val camera = com.example.ui.components.rememberFrameCamera { uri ->
        RegPhoto.values().firstOrNull { it.id == document }?.let { viewModel.uploadDriverDocPhoto(it, uri) }
    }
    DriverFullPage(t("Приоритет на заказы", "Буйрутмага артыкчылык"), onClose) {
        Box(Modifier.fillMaxWidth().height(170.dp), contentAlignment = Alignment.Center) {
            val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
            Canvas(Modifier.size(150.dp)) {
                val width = 14.dp.toPx()
                val at = Offset(width / 2, width / 2)
                val box = Size(size.width - width, size.height - width)
                drawArc(track, 0f, 360f, false, at, box, style = Stroke(width))
                if (points > 0) drawArc(OkGreen, -90f, 360f * points / DriverPriority.MAX, false, at, box, style = Stroke(width, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$points", fontSize = 40.sp, fontWeight = FontWeight.Black, modifier = Modifier.testTag("priority_points"))
                Text(t("из ${DriverPriority.MAX}", "${DriverPriority.MAX} баллдан"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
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
            } else Modifier
            LineCard(press.testTag("priority_$item")) {
                Column(Modifier.weight(1f)) {
                    Text(priorityName(item))
                    if (isDoc) Text(
                        if (state.driverDocSending == item) t("отправка…", "жөнөтүлүүдө…") else t("Нажмите, чтобы снять камерой", "Камера менен тартуу үчүн басыңыз"),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text("+${DriverPriority.POINTS[item]}", fontWeight = FontWeight.Bold)
            }
        }
        if (got.isNotEmpty()) SectionTitle(t("Получено", "Алынды"))
        got.forEach { item ->
            LineCard(Modifier.testTag("priority_$item")) {
                Text(priorityName(item), Modifier.weight(1f))
                Text("+${DriverPriority.POINTS[item]}", color = OkGreen, fontWeight = FontWeight.Bold)
            }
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

/** Language and theme as big tiles, then the switches and the pages about the app. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DriverSettingsPage(state: KgTaxiUiState, viewModel: KgTaxiViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    var choosing by rememberSaveable { mutableStateOf("") }
    var versions by rememberSaveable { mutableStateOf(false) }
    var vibration by remember { mutableStateOf(DriverWorkPrefs.orderVibration(context)) }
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
        LineCard {
            Text(t("Вибрация нового заказа", "Жаңы буйрутмада дирилдөө"), Modifier.weight(1f))
            Switch(checked = vibration, onCheckedChange = { vibration = it; DriverWorkPrefs.setOrderVibration(context, it) }, modifier = Modifier.testTag("setting_vibration"))
        }
        LineCard {
            Text(t("Звук уведомлений", "Билдирүү үнү"), Modifier.weight(1f))
            Switch(checked = state.soundEnabled, onCheckedChange = { viewModel.toggleSound() }, modifier = Modifier.testTag("setting_sound"))
        }
        SectionTitle(t("О приложении", "Тиркеме жөнүндө"))
        DriverMenuRow(Icons.Default.Info, t("Версии приложения", "Тиркеменин версиялары"), note = BuildConfig.VERSION_NAME,
            modifier = Modifier.testTag("setting_versions"), onClick = { versions = true })
        DriverMenuRow(Icons.Default.Policy, t("Политика конфиденциальности", "Купуялык саясаты"), onClick = {
            runCatching {
                context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://mramantur-site.vercel.app/privacy.html")))
            }
        })
    }
    if (versions) DriverVersionsPage(onClose = { versions = false })
}

/** What changed in each version, newest first. */
private fun versionHistory() = listOf(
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
