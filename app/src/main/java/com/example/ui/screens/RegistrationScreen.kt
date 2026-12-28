package com.example.ui.screens

import com.example.i18n.t
import com.example.util.AppKind
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.firebase.DriverRegistration
import com.example.data.firebase.RegPhoto
import com.example.data.firebase.RegistrationInfo
import com.example.data.model.CarCatalog
import com.example.data.model.KgGeoCatalog
import com.example.ui.theme.KgInk
import com.example.ui.theme.KgTurquoise
import com.example.ui.theme.KgTurquoiseBg
import com.example.ui.theme.KgTurquoiseLight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val DRIVER_ID_PHOTOS = listOf(RegPhoto.PASSPORT, RegPhoto.PASSPORT_BACK, RegPhoto.LICENSE, RegPhoto.LICENSE_BACK)

/** The chip that means "my park is not in the list". */
private const val OTHER_PARK = "\u0000other"

private enum class RegStep { CHOICE, PHONE, PASSENGER, COURIER_DOCS, DRIVER_DOCS, DRIVER_ID, DRIVER_PARK, DRIVER_CAR, DRIVER_TECH, DRIVER_PHOTOS, DRIVER_STATUS }

private val DRIVER_STEPS = listOf(RegStep.DRIVER_DOCS, RegStep.DRIVER_ID, RegStep.DRIVER_PARK, RegStep.DRIVER_CAR, RegStep.DRIVER_TECH, RegStep.DRIVER_PHOTOS)

/** A courier delivers food and groceries: only a passport is needed, no licence and no car. */
const val MIN_COURIER_AGE = 18
private val COURIER_TRANSPORT = listOf("Пешком", "Велосипед", "Электромопед", "Мотоцикл", "Авто")

private fun choiceLabel(value: String) = when (value) {
    "Пешком" -> t(value, "Жөө")
    "Авто" -> t(value, "Унаа")
    "Велосипед" -> t(value, "Велосипед")
    "Электромопед" -> t(value, "Электромопед")
    "Самокат" -> t(value, "Самокат")
    "Мотоцикл" -> t(value, "Мотоцикл")
    "Самозанятый" -> t(value, "Өз алдынча")
    "ИП" -> t(value, "ЖИ")
    "Через таксопарк" -> t(value, "Таксопарк аркылуу")
    else -> value
}

/**
 * Registration after the first Google sign-in: "Кто вы?" → passenger (passport) or
 * driver (passport + licence → car from the list → photo check of the car).
 * Tariffs for the car are chosen automatically; the owner approves the driver.
 */
