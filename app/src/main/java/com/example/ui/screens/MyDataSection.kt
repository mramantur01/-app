package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.i18n.t
import com.example.ui.KgTaxiUiState
import com.example.ui.KgTaxiViewModel
import com.example.ui.components.PhotoActionsDialog
import com.example.util.MyData
import com.example.util.photo
import com.example.util.savePhoto

/** The passenger's own photo, or null. */
@Composable
fun rememberMyPhoto(version: Int = 0): ImageBitmap? {
    val context = LocalContext.current
    return remember(version) {
        val file = MyData.photo(context)
        if (file.exists()) android.graphics.BitmapFactory.decodeFile(file.path)?.asImageBitmap() else null
    }
}

@Composable
private fun MyPhoto() {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    var choosing by remember { mutableStateOf(false) }
    var shot by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    fun take(uri: android.net.Uri) {
        if (MyData.savePhoto(context, uri)) version++
        else android.widget.Toast.makeText(context, t("Не удалось открыть фото. Снимите ещё раз.", "Сүрөт ачылган жок. Кайра тартыңыз."), android.widget.Toast.LENGTH_SHORT).show()
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) shot?.let { take(android.net.Uri.parse(it)) }
    }
    val openCamera = {
        val dir = java.io.File(context.cacheDir, "delivery").apply { mkdirs() }
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", java.io.File(dir, "me_${System.currentTimeMillis()}.jpg"))
        shot = uri.toString()
        camera.launch(uri)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) openCamera() }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) take(uri) }
    val photo = rememberMyPhoto(version)

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().clickable { choosing = true }.testTag("my_photo")) {
        if (photo != null) Image(photo, contentDescription = t("Ваше фото", "Сүрөтүңүз"), contentScale = ContentScale.Crop, modifier = Modifier.size(96.dp).clip(CircleShape))
        else Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(56.dp))
        Text(if (photo == null) t("Добавить фото", "Сүрөт кошуу") else t("Изменить фото", "Сүрөттү өзгөртүү"), style = MaterialTheme.typography.bodySmall)
    }
    if (choosing) PhotoActionsDialog(
        title = t("Ваше фото", "Сүрөтүңүз"),
        onCamera = {
            val allowed = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (allowed) openCamera() else permission.launch(android.Manifest.permission.CAMERA)
        },
        onGallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onDelete = if (photo != null) ({ MyData.photo(context).delete(); version++ }) else null,
        onDismiss = { choosing = false }
    )
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: String, tag: String, type: KeyboardType = KeyboardType.Text) {
    OutlinedTextField(
        value = value, onValueChange = { onChange(it.take(60)) }, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type), modifier = Modifier.fillMaxWidth().testTag(tag)
    )
}

