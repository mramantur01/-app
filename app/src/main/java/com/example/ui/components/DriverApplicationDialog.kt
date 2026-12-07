package com.example.ui.components

import com.example.i18n.t
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.firebase.FirestoreSyncRepository.DriverApplication

/**
 * Application to become a KG Taxi driver. The owner checks it (documents in person or by
 * messenger for now) and gives the "driver" role in Firebase.
 */
@Composable
fun DriverApplicationDialog(
    status: String?,
    sending: Boolean,
    defaultName: String,
    defaultPhone: String,
    defaultCity: String,
    onSubmit: (DriverApplication) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!sending) onDismiss() },
        title = { Text(t("Стать водителем KG Taxi", "KG Taxi айдоочусу болуу")) },
        text = {
            when (status) {
                "pending" -> Text(
                    t("Ваша заявка на проверке. Мы свяжемся с вами по телефону. ", "Арызыңыз текшерилүүдө. Сиз менен телефон аркылуу байланышабыз.") +
                        t("После одобрения войдите в приложение «KG Водитель».", "Жактырылгандан кийин «KG Водитель» тиркемесине кириңиз.")
                )
                "rejected" -> Text(t("Заявка отклонена. Свяжитесь с поддержкой KG Taxi, чтобы узнать причину.", "Арыз четке кагылды. Себебин билүү үчүн KG Taxi колдоосу менен байланышыңыз."))
                "approved" -> Text(t("Заявка одобрена! Войдите в приложение «KG Водитель».", "Арыз жактырылды! «KG Водитель» тиркемесине кириңиз."))
                else -> ApplicationForm(sending, defaultName, defaultPhone, defaultCity, onSubmit)
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss, enabled = !sending) { Text(t("Закрыть", "Жабуу")) } }
    )
}

@Composable
private fun ApplicationForm(
    sending: Boolean,
    defaultName: String,
    defaultPhone: String,
    defaultCity: String,
    onSubmit: (DriverApplication) -> Unit
) {
    var fullName by remember { mutableStateOf(defaultName) }
    var phone by remember { mutableStateOf(defaultPhone) }
    var city by remember { mutableStateOf(defaultCity) }
    var car by remember { mutableStateOf("") }
    var plate by remember { mutableStateOf("") }
    var license by remember { mutableStateOf("") }
    var experience by remember { mutableStateOf("") }
    var payPhone by remember { mutableStateOf("") }
    var agree by remember { mutableStateOf(false) }

    val valid = fullName.trim().length >= 2 && phone.count { it.isDigit() } >= 9 &&
        car.trim().length >= 2 && plate.trim().length >= 4 && license.trim().length >= 4 &&
        experience.toIntOrNull() != null && agree

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            t("Заполните анкету. Документы (права, техпаспорт) покажете при проверке.", "Анкетаны толтуруңуз. Документтерди (күбөлүк, техпаспорт) текшерүүдө көрсөтөсүз."),
            style = MaterialTheme.typography.bodySmall
        )
        Field(t("ФИО", "Аты-жөнү"), fullName, { fullName = it }, "app_full_name", KeyboardCapitalization.Words)
        Field("Телефон", phone, { phone = it }, "app_phone", keyboardType = KeyboardType.Phone)
        Field(t("Город", "Шаар"), city, { city = it }, "app_city", KeyboardCapitalization.Words)
        Field(t("Машина: марка, модель, цвет", "Унаа: маркасы, модели, түсү"), car, { car = it }, "app_car", KeyboardCapitalization.Sentences)
        Field(t("Госномер", "Мамлекеттик номери"), plate, { plate = it.uppercase() }, "app_plate", KeyboardCapitalization.Characters)
        Field(t("Номер водительского удостоверения", "Айдоочулук күбөлүктүн номери"), license, { license = it }, "app_license", KeyboardCapitalization.Characters)
        Field(t("Стаж вождения, лет", "Айдоо стажы, жыл"), experience, { experience = it.filter { c -> c.isDigit() }.take(2) }, "app_experience",
            keyboardType = KeyboardType.Number)
        Field(t("Номер MBank / O!Деньги для оплаты (необязательно)", "Төлөм үчүн MBank / O!Деньги номери (милдеттүү эмес)"), payPhone, { payPhone = it }, "app_pay_phone",
            keyboardType = KeyboardType.Phone)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = agree, onCheckedChange = { agree = it }, modifier = Modifier.testTag("app_agree"))
            Text(
                t("Согласен на проверку документов и хранение этих данных KG Taxi", "Документтерди текшерүүгө жана бул маалыматты KG Taxi сактоосуна макулмун"),
                style = MaterialTheme.typography.bodySmall
            )
        }
        Button(
            onClick = {
                onSubmit(
                    DriverApplication(
                        fullName = fullName,
                        phone = phone,
                        city = city,
                        car = car,
                        plate = plate,
                        licenseNumber = license,
                        experienceYears = experience.toIntOrNull() ?: 0,
                        payPhone = payPhone
                    )
                )
            },
            enabled = valid && !sending,
            modifier = Modifier.fillMaxWidth().testTag("app_submit")
        ) {
            if (sending) CircularProgressIndicator(modifier = Modifier.padding0()) else Text(t("Отправить заявку", "Арыз жөнөтүү"))
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    tag: String,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(80)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = capitalization, keyboardType = keyboardType),
        modifier = Modifier.fillMaxWidth().testTag(tag)
    )
}

private fun Modifier.padding0(): Modifier = this