@Composable
fun RegistrationScreen(
    registration: RegistrationInfo?,
    startAsDriver: Boolean,
    sending: Boolean,
    defaultName: String,
    defaultPhone: String,
    defaultCity: String,
    /** The driver app with nobody signed in: the phone code is the sign-in. */
    signedOut: Boolean = false,
    onGoogle: () -> Unit = {},
    onRegisterPassenger: (name: String, phone: String, passport: String, photos: Map<RegPhoto, Uri>) -> Unit,
    onRegisterDriver: (DriverRegistration, Map<RegPhoto, Uri>) -> Unit,
    onClose: () -> Unit
) {
    com.example.ui.theme.LightPageBars()
    val driverStatus = registration?.driverStatus
    val appContext = androidx.compose.ui.platform.LocalContext.current
    val draft = remember { com.example.util.RegistrationDraft.load(appContext) }
    val savedStep = DRIVER_STEPS.firstOrNull { it.name == draft["step"] }
    // Driver app: "who are you" then the phone, then the map; the documents come later, from the GO button.
    var chosenRole by rememberSaveable { mutableStateOf(draft["role"] ?: "driver") }
    val phoneFirst = draft["phoneDone"] == "true"
    var step by rememberSaveable {
        mutableStateOf(
            when {
                startAsDriver && (driverStatus == "pending" || driverStatus == "approved" || driverStatus == "rejected") -> RegStep.DRIVER_STATUS
                startAsDriver && savedStep != null -> savedStep
                // The phone is already confirmed: the driver goes on from the map (GO) with the role chosen at the start.
                startAsDriver && draft["phoneDone"] == "true" -> if (draft["role"] == "courier") RegStep.COURIER_DOCS else RegStep.DRIVER_DOCS
                startAsDriver -> RegStep.CHOICE
                else -> RegStep.CHOICE
            }
        )
    }

    // Shared form state (kept across steps).
    var fullName by rememberSaveable { mutableStateOf(draft["fullName"] ?: defaultName.takeIf { com.example.data.local.isOwnName(it) }.orEmpty()) }
    var phone by rememberSaveable { mutableStateOf(draft["phone"] ?: defaultPhone) }
    var email by rememberSaveable { mutableStateOf(draft["email"] ?: com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.email.orEmpty()) }
    val emailOk = android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
    var passport by rememberSaveable { mutableStateOf("") }
    var license by rememberSaveable { mutableStateOf("") }
    var experience by rememberSaveable { mutableStateOf(draft["experience"].orEmpty()) }
    var birthDate by rememberSaveable { mutableStateOf(draft["birthDate"].orEmpty()) }
    var workType by rememberSaveable { mutableStateOf(draft["workType"] ?: "Самозанятый") }
    var insuranceUntil by rememberSaveable { mutableStateOf("") }
    var taxiLicenseUntil by rememberSaveable { mutableStateOf("") }
    var parkName by rememberSaveable { mutableStateOf(draft["parkName"].orEmpty()) }
    var city by rememberSaveable { mutableStateOf(draft["city"] ?: defaultCity) }
    var vehicleType by rememberSaveable { mutableStateOf(com.example.data.model.VehicleType.entries.firstOrNull { it.name == draft["vehicleType"] } ?: com.example.data.model.VehicleType.CAR) }
    var childSeat by rememberSaveable { mutableStateOf(draft["childSeat"] == "true") }
    var ladyDriver by rememberSaveable { mutableStateOf(draft["ladyDriver"] == "true") }
    var soberDriver by rememberSaveable { mutableStateOf(draft["soberDriver"] == "true") }
    var courier by rememberSaveable { mutableStateOf(draft["courier"] == "true") }
    var wheelchair by rememberSaveable { mutableStateOf(draft["wheelchair"] == "true") }
    var loaders by rememberSaveable { mutableStateOf(draft["loaders"] == "true") }
    var courierTransport by rememberSaveable { mutableStateOf(COURIER_TRANSPORT.first()) }
    var make by rememberSaveable { mutableStateOf(draft["make"].orEmpty()) }
    var model by rememberSaveable { mutableStateOf(draft["model"].orEmpty()) }
    var year by rememberSaveable { mutableStateOf<Int?>(draft["year"]?.toIntOrNull()) }
    var color by rememberSaveable { mutableStateOf(draft["color"].orEmpty()) }
    var plate by rememberSaveable { mutableStateOf(draft["plate"].orEmpty()) }
    val regContext = androidx.compose.ui.platform.LocalContext.current
    val phoneCodes = remember { com.example.data.firebase.PhoneCodeRepository(regContext) }
    val phoneCodeRemote by produceState(false) { value = phoneCodes.isOn() }
    // Signed out, the SMS code is the only way in, so it is always on.
    val phoneCodeOn = signedOut || phoneCodeRemote
    var confirmedPhone by rememberSaveable { mutableStateOf("") }
    var codeSent by rememberSaveable { mutableStateOf(false) }
    var smsCode by rememberSaveable { mutableStateOf("") }
    var smsMessage by remember { mutableStateOf<String?>(null) }
    var smsBusy by remember { mutableStateOf(false) }
    val smsScope = rememberCoroutineScope()
    var carSeats by rememberSaveable { mutableStateOf(if (com.example.util.CarSeats.isSet(regContext)) com.example.util.CarSeats.get(regContext) else 0) }
    val photos = remember {
        mutableStateMapOf<RegPhoto, Uri>().apply {
            // Only shots whose file is still there; the system may have cleared the cache.
            RegPhoto.entries.forEach { kind ->
                val uri = draft["photo_${kind.id}"]?.let(Uri::parse) ?: return@forEach
                if (runCatching { appContext.contentResolver.openInputStream(uri)?.close() }.isSuccess) put(kind, uri)
            }
        }
    }

    // Every change in the driver steps is kept, so the driver can close the app and go on later.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow {
            if (step !in DRIVER_STEPS) null else buildMap<String, String> {
                put("step", step.name)
                put("role", chosenRole); if (phoneFirst) put("phoneDone", "true")
                put("fullName", fullName); put("phone", phone); put("email", email); put("experience", experience)
                put("birthDate", birthDate); put("workType", workType); put("payPhone", phone)
                put("parkName", parkName); put("city", city); put("vehicleType", vehicleType.name)
                put("make", make); put("model", model); year?.let { put("year", it.toString()) }
                put("color", color); put("plate", plate)
                put("childSeat", childSeat.toString()); put("ladyDriver", ladyDriver.toString()); put("soberDriver", soberDriver.toString())
                put("courier", courier.toString()); put("wheelchair", wheelchair.toString()); put("loaders", loaders.toString())
                photos.forEach { (kind, uri) -> put("photo_${kind.id}", uri.toString()) }
            }
        }.collect { values -> if (values != null) com.example.util.RegistrationDraft.save(appContext, values) }
    }

    // Saved right after the code signs the user in, so the screens after it know the role and that the phone is done.
    fun rememberPhoneStep() {
        val saved = com.example.util.RegistrationDraft.load(appContext).toMutableMap()
        saved["phone"] = com.example.ui.components.normalizeKgPhone(phone) ?: phone
        saved["role"] = chosenRole
        saved["phoneDone"] = "true"
        com.example.util.RegistrationDraft.save(appContext, saved)
        com.example.util.CourierMode.saveRole(appContext, chosenRole)
    }

    val back: () -> Unit = {
        step = when (step) {
            RegStep.PASSENGER -> RegStep.CHOICE
            RegStep.PHONE -> RegStep.CHOICE
            RegStep.DRIVER_DOCS, RegStep.COURIER_DOCS -> if (phoneFirst) { onClose(); step } else RegStep.CHOICE
            RegStep.DRIVER_ID -> RegStep.DRIVER_DOCS
            RegStep.DRIVER_PARK -> RegStep.DRIVER_ID
            RegStep.DRIVER_CAR -> RegStep.DRIVER_PARK
            RegStep.DRIVER_TECH -> RegStep.DRIVER_CAR
            RegStep.DRIVER_PHOTOS -> RegStep.DRIVER_TECH
            RegStep.CHOICE, RegStep.DRIVER_STATUS -> { onClose(); step }
        }
    }
    BackHandler(enabled = !sending && !(signedOut && step == RegStep.CHOICE)) { back() }

    Surface(color = KgTurquoiseBg, modifier = Modifier.fillMaxSize().testTag("registration_screen")) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = back, enabled = !sending) {
                    Icon(
                        if (step == RegStep.CHOICE || step == RegStep.DRIVER_STATUS) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = t("Назад", "Артка"),
                        tint = KgInk
                    )
                }
                Text(
                    when (step) {
                        RegStep.CHOICE -> t("Регистрация", "Катталуу")
                        RegStep.PHONE -> t("Ваш телефон", "Телефонуңуз")
                        RegStep.PASSENGER -> t("Регистрация пассажира", "Жүргүнчүнү каттоо")
                        RegStep.COURIER_DOCS -> t("Регистрация курьера", "Курьерди каттоо")
                        RegStep.DRIVER_DOCS -> t("Водитель • 1 из 6: о вас", "Айдоочу • 1/6: сиз жөнүндө")
                        RegStep.DRIVER_ID -> t("Водитель • 2 из 6: паспорт и права", "Айдоочу • 2/6: паспорт жана күбөлүк")
                        RegStep.DRIVER_PARK -> t("Водитель • 3 из 6: таксопарк", "Айдоочу • 3/6: таксопарк")
                        RegStep.DRIVER_CAR -> t("Водитель • 4 из 6: автомобиль", "Айдоочу • 4/6: унаа")
                        RegStep.DRIVER_TECH -> t("Водитель • 5 из 6: техпаспорт", "Айдоочу • 5/6: техпаспорт")
                        RegStep.DRIVER_PHOTOS -> t("Водитель • 6 из 6: фотоконтроль", "Айдоочу • 6/6: фотоконтроль")
                        RegStep.DRIVER_STATUS -> t("Заявка водителя", "Айдоочунун арызы")
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = KgInk
                )
            }
            if (step in DRIVER_STEPS) {
                val progress = (DRIVER_STEPS.indexOf(step) + 1f) / DRIVER_STEPS.size
                LinearProgressIndicator(
                    progress = { progress },
                    color = KgTurquoise,
                    trackColor = KgTurquoiseLight,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (step) {
                    RegStep.CHOICE -> ChoiceStep(
                        onPassenger = { step = RegStep.PASSENGER },
                        // Drivers and couriers register in their own app.
                        onDriver = { if (AppKind.isDriver) { chosenRole = "driver"; step = RegStep.PHONE } else AppKind.openDriverApp(appContext) },
                        onCourier = { if (AppKind.isDriver) { chosenRole = "courier"; step = RegStep.PHONE } else AppKind.openDriverApp(appContext) },
                        // No "Passenger" card: the passenger skips this screen and goes on to the form.
                        showPassenger = false,
                        onSkip = if (AppKind.isDriver) null else ({ step = RegStep.PASSENGER }),
                        onGoogle = if (signedOut) onGoogle else null
                    )

                    RegStep.PASSENGER -> {
                        Text(
                            t("Для безопасности поездок нужен паспорт. Его видит только администрация KG Taxi.", "Сапарлардын коопсуздугу үчүн паспорт керек. Аны KG Taxi администрациясы гана көрөт."),
                            color = KgInk.copy(alpha = 0.75f)
                        )
                        RegField(fullName, { fullName = it }, t("ФИО", "Аты-жөнү"), "reg_full_name")
                        RegField(phone, { phone = it.filter { c -> c.isDigit() || c == '+' } }, t("Телефон", "Телефон"), "reg_phone", KeyboardType.Phone)
                        if (phone.isNotBlank() && com.example.ui.components.normalizeKgPhone(phone) == null) {
                            Text(t("Регистрация только с номером Кыргызстана: +996 555 123 456", "Каттоо Кыргызстандын номери менен гана: +996 555 123 456"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        RegField(passport, { passport = it.uppercase().take(20) }, t("Номер паспорта (ID-карты)", "Паспорттун (ID-картанын) номери"), "reg_passport")
                        CameraOnlyNote()
                        RegPhoto.PASSENGER.forEach { k -> PhotoSlot(k, photos[k], { photos.remove(k) }) { photos[k] = it } }
                    }

                    RegStep.PHONE -> {
                        Text(
                            t("Подтвердите номер телефона. Заказы откроются после полной регистрации и проверки документов.", "Телефон номериңизди тастыктаңыз. Буйрутмалар толук каттоодон жана документтер текшерилгенден кийин ачылат."),
                            color = KgInk.copy(alpha = 0.75f)
                        )
                        RegField(phone, { phone = it.filter { c -> c.isDigit() || c == '+' } }, t("Телефон", "Телефон"), "reg_phone", KeyboardType.Phone)
                        if (phone.isNotBlank() && com.example.ui.components.normalizeKgPhone(phone) == null) {
                            Text(t("Регистрация только с номером Кыргызстана: +996 555 123 456", "Каттоо Кыргызстандын номери менен гана: +996 555 123 456"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        if (phoneCodeOn) {
                            val digits = com.example.ui.components.normalizeKgPhone(phone)?.filter { it.isDigit() }.orEmpty()
                            if ((confirmedPhone == digits || phoneCodes.confirmedDigits() == digits) && digits.isNotEmpty()) {
                                Text(t("Телефон подтверждён", "Телефон тастыкталды"), color = KgInk, fontWeight = FontWeight.SemiBold)
                            } else {
                                Text(t("Подтвердите телефон кодом из SMS", "Телефонду SMS-код менен тастыктаңыз"), fontWeight = FontWeight.SemiBold, color = KgInk)
                                FilledTonalButton(
                                    enabled = !smsBusy && digits.isNotEmpty(),
                                    onClick = { smsBusy = true; smsMessage = null; smsScope.launch { smsMessage = phoneCodes.send(phone); codeSent = smsMessage == null; if (smsMessage == null && phoneCodes.confirmedDigits() == digits) { confirmedPhone = digits; if (signedOut) rememberPhoneStep() }; smsBusy = false } },
                                    modifier = Modifier.testTag("reg_send_code")
                                ) { Text(if (codeSent) t("Отправить код ещё раз", "Кодду кайра жөнөтүү") else t("Получить код по SMS", "SMS аркылуу код алуу")) }
                                if (codeSent) {
                                    RegField(smsCode, { smsCode = it.filter { c -> c.isDigit() }.take(6) }, t("6 цифр из SMS", "SMS ичиндеги 6 сан"), "reg_sms_code", KeyboardType.Number)
                                    FilledTonalButton(
                                        enabled = !smsBusy && smsCode.length == 6,
                                        onClick = { smsBusy = true; smsMessage = null; smsScope.launch { smsMessage = phoneCodes.confirm(phone, smsCode) { if (signedOut) rememberPhoneStep() }; if (smsMessage == null) confirmedPhone = digits; smsBusy = false } },
                                        modifier = Modifier.testTag("reg_confirm_code")
                                    ) { Text(t("Подтвердить", "Тастыктоо")) }
                                }
                                smsMessage?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                    }

                    RegStep.COURIER_DOCS -> {
                        OrdersAfterRegistrationNote()
                        Text(
                            t("Курьер доставляет еду и продукты. Нужен только паспорт — права и машина не нужны. Документы видит только администрация.", "Курьер тамак жана азык-түлүк жеткирет. Паспорт гана керек — күбөлүк менен унаанын кереги жок. Документтерди администрация гана көрөт."),
                            color = KgInk.copy(alpha = 0.75f)
                        )
                        RegField(fullName, { fullName = it }, t("ФИО (как в паспорте)", "Аты-жөнү (паспорттогудай)"), "reg_full_name")
                        RegField(phone, { phone = it.filter { c -> c.isDigit() || c == '+' } }, t("Телефон", "Телефон"), "reg_phone", KeyboardType.Phone)
                        if (phone.isNotBlank() && com.example.ui.components.normalizeKgPhone(phone) == null) {
                            Text(t("Регистрация только с номером Кыргызстана: +996 555 123 456", "Каттоо Кыргызстандын номери менен гана: +996 555 123 456"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        if (phoneCodeOn) {
                            val digits = com.example.ui.components.normalizeKgPhone(phone)?.filter { it.isDigit() }.orEmpty()
                            if ((confirmedPhone == digits || phoneCodes.confirmedDigits() == digits) && digits.isNotEmpty()) {
                                Text(t("Телефон подтверждён", "Телефон тастыкталды"), color = KgInk, fontWeight = FontWeight.SemiBold)
                            } else {
                                Text(t("Подтвердите телефон кодом из SMS", "Телефонду SMS-код менен тастыктаңыз"), fontWeight = FontWeight.SemiBold, color = KgInk)
                                FilledTonalButton(
                                    enabled = !smsBusy && digits.isNotEmpty(),
                                    onClick = { smsBusy = true; smsMessage = null; smsScope.launch { smsMessage = phoneCodes.send(phone); codeSent = smsMessage == null; if (smsMessage == null && phoneCodes.confirmedDigits() == digits) { confirmedPhone = digits; if (signedOut) rememberPhoneStep() }; smsBusy = false } },
                                    modifier = Modifier.testTag("reg_send_code")
                                ) { Text(if (codeSent) t("Отправить код ещё раз", "Кодду кайра жөнөтүү") else t("Получить код по SMS", "SMS аркылуу код алуу")) }
                                if (codeSent) {
                                    RegField(smsCode, { smsCode = it.filter { c -> c.isDigit() }.take(6) }, t("6 цифр из SMS", "SMS ичиндеги 6 сан"), "reg_sms_code", KeyboardType.Number)
                                    FilledTonalButton(
                                        enabled = !smsBusy && smsCode.length == 6,
                                        onClick = { smsBusy = true; smsMessage = null; smsScope.launch { smsMessage = phoneCodes.confirm(phone, smsCode) { if (signedOut) rememberPhoneStep() }; if (smsMessage == null) confirmedPhone = digits; smsBusy = false } },
                                        modifier = Modifier.testTag("reg_confirm_code")
                                    ) { Text(t("Подтвердить", "Тастыктоо")) }
                                }
                                smsMessage?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                        RegField(email, { email = it.trim().take(80) }, t("Электронная почта", "Электрондук почта"), "reg_email", KeyboardType.Email)
                        if (email.isNotBlank() && !emailOk) {
                            Text(t("Введите почту: name@gmail.com", "Почтаны жазыңыз: name@gmail.com"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        RegField(birthDate, { birthDate = formatRuDateInput(it) }, t("Дата рождения (ДД.ММ.ГГГГ)", "Туулган күнү (КК.АА.ЖЖЖЖ)"), "reg_birth", KeyboardType.Number)
                        val cAge = ageFromRuDate(birthDate)
                        if (birthDate.length == 10 && (cAge == null || cAge < MIN_COURIER_AGE)) {
                            Text(t("Курьером можно стать с $MIN_COURIER_AGE лет", "Курьер болууга $MIN_COURIER_AGE жаштан тартып болот"), color = Color(0xFFC62828), style = MaterialTheme.typography.bodySmall)
                        }
                        Text(t("Город работы", "Иштөө шаары"), fontWeight = FontWeight.SemiBold, color = KgInk)
                        ChipRow(KgGeoCatalog.cities.map { it.name }, city) { city = it }
                        Text(t("Как доставляете", "Кантип жеткиресиз"), fontWeight = FontWeight.SemiBold, color = KgInk)
                        ChipRow(COURIER_TRANSPORT, courierTransport, ::choiceLabel) { courierTransport = it }
                        RegField(passport, { passport = it.uppercase().take(20) }, t("Номер паспорта (ID-карты)", "Паспорттун (ID-картанын) номери"), "reg_passport")
                        CameraOnlyNote()
                        RegPhoto.PASSENGER.forEach { k -> PhotoSlot(k, photos[k], { photos.remove(k) }) { photos[k] = it } }
                    }

                    RegStep.DRIVER_DOCS -> {
                        OrdersAfterRegistrationNote()
                        Text(
                            t("Расскажите о себе. Дальше понадобятся паспорт, права и техпаспорт.", "Өзүңүз жөнүндө жазыңыз. Андан кийин паспорт, күбөлүк жана техпаспорт керек болот."),
                            color = KgInk.copy(alpha = 0.75f)
                        )
                        RegField(fullName, { fullName = it }, t("ФИО (как в паспорте)", "Аты-жөнү (паспорттогудай)"), "reg_full_name")
                        RegField(phone, { phone = it.filter { c -> c.isDigit() || c == '+' } }, t("Телефон", "Телефон"), "reg_phone", KeyboardType.Phone)
                        if (phone.isNotBlank() && com.example.ui.components.normalizeKgPhone(phone) == null) {
                            Text(t("Регистрация только с номером Кыргызстана: +996 555 123 456", "Каттоо Кыргызстандын номери менен гана: +996 555 123 456"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        RegField(email, { email = it.trim().take(80) }, t("Электронная почта", "Электрондук почта"), "reg_email", KeyboardType.Email)
                        if (email.isNotBlank() && !emailOk) {
                            Text(t("Введите почту: name@gmail.com", "Почтаны жазыңыз: name@gmail.com"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        RegField(birthDate, { birthDate = formatRuDateInput(it) }, t("Дата рождения (ДД.ММ.ГГГГ)", "Туулган күнү (КК.АА.ЖЖЖЖ)"), "reg_birth", KeyboardType.Number)
                        val age = ageFromRuDate(birthDate)
                        if (birthDate.length == 10 && (age == null || age < MIN_DRIVER_AGE)) {
                            Text(t("Водителем можно стать с $MIN_DRIVER_AGE лет", "Айдоочу болууга $MIN_DRIVER_AGE жаштан тартып болот"), color = Color(0xFFC62828), style = MaterialTheme.typography.bodySmall)
                        }
                        Text(t("Город работы", "Иштөө шаары"), fontWeight = FontWeight.SemiBold, color = KgInk)
                        ChipRow(KgGeoCatalog.cities.map { it.name }, city) { city = it }
                        CameraOnlyNote()
                        PhotoSlot(RegPhoto.DRIVER_FACE, photos[RegPhoto.DRIVER_FACE], { photos.remove(RegPhoto.DRIVER_FACE) }) { photos[RegPhoto.DRIVER_FACE] = it }
                    }

                    RegStep.DRIVER_ID -> {
                        CameraOnlyNote()
                        DRIVER_ID_PHOTOS.forEach { k -> PhotoSlot(k, photos[k], { photos.remove(k) }) { photos[k] = it } }
                    }

                    RegStep.DRIVER_PARK -> {
                        Text(t("Как вы работаете", "Кантип иштейсиз"), fontWeight = FontWeight.SemiBold, color = KgInk)
                        ChipRow(listOf("Самозанятый", "ИП", "Через таксопарк"), workType, ::choiceLabel) { workType = it }
                        if (workType == "Через таксопарк") {
                            val context = androidx.compose.ui.platform.LocalContext.current
                            val parkNames by produceState(emptyList<String>()) { value = com.example.data.firebase.TaxiParkRepository(context).activeNames() }
                            // A chosen park is picked from the list; "Другой" lets the driver type one that is not there.
                            var otherPark by rememberSaveable { mutableStateOf(false) }
                            if (parkNames.isNotEmpty()) {
                                Text(t("Выберите таксопарк", "Таксопаркты тандаңыз"), fontWeight = FontWeight.SemiBold, color = KgInk)
                                ChipRow(parkNames + OTHER_PARK, if (otherPark) OTHER_PARK else parkNames.firstOrNull { it.take(24) == parkName } ?: "", { if (it == OTHER_PARK) t("Другой", "Башка") else it }) { pick ->
                                    if (pick == OTHER_PARK) { otherPark = true; parkName = "" } else { otherPark = false; parkName = pick.take(24) }
                                }
                            }
                            if (parkNames.isEmpty() || otherPark) {
                                RegField(parkName, { parkName = it.take(24) }, t("Название таксопарка", "Таксопарктын аты"), "reg_park")
                            }
                        }
                    }

                    RegStep.DRIVER_TECH -> {
                        CameraOnlyNote()
                        PhotoSlot(RegPhoto.TECH_PASSPORT, photos[RegPhoto.TECH_PASSPORT], { photos.remove(RegPhoto.TECH_PASSPORT) }) { photos[RegPhoto.TECH_PASSPORT] = it }
                    }

                    RegStep.DRIVER_CAR -> {
                        Text(t("Тип машины", "Унаанын түрү"), fontWeight = FontWeight.SemiBold, color = KgInk)
                        ChipFlow(com.example.data.model.VehicleType.entries.map { it.label }, vehicleType.label) { label ->
                            val t = com.example.data.model.VehicleType.entries.first { it.label == label }
                            if (t != vehicleType) { vehicleType = t; make = ""; model = "" }
                        }
                        Text(t("Марка", "Маркасы"), fontWeight = FontWeight.SemiBold, color = KgInk)
                        ChipFlow(CarCatalog.makesFor(vehicleType).map { it.name }, make) { make = it; model = "" }
                        if (make.isNotBlank()) {
                            Text(if (vehicleType == com.example.data.model.VehicleType.TRUCK) t("Модель и грузоподъёмность", "Модели жана жүк көтөрүмдүүлүгү") else t("Модель", "Модели"), fontWeight = FontWeight.SemiBold, color = KgInk)
                            ChipFlow(CarCatalog.modelsOf(make, vehicleType).map { it.name }, model) { model = it }
                        }
                        Text(t("Год выпуска", "Чыгарылган жылы"), fontWeight = FontWeight.SemiBold, color = KgInk)
                        ChipRow(CarCatalog.years.map { it.toString() }, year?.toString().orEmpty()) { year = it.toInt() }
                        Text(t("Цвет", "Түсү"), fontWeight = FontWeight.SemiBold, color = KgInk)
                        ChipFlow(CarCatalog.colors, color) { color = it }
                        RegField(plate, { plate = it.uppercase().take(12) }, t("Госномер (например 01KG123ABC)", "Мамлекеттик номер (мисалы 01KG123ABC)"), "reg_plate")
                        Text(t("Мест для пассажиров (с передним)", "Жүргүнчүлөргө орундар (алдыңкысы менен)"), fontWeight = FontWeight.SemiBold, color = KgInk)
                        ChipRow(com.example.util.CarSeats.CHOICES.map { it.toString() }, carSeats.takeIf { it > 0 }?.toString().orEmpty()) { carSeats = it.toInt() }
                        // Options that add tariffs.
                        if (vehicleType == com.example.data.model.VehicleType.CAR || vehicleType == com.example.data.model.VehicleType.BUS) {
                            Text(t("Дополнительно", "Кошумча"), fontWeight = FontWeight.SemiBold, color = KgInk)
                            OptionCheck(t("Есть детское кресло — тариф «Детский»", "Балдар отургучу бар — «Балдар» тарифи"), childSeat) { childSeat = it }
                            OptionCheck(t("Я женщина-водитель — тариф «Леди-такси»", "Мен аял айдоочумун — «Леди-такси» тарифи"), ladyDriver) { ladyDriver = it }
                            OptionCheck(t("Беру курьерские заказы — тариф «Курьер»", "Курьердик буйрутма алам — «Курьер» тарифи"), courier) { courier = it }
                            OptionCheck(t("Есть рампа или подъёмник для коляски — «Инва-такси»", "Коляска үчүн пандус же көтөргүч бар — «Инва-такси»"), wheelchair) { wheelchair = it }
                            if (vehicleType == com.example.data.model.VehicleType.CAR && (experience.toIntOrNull() ?: 0) >= 5) {
                                OptionCheck(t("Стаж от 5 лет, готов быть трезвым водителем", "Стажым 5 жылдан ашык, соо айдоочу болууга даярмын"), soberDriver) { soberDriver = it }
                            }
                        }
                        if (vehicleType == com.example.data.model.VehicleType.TRUCK) {
                            Text(t("Дополнительно", "Кошумча"), fontWeight = FontWeight.SemiBold, color = KgInk)
                            OptionCheck(t("Работаю с грузчиками — тариф «Грузчики»", "Жүк ташуучулар менен иштейм — «Жүк ташуучулар» тарифи"), loaders) { loaders = it }
                        }
                        val y = year
                        if (make.isNotBlank() && model.isNotBlank() && y != null) {
                            val tariffs = CarCatalog.tariffsFor(make, model, y, vehicleType, com.example.data.model.DriverOptions(childSeat, ladyDriver, soberDriver && (experience.toIntOrNull() ?: 0) >= 5, courier, wheelchair, loaders))
                            TariffResultCard(tariffs)
                        }
                    }

                    RegStep.DRIVER_PHOTOS -> {
                        Text(
                            t("Сфотографируйте автомобиль со всех сторон при хорошем свете. Номер должен быть виден спереди и сзади.", "Унааны жакшы жарыкта бардык тарабынан тартыңыз. Номер алдынан жана артынан көрүнүшү керек."),
                            color = KgInk.copy(alpha = 0.75f)
                        )
                        RegPhoto.CAR.forEach { kind ->
                            PhotoSlot(kind, photos[kind], { photos.remove(kind) }) { photos[kind] = it }
                        }
                    }

                    RegStep.DRIVER_STATUS -> DriverStatusStep(driverStatus, registration?.rejectReason) {
                        step = RegStep.CHOICE
                    }
                }
            }

            // Only Kyrgyz numbers (+996) can register.
            val phoneOk = com.example.ui.components.normalizeKgPhone(phone) != null
            // Bottom button
            val canContinue = when (step) {
                RegStep.CHOICE, RegStep.DRIVER_STATUS -> false
                RegStep.PHONE -> phoneOk &&
                    (!phoneCodeOn || com.example.ui.components.normalizeKgPhone(phone)?.filter { it.isDigit() }.let { n -> n != null && (confirmedPhone == n || phoneCodes.confirmedDigits() == n) })
                RegStep.PASSENGER -> fullName.trim().length >= 3 && phoneOk &&
                    passport.length >= 6 && RegPhoto.PASSENGER.all { photos[it] != null }
                RegStep.COURIER_DOCS -> fullName.trim().length >= 3 && phoneOk && emailOk &&
                    passport.length >= 6 && (ageFromRuDate(birthDate) ?: 0) >= MIN_COURIER_AGE &&
                    RegPhoto.PASSENGER.all { photos[it] != null }
                RegStep.DRIVER_DOCS -> fullName.trim().length >= 3 && phoneOk && emailOk &&
                    (!phoneCodeOn || com.example.ui.components.normalizeKgPhone(phone)?.filter { it.isDigit() }.let { n -> n != null && (confirmedPhone == n || phoneCodes.confirmedDigits() == n) }) &&
                    (ageFromRuDate(birthDate) ?: 0) >= MIN_DRIVER_AGE &&
                    photos[RegPhoto.DRIVER_FACE] != null
                RegStep.DRIVER_ID -> DRIVER_ID_PHOTOS.all { photos[it] != null }
                RegStep.DRIVER_PARK -> workType != "Через таксопарк" || parkName.trim().length >= 2
                RegStep.DRIVER_TECH -> photos[RegPhoto.TECH_PASSPORT] != null
                RegStep.DRIVER_CAR -> make.isNotBlank() && model.isNotBlank() && year != null && color.isNotBlank() &&
                    carSeats in com.example.util.CarSeats.CHOICES && plate.length >= 5 && CarCatalog.tariffsFor(make, model, year ?: 0, vehicleType, com.example.data.model.DriverOptions(childSeat, ladyDriver, soberDriver && (experience.toIntOrNull() ?: 0) >= 5, courier, wheelchair, loaders)).isNotEmpty()
                RegStep.DRIVER_PHOTOS -> RegPhoto.CAR.all { photos[it] != null }
            }
            if (step != RegStep.CHOICE && step != RegStep.DRIVER_STATUS) {
                Surface(color = Color.White, shadowElevation = 8.dp) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        if (!canContinue && !sending) {
                            Text(
                                when (step) {
                                    RegStep.PHONE -> t("Введите номер +996 и подтвердите его кодом из SMS", "+996 номерин жазып, SMS-код менен тастыктаңыз")
                                    RegStep.DRIVER_PHOTOS -> t("Нужны все 7 фото", "7 сүрөттүн баары керек")
                                    RegStep.PASSENGER -> t("Заполните поля и снимите паспорт с двух сторон и селфи с паспортом", "Талааларды толтуруп, паспортту эки тарабынан жана паспорт кармаган селфини тартыңыз")
                                    RegStep.COURIER_DOCS -> t("Нужно: почта, возраст от $MIN_COURIER_AGE лет, паспорт с двух сторон и селфи с паспортом", "Керек: почта, $MIN_COURIER_AGE жаштан өйдө, паспорттун эки тарабы жана паспорт менен селфи")
                                    RegStep.DRIVER_DOCS -> t("Нужно: имя, подтверждённый телефон, почта, возраст от $MIN_DRIVER_AGE лет и ваше фото", "Керек: аты-жөнү, тастыкталган телефон, почта, $MIN_DRIVER_AGE жаштан өйдө жана сиздин сүрөтүңүз")
                                    RegStep.DRIVER_ID -> t("Снимите паспорт и права с двух сторон", "Паспорт менен күбөлүктү эки тарабынан тартыңыз")
                                    RegStep.DRIVER_PARK -> t("Напишите название таксопарка", "Таксопарктын атын жазыңыз")
                                    RegStep.DRIVER_TECH -> t("Снимите техпаспорт", "Техпаспортту тартыңыз")
                                    RegStep.DRIVER_CAR -> t("Выберите марку, модель, год, цвет, число мест и введите номер", "Марканы, моделди, жылды, түстү, орундардын санын тандап, номерди жазыңыз")
                                    else -> t("Заполните все поля и добавьте фото документов", "Бардык талааларды толтуруп, документтердин сүрөтүн кошуңуз")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = KgInk.copy(alpha = 0.6f),
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }
                        Button(
                            onClick = {
                                when (step) {
                                    RegStep.PASSENGER -> onRegisterPassenger(fullName, com.example.ui.components.normalizeKgPhone(phone) ?: phone, passport, RegPhoto.PASSENGER.associateWith { photos.getValue(it) })
                                    RegStep.COURIER_DOCS -> onRegisterDriver(
                                        // The database expects car and licence fields; a courier has neither.
                                        DriverRegistration(
                                            fullName = fullName,
                                            phone = com.example.ui.components.normalizeKgPhone(phone) ?: phone,
                                            city = city,
                                            passportNumber = passport,
                                            licenseNumber = t("НЕ ТРЕБУЕТСЯ", "ТАЛАП КЫЛЫНБАЙТ"),
                                            experienceYears = 0,
                                            payPhone = com.example.ui.components.normalizeKgPhone(phone) ?: phone,
                                            carMake = t("Курьер", "Курьер"),
                                            carModel = courierTransport,
                                            carYear = 0,
                                            carColor = "",
                                            plate = "КУРЬЕР",
                                            tariffs = listOf("courier"),
                                            birthDate = birthDate,
                                            workType = t("Курьер", "Курьер"),
                                            email = email.trim()
                                        ),
                                        RegPhoto.PASSENGER.associateWith { photos.getValue(it) }
                                    )
                                    RegStep.PHONE -> {
                                        // Phone done: remember it and the role, then show the map; orders stay closed until the application is approved.
                                        val saved = com.example.util.RegistrationDraft.load(appContext).toMutableMap()
                                        saved["phone"] = com.example.ui.components.normalizeKgPhone(phone) ?: phone
                                        saved["role"] = chosenRole
                                        saved["phoneDone"] = "true"
                                        com.example.util.RegistrationDraft.save(appContext, saved)
                                        com.example.util.CourierMode.saveRole(appContext, chosenRole)
                                        onClose()
                                    }
                                    RegStep.DRIVER_DOCS -> step = RegStep.DRIVER_ID
                                    RegStep.DRIVER_ID -> step = RegStep.DRIVER_PARK
                                    RegStep.DRIVER_PARK -> step = RegStep.DRIVER_CAR
                                    RegStep.DRIVER_CAR -> { com.example.util.CarSeats.set(regContext, carSeats); step = RegStep.DRIVER_TECH }
                                    RegStep.DRIVER_TECH -> step = RegStep.DRIVER_PHOTOS
                                    RegStep.DRIVER_PHOTOS -> onRegisterDriver(
                                        DriverRegistration(
                                            fullName = fullName,
                                            phone = com.example.ui.components.normalizeKgPhone(phone) ?: phone,
                                            city = city,
                                            passportNumber = t("НЕ ТРЕБУЕТСЯ", "ТАЛАП КЫЛЫНБАЙТ"),
                                            licenseNumber = t("НЕ ТРЕБУЕТСЯ", "ТАЛАП КЫЛЫНБАЙТ"),
                                            experienceYears = experience.toIntOrNull() ?: 0,
                                            payPhone = com.example.ui.components.normalizeKgPhone(phone) ?: phone,
                                            carMake = make,
                                            carModel = model,
                                            carYear = year ?: 0,
                                            carColor = color,
                                            plate = plate,
                                            tariffs = CarCatalog.tariffsFor(make, model, year ?: 0, vehicleType, com.example.data.model.DriverOptions(childSeat, ladyDriver, soberDriver && (experience.toIntOrNull() ?: 0) >= 5, courier, wheelchair, loaders)),
                                            birthDate = birthDate,
                                            // The server takes up to 30 characters.
                                            workType = if (workType == "Через таксопарк") "Парк: ${parkName.trim()}".take(30) else workType,
                                            insuranceUntil = "",
                                            taxiLicenseUntil = "",
                                            email = email.trim()
                                        ),
                                        photos.toMap()
                                    )
                                    else -> Unit
                                }
                            },
                            enabled = canContinue && !sending,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = KgTurquoise, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth().height(56.dp).testTag("reg_continue")
                        ) {
                            if (sending) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(t("Отправляем…", "Жөнөтүлүүдө…"))
                            } else {
                                Text(
                                    when (step) {
                                        RegStep.PASSENGER -> t("Завершить регистрацию", "Каттоону аяктоо")
                                        RegStep.COURIER_DOCS -> t("Отправить на проверку", "Текшерүүгө жөнөтүү")
                                        RegStep.DRIVER_PHOTOS -> t("Отправить на проверку", "Текшерүүгө жөнөтүү")
                                        else -> t("Далее", "Кийинки")
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A clear notice at the top of the application: no orders until the registration is complete and checked. */
@Composable
private fun OrdersAfterRegistrationNote() {
    Surface(shape = RoundedCornerShape(16.dp), color = KgTurquoiseLight, modifier = Modifier.fillMaxWidth().testTag("reg_orders_note")) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = KgTurquoise, modifier = Modifier.size(28.dp))
            Text(
                t("Заказы будут доступны только после полной регистрации: заполните анкету, документы подтвердит администрация.", "Буйрутмалар толук каттоодон кийин гана жеткиликтүү болот: анкетаны толтуруңуз, документтерди администрация тастыктайт."),
                fontWeight = FontWeight.Bold,
                color = KgInk
            )
        }
    }
}

@Composable
private fun ChoiceStep(onPassenger: () -> Unit, onDriver: () -> Unit, onCourier: () -> Unit, showPassenger: Boolean = true, onSkip: (() -> Unit)? = null, onGoogle: (() -> Unit)? = null) {
    Spacer(Modifier.height(12.dp))
    Text(
        com.example.i18n.t("Кто вы?", "Сиз кимсиз?"),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.ExtraBold,
        color = KgInk,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
    Text(
        t("Выберите, как будете пользоваться ${com.example.util.AppKind.title}", "${com.example.util.AppKind.title} тиркемесин кантип колдоносуз, тандаңыз"),
        color = KgInk.copy(alpha = 0.7f),
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(8.dp))
    if (showPassenger) RoleCard(
        icon = Icons.Default.Person,
        title = com.example.i18n.t("Пассажир", "Жүргүнчү"),
        subtitle = t("Заказываю такси и межгород.\nНужен только паспорт.", "Такси жана шаар аралык буйрутма берем.\nПаспорт гана керек."),
        filled = true,
        tag = "reg_choice_passenger",
        onClick = onPassenger
    )
    RoleCard(
        icon = Icons.Default.DirectionsCar,
        title = com.example.i18n.t("Водитель", "Айдоочу"),
        subtitle = t("Зарабатываю на своём авто.\nНужны паспорт, права и фото машины.", "Өз унаам менен акча табам.\nПаспорт, күбөлүк жана унаанын сүрөтү керек."),
        filled = false,
        tag = "reg_choice_driver",
        onClick = onDriver
    )
    RoleCard(
        icon = Icons.Default.DeliveryDining,
        title = com.example.i18n.t("Курьер", "Курьер"),
        subtitle = t("Доставляю еду и продукты.\nНужен только паспорт.", "Тамак жана азык-түлүк жеткирем.\nПаспорт гана керек."),
        filled = false,
        tag = "reg_choice_courier",
        onClick = onCourier
    )
    if (onGoogle != null) {
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onGoogle, modifier = Modifier.fillMaxWidth().testTag("reg_choice_google")) {
            Text(com.example.i18n.t("Уже есть аккаунт? Войти через Google", "Аккаунт барбы? Google аркылуу кирүү"), color = com.example.ui.theme.KgTurquoiseDark, fontWeight = FontWeight.Bold)
        }
    }
    if (onSkip != null) {
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onSkip, modifier = Modifier.fillMaxWidth().testTag("reg_choice_skip")) {
            Text(com.example.i18n.t("Пропустить", "Өткөрүп жиберүү"), color = com.example.ui.theme.KgTurquoiseDark, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun RoleCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    filled: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = if (filled) KgTurquoise else Color.White,
        border = if (filled) null else BorderStroke(2.dp, KgTurquoise),
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp).testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(if (filled) Color.White.copy(alpha = 0.22f) else KgTurquoiseLight),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = if (filled) Color.White else KgTurquoise, modifier = Modifier.size(36.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (filled) Color.White else KgInk
                )
                Text(subtitle, color = if (filled) Color.White.copy(alpha = 0.9f) else KgInk.copy(alpha = 0.7f))
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = if (filled) Color.White else KgTurquoise)
        }
    }
}

@Composable
private fun RegField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    tag: String,
    keyboard: KeyboardType = KeyboardType.Text
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = KgTurquoise,
            focusedLabelColor = KgTurquoise,
            cursorColor = KgTurquoise,
            focusedContainerColor = Color.White,
            unfocusedContainerColor = Color.White
        ),
        modifier = Modifier.fillMaxWidth().testTag(tag)
    )
}

@Composable
private fun ChipRow(items: List<String>, selected: String, label: (String) -> String = { it }, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { item ->
            FilterChip(
                selected = item == selected,
                onClick = { onSelect(item) },
                label = { Text(label(item)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = KgTurquoise,
                    selectedLabelColor = Color.White,
                    containerColor = Color.White
                )
            )
        }
    }
}

/** Chips that wrap onto new lines: every option is visible without side scrolling. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipFlow(items: List<String>, selected: String, onSelect: (String) -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { item ->
            FilterChip(
                selected = item == selected,
                onClick = { onSelect(item) },
                label = { Text(item) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = KgTurquoise,
                    selectedLabelColor = Color.White,
                    containerColor = Color.White
                )
            )
        }
    }
}

@Composable
private fun TariffResultCard(tariffs: List<String>) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (tariffs.isEmpty()) Color(0xFFFFEBEE) else KgTurquoiseLight,
        modifier = Modifier.fillMaxWidth().testTag("reg_tariff_result")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (tariffs.isEmpty()) {
                Text(t("Авто не подходит", "Унаа туура келбейт"), fontWeight = FontWeight.Bold, color = Color(0xFFC62828))
                Text(t("Принимаем легковые от ${CarCatalog.MIN_YEAR} года, грузовые и эвакуаторы от ${CarCatalog.MIN_YEAR_TRUCK} года.", "Жеңил унаалар ${CarCatalog.MIN_YEAR}-жылдан, жүк ташуучу жана эвакуаторлор ${CarCatalog.MIN_YEAR_TRUCK}-жылдан кабыл алынат."), color = KgInk)
            } else {
                Text(t("Ваше авто подходит для тарифов:", "Унааңыз төмөнкү тарифтерге туура келет:"), fontWeight = FontWeight.Bold, color = KgInk)
                Text(
                    tariffs.joinToString(" • ") { CarCatalog.tariffLabel(it) },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = KgTurquoise
                )
                Text(
                    t("Тарифы выбраны автоматически по типу машины, модели и году: Комфорт — с ${CarCatalog.COMFORT_MIN_YEAR}, Комфорт+ — с ${CarCatalog.COMFORT_PLUS_MIN_YEAR}, Бизнес — с ${CarCatalog.BUSINESS_MIN_YEAR}, Премиум — с ${CarCatalog.PREMIUM_MIN_YEAR} года. Грузовые — по грузоподъёмности.", "Тарифтер унаанын түрү, модели жана жылы боюнча автоматтык тандалды: Комфорт — ${CarCatalog.COMFORT_MIN_YEAR}-жылдан, Комфорт+ — ${CarCatalog.COMFORT_PLUS_MIN_YEAR}, Бизнес — ${CarCatalog.BUSINESS_MIN_YEAR}, Премиум — ${CarCatalog.PREMIUM_MIN_YEAR}-жылдан. Жүк унаалары — жүк көтөрүмдүүлүгү боюнча."),
                    style = MaterialTheme.typography.bodySmall,
                    color = KgInk.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
private fun DriverStatusStep(status: String?, rejectReason: String?, onReapply: () -> Unit) {
    Spacer(Modifier.height(24.dp))
    val (icon, title, text) = when (status) {
        "approved" -> Triple(Icons.Default.CheckCircle, t("Вы водитель KG Taxi", "Сиз KG Taxi айдоочусусуз"), t("Откройте приложение «KG Driver» и нажмите GO, чтобы выйти на линию.", "«KG Driver» тиркемесин ачып, линияга чыгуу үчүн GO басыңыз."))
        "rejected" -> Triple(Icons.Default.Cancel, t("Заявка отклонена", "Арыз четке кагылды"), rejectReason ?: t("Документы не прошли проверку.", "Документтер текшерүүдөн өткөн жок."))
        else -> Triple(Icons.Default.HourglassTop, t("Заявка на проверке", "Арыз текшерилүүдө"), t("Администрация проверит документы и фото авто. Мы сообщим, когда откроется экран водителя.", "Администрация документтерди жана унаанын сүрөтүн текшерет. Айдоочу экраны ачылганда кабарлайбыз."))
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = KgTurquoise, modifier = Modifier.size(72.dp))
    }
    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = KgInk,
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    Text(text, color = KgInk.copy(alpha = 0.75f), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    if (status == "rejected") {
        Button(
            onClick = onReapply,
            colors = ButtonDefaults.buttonColors(containerColor = KgTurquoise),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) { Text(t("Подать заново", "Кайра тапшыруу")) }
    }
}

/** One photo: preview, "Сфотографировать" (camera) and "Из галереи". */
@Composable
private fun CameraOnlyNote() {
    Surface(shape = RoundedCornerShape(14.dp), color = KgTurquoiseLight, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = KgTurquoise, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                t("Фото делаются только камерой, прямо сейчас — так мы убеждаемся, что документы ваши.", "Сүрөттөр азыр гана камера менен тартылат — документтер сиздики экенине ушинтип ишенебиз."),
                style = MaterialTheme.typography.bodySmall,
                color = KgInk
            )
        }
    }
}

@Composable
internal fun PhotoSlot(kind: RegPhoto, uri: Uri?, onRemove: (() -> Unit)? = null, onPicked: (Uri) -> Unit) {
    val context = LocalContext.current
    val camera = com.example.ui.components.rememberFrameCamera(onPicked)
    var preview by remember(uri) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(uri) {
        preview = uri?.let { u ->
            withContext(Dispatchers.IO) {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
                    context.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, opts) }?.asImageBitmap()
                }.getOrNull()
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
        border = BorderStroke(1.dp, if (uri != null) KgTurquoise else Color(0xFFD5E3E5)),
        modifier = Modifier.fillMaxWidth().testTag("reg_photo_${kind.id}")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(76.dp).clip(RoundedCornerShape(12.dp)).background(KgTurquoiseLight),
                contentAlignment = Alignment.Center
            ) {
                val img = preview
                if (img != null) {
                    Image(img, contentDescription = kind.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = KgTurquoise)
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (uri != null) Icon(Icons.Default.CheckCircle, contentDescription = t("Готово", "Даяр"), tint = KgTurquoise, modifier = Modifier.size(18.dp))
                    Text(kind.title, fontWeight = FontWeight.SemiBold, color = KgInk)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { camera(kind) },
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = KgTurquoiseLight, contentColor = KgInk),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (uri == null) t("Снять", "Тартуу") else t("Переснять", "Кайра тартуу"))
                    }
                    if (uri != null && onRemove != null) androidx.compose.material3.IconButton(onClick = onRemove, modifier = Modifier.testTag("reg_photo_delete_${kind.id}")) {
                        Icon(Icons.Default.Delete, contentDescription = t("Удалить фото", "Сүрөттү өчүрүү"), tint = KgInk)
                    }
                }
            }
        }
    }
}


@Composable
private fun OptionCheck(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onChange,
            colors = CheckboxDefaults.colors(checkedColor = KgTurquoise)
        )
        Text(text, color = KgInk, style = MaterialTheme.typography.bodyMedium)
    }
}


const val MIN_DRIVER_AGE = 21
const val MIN_DRIVER_EXPERIENCE = 3

/** Typing helper: keeps digits and puts dots, "01011990" -> "01.01.1990". */
fun formatRuDateInput(raw: String): String {
    val d = raw.filter { it.isDigit() }.take(8)
    return buildString {
        d.forEachIndexed { i, ch ->
            if (i == 2 || i == 4) append('.')
            append(ch)
        }
    }
}

/** "ДД.ММ.ГГГГ" -> millis at the start of that day, or null. */
fun parseRuDate(s: String): Long? {
    if (s.length != 10) return null
    return runCatching {
        val f = java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.US).apply { isLenient = false }
        f.parse(s)?.time
    }.getOrNull()
}

/** Full years from a birth date "ДД.ММ.ГГГГ". */
fun ageFromRuDate(s: String): Int? {
    val born = parseRuDate(s) ?: return null
    val b = java.util.Calendar.getInstance().apply { timeInMillis = born }
    val now = java.util.Calendar.getInstance()
    var age = now.get(java.util.Calendar.YEAR) - b.get(java.util.Calendar.YEAR)
    if (now.get(java.util.Calendar.DAY_OF_YEAR) < b.get(java.util.Calendar.DAY_OF_YEAR)) age--
    return age.takeIf { it in 0..120 }
}