/** Everything about the passenger on one page: photo, contacts, wishes for every ride and how to pay. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MyDataSection(state: KgTaxiUiState, viewModel: KgTaxiViewModel, saveLabel: String) {
    val context = LocalContext.current
    var name by remember(state.profile.displayName) { mutableStateOf(state.profile.displayName) }
    var phone by remember(state.profile.phone) { mutableStateOf(state.profile.phone) }
    var email by remember(state.profile.email) { mutableStateOf(state.profile.email) }
    var second by remember { mutableStateOf(MyData.text(context, "second_phone")) }
    var sos by remember { mutableStateOf(MyData.text(context, "sos_phone")) }
    var birth by remember { mutableStateOf(MyData.text(context, "birth")) }
    var gender by remember { mutableStateOf(MyData.text(context, "gender")) }

    var addressFor by remember { mutableStateOf<Boolean?>(null) }
    com.example.ui.components.DeepGreen { Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MyPhoto()
            Field(name, { name = it }, t("Имя", "Аты"), "profile_name_input")
            Field(phone, { phone = it }, t("Телефон (для водителя и SOS)", "Телефон (айдоочу жана SOS үчүн)"), "profile_phone_input", KeyboardType.Phone)
            Field(second, { second = it }, t("WhatsApp или второй номер", "WhatsApp же экинчи номер"), "profile_second_phone", KeyboardType.Phone)
            Field(sos, { sos = it }, t("Телефон близкого (для SOS)", "Жакын адамдын телефону (SOS үчүн)"), "profile_sos_phone", KeyboardType.Phone)
            Field(birth, { birth = formatRuDateInput(it) }, t("Дата рождения (дд.мм.гггг)", "Туулган күнү (кк.аа.жжжж)"), "profile_birth")
            Field(email, { email = it }, t("Эл. почта", "Эл. почта"), "profile_email", KeyboardType.Email)
            listOf(true, false).forEach { home ->
                val value = if (home) state.profile.homeAddress else state.profile.workAddress
                OutlinedButton(onClick = { addressFor = home }, modifier = Modifier.fillMaxWidth().testTag(if (home) "my_home" else "my_work")) {
                    Column(Modifier.fillMaxWidth()) {
                        Text(if (home) t("Домой", "Үйгө") else t("На работу", "Жумушка"), fontWeight = FontWeight.Bold)
                        Text(value.ifBlank { t("указать адрес", "даректи көрсөтүү") }, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t("Пол", "Жынысы"), modifier = Modifier.weight(1f))
                FilterChip(selected = gender == "m", onClick = { gender = if (gender == "m") "" else "m" }, label = { Text(t("Мужской", "Эркек")) })
                FilterChip(selected = gender == "f", onClick = { gender = if (gender == "f") "" else "f" }, label = { Text(t("Женский", "Аял")) })
            }

            Text(t("Мои пожелания в каждой поездке", "Ар бир сапардагы каалоолорум"), fontWeight = FontWeight.Bold)
            val p = state.preferences
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                @Composable
                fun chip(label: String, on: Boolean, tag: String, set: () -> Unit) =
                    FilterChip(selected = on, onClick = set, label = { Text(label) }, modifier = Modifier.testTag("wish_$tag"))
                chip(t("Тихая поездка", "Тынч сапар"), p.quietRide, "quiet") { viewModel.updatePreferences { it.copy(quietRide = !it.quietRide) } }
                chip(t("Не курить", "Тамеки тартпоо"), p.noSmoking, "no_smoking") { viewModel.updatePreferences { it.copy(noSmoking = !it.noSmoking) } }
                chip(t("Кондиционер", "Кондиционер"), p.climateAc, "ac") { viewModel.updatePreferences { it.copy(climateAc = !it.climateAc) } }
                chip(t("Детское кресло", "Балдар отургучу"), p.childSeat, "child_seat") { viewModel.updatePreferences { it.copy(childSeat = !it.childSeat) } }
                chip(t("Много багажа", "Жүк көп"), p.luggageHelp, "luggage") { viewModel.updatePreferences { it.copy(luggageHelp = !it.luggageHelp) } }
                chip(t("Не звонить, писать", "Чалбаңыз, жазыңыз"), p.noCall, "no_call") { viewModel.updatePreferences { it.copy(noCall = !it.noCall) } }
                chip(t("Женщина-водитель", "Аял айдоочу"), p.femaleDriver, "female_driver") { viewModel.updatePreferences { it.copy(femaleDriver = !it.femaleDriver) } }
                chip(t("С животным", "Жаныбар менен"), p.petFriendly, "pet") { viewModel.updatePreferences { it.copy(petFriendly = !it.petFriendly) } }
                chip(t("Коляска", "Араба"), p.stroller, "stroller") { viewModel.updatePreferences { it.copy(stroller = !it.stroller) } }
            }
            if (p.femaleDriver) Text(t("Это пожелание: водитель его увидит, но подбор только женщин пока не гарантируется.", "Бул каалоо: айдоочу көрөт, бирок аял айдоочу келери азырынча кепилденбейт."), style = MaterialTheme.typography.bodySmall)

            Text(t("Оплата по умолчанию", "Демейки төлөм"), fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = state.ridePayment != "CARD", onClick = { MyData.setPayByCard(context, false); viewModel.setRidePayment("CASH") },
                    label = { Text(t("Наличные или QR", "Накталай же QR")) }, modifier = Modifier.testTag("default_pay_cash"))
                if (state.cardPayOn) state.myCards.forEach { card ->
                    FilterChip(selected = state.ridePayment == "CARD" && card.active,
                        onClick = { MyData.setPayByCard(context, true); if (!card.active) viewModel.selectCard(card.id); viewModel.setRidePayment("CARD") },
                        label = { Text(t("Карта •••• ${card.mask}", "Карта •••• ${card.mask}")) })
                }
            }

            Button(
                onClick = {
                    MyData.setText(context, "sos_phone", sos)
                    MyData.setText(context, "birth", birth)
                    MyData.setText(context, "gender", gender)
                    MyData.setText(context, "second_phone", second)
                    viewModel.updatePreferences { it.copy(secondPhone = second.trim()) }
                    viewModel.updateProfile { it.copy(displayName = name.trim().ifBlank { it.displayName }, phone = phone.trim(), email = email.trim()) }
                    android.widget.Toast.makeText(context, t("Сохранено", "Сакталды"), android.widget.Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.align(Alignment.End).testTag("save_profile_addresses_button")
            ) { Text(saveLabel) }
        }
    } }
    // The address window keeps its usual colours.
    addressFor?.let { home -> SavedAddressDialog(home, state, viewModel) { addressFor = null } }
}
