package com.example.ui.components

import com.example.data.firebase.OtherAccount
import com.example.i18n.t
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Surface
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

/** Turns what people type into +996XXXXXXXXX. Returns null if it can't be a Kyrgyz mobile number. */
fun normalizeKgPhone(raw: String): String? {
    val digits = raw.filter { it.isDigit() }
    val national = when {
        digits.startsWith("996") && digits.length == 12 -> digits.drop(3)
        digits.startsWith("0") && digits.length == 10 -> digits.drop(1)
        digits.length == 9 -> digits
        else -> return null
    }
    // Kyrgyz mobile numbers are 9 digits and start with 2, 5, 7 or 9.
    if (national.first() !in "2579") return null
    return "+996$national"
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Sign-in choice: by phone number with an SMS code (Firebase Phone Auth) or with Google.
 * After a successful sign-in the app's auth listener picks the user up as usual.
 *
 * Phone sign-in must be turned on in the Firebase console (Authentication → Sign-in method → Phone),
 * and the app's SHA-1/SHA-256 must be added to the Firebase project.
 */
/** SMS sign-in needs a paid Firebase plan (codes do not arrive on the free one). */
private const val SMS_SIGN_IN = false

@Composable
fun SignInDialog(
    onSignInWithGoogle: () -> Unit,
    onDismiss: () -> Unit,
    onGuest: (String) -> Unit = {},
    onRegister: (phone: String, name: String, email: String) -> Unit = { _, _, _ -> },
    orderWaiting: Boolean = false,
    startMode: String = "choice",
    /** The person has registered by phone number: only Google or an e-mail is left to add, nothing is asked again. */
    byPhone: Boolean = false,
    /** A ride is running: another account is not opened now, the ride would vanish from the screen. */
    rideRunning: Boolean = false,
    /** Signed in by e-mail. [guest]: the account by phone number only that was here before, null if there was none. */
    onSignedIn: (guest: String?) -> Unit = {},
    onNotice: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val driver = com.example.util.AppKind.isDriver
    var phoneInput by remember { mutableStateOf("") }
    var codeInput by remember { mutableStateOf("") }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var mode by remember { mutableStateOf(startMode) }
    var emailInput by remember { mutableStateOf("") }
    var passInput by remember { mutableStateOf("") }
    var info by remember { mutableStateOf<String?>(null) }
    var guestPhone by remember { mutableStateOf("") }
    var regPhone by remember { mutableStateOf("") }

    var regName by remember { mutableStateOf("") }
    var regEmail by remember { mutableStateOf("") }
    var regPass by remember { mutableStateOf("") }

    /** Registration by phone number: the number is the account; e-mail and password are optional. */
    fun phoneRegister() {
        val phone = normalizeKgPhone(guestPhone)
        if (phone == null) {
            error = t("Введите номер: 0555 123 456", "Номерди жазыңыз: 0555 123 456")
            return
        }
        if (regName.isBlank()) {
            error = t("Напишите, как к вам обращаться.", "Атыңызды жазыңыз.")
            return
        }
        val mail = regEmail.trim()
        if (mail.isNotEmpty() && !android.util.Patterns.EMAIL_ADDRESS.matcher(mail).matches()) {
            error = t("Почта написана неверно.", "Почта туура эмес жазылган.")
            return
        }
        if (mail.isNotEmpty() && regPass.length < 6) {
            error = t("Пароль к почте: минимум 6 символов.", "Почта үчүн сыр сөз: кеминде 6 белги.")
            return
        }
        busy = true
        error = null
        scope.launch {
            try {
                val user = Firebase.auth.currentUser ?: Firebase.auth.signInAnonymously().await().user
                val added = mail.isEmpty() || runCatching {
                    checkNotNull(user).linkWithCredential(EmailAuthProvider.getCredential(mail, regPass)).await()
                }.isSuccess
                onRegister(phone, regName.trim(), if (added) mail else "")
                busy = false
                onDismiss()
                if (!added) onNotice(t("Аккаунт создан, но почту добавить не вышло: она занята или нет связи. Добавьте её в профиле.", "Аккаунт түзүлдү, бирок почта кошулган жок: ал бош эмес же байланыш жок. Аны профилден кошуңуз."))
            } catch (e: Exception) {
                busy = false
                error = t("Не получилось создать аккаунт. Проверьте интернет и попробуйте ещё раз.", "Аккаунт түзүлгөн жок. Интернетти текшерип, кайра аракет кылыңыз.")
            }
        }
    }

    fun emailMessage(e: Exception): String = when (e) {
        is FirebaseAuthWeakPasswordException -> t("Пароль слишком простой: нужно минимум 6 символов.", "Сыр сөз өтө жөнөкөй: кеминде 6 белги керек.")
        is FirebaseAuthUserCollisionException -> t("Эта почта уже зарегистрирована. Нажмите «Войти».", "Бул почта катталган. «Кирүү» баскычын басыңыз.")
        is FirebaseAuthInvalidUserException, is FirebaseAuthInvalidCredentialsException -> t("Неверная почта или пароль.", "Почта же сыр сөз туура эмес.")
        else -> t("Не удалось: ${e.message ?: t("нет интернета", "интернет жок")}", "Болбой калды: ${e.message ?: t("нет интернета", "интернет жок")}")
    }

    /** E-mail and password: create an account (and send the confirmation letter) or sign in. */
    fun emailAuth(create: Boolean) {
        val mail = emailInput.trim()
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(mail).matches()) {
            error = t("Введите почту, например name@mail.com", "Почтаны жазыңыз, мисалы name@mail.com")
            return
        }
        if (passInput.length < 6) {
            error = t("Пароль: минимум 6 символов.", "Сыр сөз: кеминде 6 белги.")
            return
        }
        val regNumber = if (create && !byPhone) normalizeKgPhone(regPhone) else null
        if (create && !byPhone && regNumber == null) {
            error = t("Укажите номер телефона: он обязателен при регистрации.", "Телефон номерин жазыңыз: катталууда милдеттүү.")
            return
        }
        if (!create && byPhone && rideRunning) {
            error = OtherAccount().message
            return
        }
        busy = true
        error = null
        info = null
        val guest = Firebase.auth.currentUser?.takeIf { it.isAnonymous }
        scope.launch {
            try {
                if (create) {
                    // Somebody here by phone number only keeps the same account and gets the e-mail added to it, so the trips stay.
                    val res = (guest?.linkWithCredential(EmailAuthProvider.getCredential(mail, passInput))
                        ?: Firebase.auth.createUserWithEmailAndPassword(mail, passInput)).await()
                    runCatching { res.user?.sendEmailVerification()?.await() }
                    regNumber?.let { onGuest(it) }
                } else {
                    Firebase.auth.signInWithEmailAndPassword(mail, passInput).await()
                }
                busy = false
                onDismiss()
                onSignedIn(guest?.uid)
            } catch (e: Exception) {
                busy = false
                error = emailMessage(e)
            }
        }
    }

    fun resetPassword() {
        val mail = emailInput.trim()
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(mail).matches()) {
            error = t("Сначала введите почту.", "Алгач почтаны жазыңыз.")
            return
        }
        busy = true
        error = null
        scope.launch {
            try {
                Firebase.auth.sendPasswordResetEmail(mail).await()
                info = t("Письмо для смены пароля отправлено на $mail.", "Сыр сөздү алмаштыруу каты $mail дарегине жөнөтүлдү.")
            } catch (e: Exception) {
                error = emailMessage(e)
            }
            busy = false
        }
    }

    fun signInWith(credential: PhoneAuthCredential) {
        busy = true
        scope.launch {
            try {
                Firebase.auth.signInWithCredential(credential).await()
                busy = false
                onDismiss()
            } catch (e: FirebaseAuthInvalidCredentialsException) {
                busy = false
                error = t("Неверный код. Проверьте SMS и попробуйте ещё раз.", "Код туура эмес. SMSти текшерип, кайра аракет кылыңыз.")
            } catch (e: Exception) {
                busy = false
                error = t("Не удалось войти: ${e.message ?: t("нет интернета", "интернет жок")}", "Кирүү мүмкүн болгон жок: ${e.message ?: t("нет интернета", "интернет жок")}")
            }
        }
    }

    fun sendCode(resend: Boolean) {
        val phone = normalizeKgPhone(phoneInput)
        if (phone == null) {
            error = t("Введите номер в формате 0555 123 456 или +996 555 123 456", "Номерди 0555 123 456 же +996 555 123 456 түрүндө жазыңыз")
            return
        }
        val activity = context.findActivity()
        if (activity == null) {
            error = t("Не удалось открыть проверку номера", "Номерди текшерүүнү ачуу мүмкүн болгон жок")
            return
        }
        busy = true
        error = null
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                // Android read the SMS by itself.
                signInWith(credential)
            }

            override fun onVerificationFailed(e: FirebaseException) {
                busy = false
                val notPaid = e.message?.let { "BILLING_NOT_ENABLED" in it || "OPERATION_NOT_ALLOWED" in it || "not allowed" in it } == true
                error = if (notPaid) t("Вход по SMS пока не включён. Войдите через Google или почту.", "SMS менен кирүү азырынча иштебейт. Google же почта менен кириңиз.")
                else when (e) {
                    is FirebaseTooManyRequestsException -> t("Слишком много попыток. Попробуйте позже.", "Аракет өтө көп болду. Кийинчерээк аракет кылыңыз.")
                    is FirebaseAuthInvalidCredentialsException -> t("Неверный номер телефона.", "Телефон номери туура эмес.")
                    else -> t("Не удалось отправить SMS: ${e.message ?: t("ошибка", "ката")}", "SMS жөнөтүү мүмкүн болгон жок: ${e.message ?: t("ошибка", "ката")}")
                }
            }

            override fun onCodeSent(id: String, token: PhoneAuthProvider.ForceResendingToken) {
                busy = false
                verificationId = id
                resendToken = token
            }
        }
        val builder = PhoneAuthOptions.newBuilder(Firebase.auth)
            .setPhoneNumber(phone)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
        val token = resendToken
        if (resend && token != null) builder.setForceResendingToken(token)
        Firebase.auth.setLanguageCode("ru")
        PhoneAuthProvider.verifyPhoneNumber(builder.build())
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (verificationId != null && !driver) t("Код из SMS", "SMSтеги код") else if (orderWaiting) t("Войдите, чтобы заказать", "Буйрутма үчүн кириңиз") else if (driver) t("Вход для водителя", "Айдоочу үчүн кирүү") else if (byPhone) t("Сохранить поездки", "Сапарларды сактоо") else t("Вход в KG Taxi", "KG Taxi'ге кирүү")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (driver && mode == "choice") {
                    // Drivers see everything on one screen: SMS code by phone (once it is connected), or Google / e-mail.
                    if (SMS_SIGN_IN) {
                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { phoneInput = it.take(20); verificationId = null; codeInput = ""; error = null },
                        label = { Text(t("Номер телефона", "Телефон номери")) },
                        placeholder = { Text("0555 123 456") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth().testTag("phone_input")
                    )
                    Button(
                        onClick = { sendCode(resend = verificationId != null) },
                        enabled = !busy && phoneInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().testTag("send_sms_code")
                    ) { Text(if (verificationId == null) t("Получить код по SMS", "SMS менен код алуу") else t("Отправить код ещё раз", "Кодду кайра жөнөтүү")) }
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { codeInput = it.filter { c -> c.isDigit() }.take(6); error = null },
                        label = { Text(t("6 цифр из SMS", "SMSтеги 6 сан")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth().testTag("sms_code_input")
                    )
                    OutlinedButton(
                        onClick = {
                            val id = verificationId ?: return@OutlinedButton
                            signInWith(PhoneAuthProvider.getCredential(id, codeInput))
                        },
                        enabled = !busy && verificationId != null && codeInput.length == 6,
                        modifier = Modifier.fillMaxWidth().testTag("confirm_sms_code")
                    ) { Text(t("Войти", "Кирүү")) }
                    Text(
                        t("или", "же"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    } else Text(
                        t("Выберите, как войти. Новому водителю дальше откроется анкета.", "Кантип кирериңизди тандаңыз. Жаңы айдоочуга андан ары анкета ачылат."),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { onDismiss(); onSignInWithGoogle() },
                            modifier = Modifier.weight(1f).testTag("sign_in_google")
                        ) { Text("Google") }
                        OutlinedButton(
                            onClick = { mode = "email"; verificationId = null; error = null },
                            modifier = Modifier.weight(1f).testTag("sign_in_email")
                        ) { Text(t("Почта", "Почта")) }
                    }
                } else if (verificationId == null && mode == "choice") {
                    // Passengers: registering by phone number, or an account.
                    Text(
                        if (byPhone) t("Добавьте Google или почту: поездки и чеки останутся с вами, даже если смените телефон.", "Google же почта кошуңуз: телефонду алмаштырсаңыз да, сапарлар жана чектер сизде калат.")
                        else if (orderWaiting) t("Ваш заказ сохранён: после входа мы сразу ищем машину. Так вы и водитель знаете друг друга, а чек и история поездок сохранятся.", "Буйрутмаңыз сакталды: киргенден кийин дароо унаа издейбиз. Чек жана сапарлар тарыхы сакталат.")
                        else t("Номер нужен, чтобы водитель мог вам позвонить. Так сохранятся ваши поездки, адреса и чеки.", "Айдоочу сизге чалышы үчүн номер керек. Сапарлар, даректер жана чектер сакталат."),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (!byPhone) {
                    OutlinedTextField(
                        value = guestPhone,
                        onValueChange = { guestPhone = it.filter { c -> c.isDigit() || c == '+' || c == ' ' }.take(20); error = null },
                        label = { Text(t("Ваш номер телефона", "Телефон номериңиз")) },
                        placeholder = { Text("0555 123 456") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth().testTag("guest_phone_input")
                    )
                    Button(
                        onClick = {
                            if (normalizeKgPhone(guestPhone) == null) error = t("Введите номер: 0555 123 456", "Номерди жазыңыз: 0555 123 456")
                            else { error = null; mode = "register" }
                        },
                        enabled = !busy && guestPhone.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().testTag("sign_in_guest")
                    ) { Text(t("Регистрация", "Катталуу")) }
                    Text(
                        t("или войти через", "же ушуну менен кириңиз"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { onDismiss(); onSignInWithGoogle() },
                            modifier = Modifier.weight(1f).testTag("sign_in_google")
                        ) { Text("Google") }
                        OutlinedButton(
                            onClick = { mode = "email"; error = null },
                            modifier = Modifier.weight(1f).testTag("sign_in_email")
                        ) { Text(t("Почта", "Почта")) }
                    }
                    if (SMS_SIGN_IN) {
                        OutlinedButton(
                            onClick = { mode = "phone"; error = null },
                            modifier = Modifier.fillMaxWidth().testTag("sign_in_phone")
                        ) { Text(t("По номеру телефона (SMS)", "Телефон номери менен (SMS)")) }
                    }
                } else if (verificationId == null && mode == "register") {
                    Text(t("Номер ${normalizeKgPhone(guestPhone) ?: guestPhone}. Осталось назвать имя: водитель позвонит на этот номер.", "Номер ${normalizeKgPhone(guestPhone) ?: guestPhone}. Атыңызды жазыңыз: айдоочу ушул номерге чалат."), style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = regName,
                        onValueChange = { regName = it.take(40); error = null },
                        label = { Text(t("Ваше имя", "Атыңыз")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("register_name")
                    )
                    Text(t("Почту можно добавить сейчас или позже (по желанию):", "Почтаны азыр же кийин кошсоңуз болот (каалоо боюнча):"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = regEmail,
                        onValueChange = { regEmail = it.take(80); error = null },
                        label = { Text(t("Почта", "Почта")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth().testTag("register_email")
                    )
                    if (regEmail.isNotBlank()) {
                        OutlinedTextField(
                            value = regPass,
                            onValueChange = { regPass = it.take(60); error = null },
                            label = { Text(t("Пароль (от 6 символов)", "Сыр сөз (6 белгиден)")) },
                            singleLine = true,
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth().testTag("register_pass")
                        )
                    }
                    Button(
                        onClick = { phoneRegister() },
                        enabled = !busy && regName.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().testTag("register_submit")
                    ) { Text(if (orderWaiting) t("Зарегистрироваться и заказать", "Катталып буйрутма берүү") else t("Создать аккаунт", "Аккаунт түзүү"), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                    TextButton(onClick = { mode = "choice"; error = null }, enabled = !busy) { Text(t("← Назад", "← Артка")) }
                } else if (verificationId == null && mode == "email") {
                    if (byPhone) Text(
                        t("Впишите почту и придумайте пароль. Если эта почта уже есть в KG Taxi, нажмите «Войти».", "Почтаңызды жазып, сыр сөз ойлоп табыңыз. Бул почта KG Taxiде бар болсо, «Кирүү» басыңыз."),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = { emailInput = it.take(100); error = null },
                        label = { Text(t("Почта", "Почта")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth().testTag("email_input")
                    )
                    OutlinedTextField(
                        value = passInput,
                        onValueChange = { passInput = it.take(64); error = null },
                        label = { Text(t("Пароль (от 6 символов)", "Сыр сөз (6 белгиден)")) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().testTag("password_input")
                    )
                    if (!byPhone) OutlinedTextField(
                        value = regPhone,
                        onValueChange = { regPhone = it.filter { c -> c.isDigit() || c == '+' }.take(16); error = null },
                        label = { Text(t("Телефон (обязательно при регистрации)", "Телефон (катталууда милдеттүү)")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth().testTag("reg_phone_input")
                    )
                    if (byPhone) Button(
                        onClick = { emailAuth(create = true) },
                        enabled = !busy && emailInput.isNotBlank() && passInput.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().testTag("email_add")
                    ) { Text(t("Добавить почту", "Почта кошуу")) }
                    val signIn = { emailAuth(create = false) }
                    val canSignIn = !busy && emailInput.isNotBlank() && passInput.isNotEmpty()
                    val signInPlace = Modifier.fillMaxWidth().testTag("email_sign_in")
                    if (byPhone) OutlinedButton(onClick = signIn, enabled = canSignIn, modifier = signInPlace) { Text(t("Войти", "Кирүү")) }
                    else Button(onClick = signIn, enabled = canSignIn, modifier = signInPlace) { Text(t("Войти", "Кирүү")) }
                    if (!byPhone) OutlinedButton(
                        onClick = { emailAuth(create = true) },
                        enabled = !busy && emailInput.isNotBlank() && passInput.isNotEmpty() && regPhone.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().testTag("email_create")
                    ) { Text(t("Создать аккаунт", "Аккаунт түзүү")) }
                    TextButton(onClick = { resetPassword() }, enabled = !busy) { Text(t("Забыли пароль?", "Сыр сөздү унуттуңузбу?")) }
                    TextButton(onClick = { mode = "choice"; error = null; info = null }, enabled = !busy) { Text(t("← Другие способы", "← Башка жолдор")) }
                } else if (verificationId == null) {
                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { phoneInput = it.take(20); error = null },
                        label = { Text(t("Номер телефона", "Телефон номери")) },
                        placeholder = { Text("0555 123 456") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth().testTag("phone_input")
                    )
                    Button(
                        onClick = { sendCode(resend = false) },
                        enabled = !busy && phoneInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().testTag("send_sms_code")
                    ) { Text(t("Получить код по SMS", "SMS менен код алуу")) }
                    TextButton(onClick = { mode = "choice"; error = null }, enabled = !busy) { Text(t("← Другие способы", "← Башка жолдор")) }
                } else {
                    Text(
                        t("Мы отправили код на ${normalizeKgPhone(phoneInput) ?: phoneInput}", "Кодду ${normalizeKgPhone(phoneInput) ?: phoneInput} номерине жөнөттүк"),
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { codeInput = it.filter { c -> c.isDigit() }.take(6); error = null },
                        label = { Text(t("6 цифр из SMS", "SMSтеги 6 сан")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth().testTag("sms_code_input")
                    )
                    Button(
                        onClick = {
                            val id = verificationId ?: return@Button
                            signInWith(PhoneAuthProvider.getCredential(id, codeInput))
                        },
                        enabled = !busy && codeInput.length == 6,
                        modifier = Modifier.fillMaxWidth().testTag("confirm_sms_code")
                    ) { Text(t("Войти", "Кирүү")) }
                    TextButton(onClick = { sendCode(resend = true) }, enabled = !busy) {
                        Text(t("Отправить код ещё раз", "Кодду кайра жөнөтүү"))
                    }
                    TextButton(onClick = { verificationId = null; codeInput = "" }, enabled = !busy) {
                        Text(t("Изменить номер", "Номерди өзгөртүү"))
                    }
                }
                if (busy) CircularProgressIndicator()
                info?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text(t("Закрыть", "Жабуу")) }
        }
    )
}
