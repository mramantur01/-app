package com.example.ui

import com.example.data.db.keyValues
import com.example.util.nowMillis
import com.example.data.db.phoneContext
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.FeatureFlags
import com.example.data.firebase.*
import com.example.data.local.LocalTripEntity
import com.example.data.model.AppRole
import com.example.data.model.AppThemeMode
import com.example.data.model.KgGeoCatalog
import com.example.i18n.KgStrings
import com.example.i18n.stringsFor
import com.example.i18n.t
import com.example.ui.components.DriverChatOverlay
import com.example.ui.components.OnboardingOverlay
import com.example.ui.components.PostTripReceiptDialog
import com.example.ui.components.SignInDialog
import com.example.ui.components.TopHeaderBar
import com.example.ui.screens.*
import com.example.ui.theme.KgTaxiTheme

/** The signed-in person. The values are read live: a guest may become a full account without a new sign-in. */
interface SignedInUser {
    val uid: String
    val isAnonymous: Boolean
    val displayName: String?
    val email: String?
    val phoneNumber: String?
}

/** What the frame of the app asks of the phone. */
interface PhoneFrame {
    /**
     * Opens the phone's own sign-in window. [onEnd] gets the text of the problem; null when it went well or the person changed their mind.
     * [stay]: a ride is running, so somebody here by phone number only is not moved to another account.
     */
    fun signIn(stay: Boolean, onEnd: (problem: String?) -> Unit)
    /** The same with an Apple account; null where the phone has none (Android). */
    val signInWithApple: ((stay: Boolean, onEnd: (problem: String?) -> Unit) -> Unit)? get() = null
    fun signOut()
    /** Asks to use the place and to show notifications, then finds the person on the map. */
    fun askPlace()
    /** Opens the phone's window that turns speech into text, and passes the text on. */
    fun listen(language: String, prompt: String)
    /** Saves all trips, or only [trip], as a PDF where the person chooses. */
    fun savePdf(fileName: String, trip: LocalTripEntity?)
    /** The driver's own screen. */
    @Composable
    fun DriverCabin(strings: KgStrings, state: KgTaxiUiState, onVoice: () -> Unit, openProfile: Boolean, onProfileOpened: () -> Unit)
    /** Asks the driver to let the app work without battery limits, where the phone has them. */
    @Composable
    fun BatteryPrompt()
}

/** The whole app: the bar on top, the screen of the chosen role and every window above it. */
@Composable
fun KgTaxiApp(state: KgTaxiUiState, authUser: SignedInUser?, viewModel: KgTaxiViewModel, phone: PhoneFrame) {
    val context = phoneContext()
    val strings = remember(state.language) { stringsFor(state.language) }

    var showProfile by remember { mutableStateOf(false) }
    var openDriverProfile by remember { mutableStateOf(false) }
    var showAiChat by remember { mutableStateOf(false) }
    var showSignInDialog by remember { mutableStateOf(false) }
    var signInStartMode by remember { mutableStateOf("choice") }
    var showGuestOffer by remember { mutableStateOf(false) }
    // Phone is required after any real sign-in (Google or e-mail): the driver must be able to call the client.
    var phoneCheckReady by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(authUser?.uid) {
        phoneCheckReady = false
        if (authUser != null && authUser?.isAnonymous != true) {
            kotlinx.coroutines.delay(4000) // let the saved profile arrive first
            phoneCheckReady = true
        }
    }
    // After a guest's first finished trip: offer to create an account (once).
    androidx.compose.runtime.LaunchedEffect(state.passengerRides, authUser?.isAnonymous, state.postTripReceipt == null) {
        val prefs = context.keyValues("app_settings")
        if (authUser?.isAnonymous == true && state.postTripReceipt == null && !prefs.getBoolean("guest_offer_shown", false) &&
            state.passengerRides.any { it.status == com.example.data.firebase.RideStatus.COMPLETED }) {
            prefs.edit().putBoolean("guest_offer_shown", true).apply()
            showGuestOffer = true
        }
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.loadTextScale() }
    androidx.compose.runtime.LaunchedEffect(state.signInRequested) {
        if (state.signInRequested) { showSignInDialog = true; viewModel.clearSignInRequest() }
    }
    var showDriverChat by remember { mutableStateOf(false) }
    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    val signOut: () -> Unit = { showProfile = false; phone.signOut() }

    // Bind / unbind Firestore cloud sync cleanly to FirebaseAuth state
    LaunchedEffect(authUser?.uid) {
        val u = authUser
        if (u != null && u.uid.isNotBlank()) {
            viewModel.onUserSignedIn(u.uid, u.displayName, u.email, u.phoneNumber)
        } else {
            viewModel.onUserSignedOut()
        }
    }

    // Here by phone number only: Google, Apple or an e-mail is added to the same account.
    val byPhone = !com.example.util.AppKind.isDriver && authUser?.isAnonymous == true && com.example.ui.components.normalizeKgPhone(state.profile.phone) != null
    var askSignOut by remember { mutableStateOf(false) }

    fun signInBy(window: (stay: Boolean, onEnd: (problem: String?) -> Unit) -> Unit) {
        isSigningIn = true
        authError = null
        val guest = com.example.data.db.Cloud.accounts.run { uid.takeIf { isAnonymous } }
        window(state.activeRide != null) { problem ->
            viewModel.afterSignIn(guest)
            isSigningIn = false
            // The profile keeps the text; anywhere else the person would see nothing at all.
            if (problem != null) { authError = problem; viewModel.say(problem) }
        }
    }

    val requestLocationWithPermission: () -> Unit = { phone.askPlace() }

    // The city and point A come from the phone's location: ask for it right at start.
    LaunchedEffect(Unit) { requestLocationWithPermission() }

    val launchVoice: () -> Unit = launchVoice@{
        if (!FeatureFlags.VOICE_COMMANDS) {
            viewModel.showComingSoon(t("Голосовые команды", "Үн буйруктары"))
            return@launchVoice
        }
        phone.listen(state.language.code, strings.voiceSearch)
    }

    // Day and night follow the real sunrise and sunset where the person is (checked every minute).
    var sunTick by remember { mutableStateOf(nowMillis()) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60_000)
            sunTick = nowMillis()
        }
    }
    val effectiveDarkTheme = when (state.themeMode) {
        AppThemeMode.SUN -> com.example.util.SunTheme.isNight(state.pickupPoint.lat, state.pickupPoint.lng, sunTick)
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    // Newer screens read the language from here (RU / KG).
    com.example.i18n.Lang.kg = state.language == com.example.i18n.AppLanguage.KG
    com.example.i18n.Lang.en = state.language == com.example.i18n.AppLanguage.EN
    KgTaxiTheme(darkTheme = effectiveDarkTheme, textScale = state.textScale, fromPhone = state.themeMode == AppThemeMode.SYSTEM) {
        if (!state.prefsLoaded) {
            // Same color as the splash screen: the first real screen (onboarding or home) appears right after.
            Box(modifier = Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF1F2026)))
            return@KgTaxiTheme
        }
        // Paint the theme background: otherwise the dark window shows through in light mode.
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Column(modifier = Modifier.fillMaxSize()) {
                // The top bar (logo, language, profile, role tabs) stays on screen, also while the driver is on the line.
                run {
                TopHeaderBar(
                    strings = strings,
                    role = state.role,
                    language = state.language,
                    darkTheme = effectiveDarkTheme,
                    soundEnabled = state.soundEnabled,
                    offlineMode = state.offlineMode,
                    isSignedIn = state.isSignedIn && (authUser?.isAnonymous != true || com.example.ui.components.normalizeKgPhone(state.profile.phone) != null),
                    userName = state.profile.displayName,
                    isSigningIn = isSigningIn,
                    onSelectRole = viewModel::setRole,
                    onCycleLanguage = viewModel::cycleLanguage,
                    onToggleSound = viewModel::toggleSound,
                    onToggleTheme = viewModel::toggleDarkTheme,
                    onOpenProfile = {
                        if (state.role == AppRole.DRIVER || (com.example.util.AppKind.isDriver && state.isSignedIn)) openDriverProfile = true
                        else if (!com.example.util.AppKind.isDriver && (!state.isSignedIn || (authUser?.isAnonymous == true && com.example.ui.components.normalizeKgPhone(state.profile.phone) == null))) {
                            // The profile is for people with an account: sign in or register first.
                            signInStartMode = "choice"
                            showSignInDialog = true
                        } else showProfile = true
                    },
                    onClickSignIn = { showSignInDialog = true },
                    showDispatcher = !com.example.util.AppKind.isDriver && com.example.data.model.AppRole.DISPATCHER in state.allowedRoles,
                    driver = com.example.util.AppKind.isDriver
                )
                }

                if (com.example.util.RegistrationDraft.askToRegister) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { com.example.util.RegistrationDraft.askToRegister = false },
                        title = { androidx.compose.material3.Text(t("Пройдите регистрацию", "Каттоодон өтүңүз")) },
                        text = { androidx.compose.material3.Text(t("Заказы будут доступны после регистрации.", "Буйрутмалар каттоодон кийин жеткиликтүү болот.")) },
                        confirmButton = {
                            androidx.compose.material3.Button(onClick = { com.example.util.RegistrationDraft.askToRegister = false; viewModel.setRole(AppRole.DRIVER) }) {
                                androidx.compose.material3.Text(t("Начать", "Баштоо"))
                            }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = { com.example.util.RegistrationDraft.askToRegister = false }) {
                                androidx.compose.material3.Text(t("Позже", "Кийинчерээк"))
                            }
                        }
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                    // The driver's pages stand in one place, before and after the server has said who this is: in two places
                    // they were drawn anew at that moment, and an open tab went back to the map.
                    if (showsDriverPages(state.role, com.example.util.AppKind.isDriver, state.isSignedIn, authUser?.isAnonymous == true)) phone.DriverCabin(strings, state, onVoice = launchVoice, openProfile = openDriverProfile, onProfileOpened = { openDriverProfile = false })
                    else when (state.role) {
                        AppRole.PASSENGER -> if (com.example.util.AppKind.isDriver) {
                            // Nobody signed in. Once the owner has switched the SMS code on (config/phoneCode), the phone code
                            // is the sign-in itself; until then the old Google sign-in screen stays.
                            val appCtx = phoneContext()
                            val phoneSignIn by produceState<Boolean?>(null) { value = com.example.data.firebase.PhoneCodeRepository(appCtx).isOn() }
                            if (phoneSignIn == true) {
                                com.example.ui.screens.RegistrationScreen(
                                    registration = null,
                                    startAsDriver = true,
                                    sending = false,
                                    defaultName = "",
                                    defaultPhone = "",
                                    defaultCity = state.selectedCity.name,
                                    signedOut = true,
                                    onGoogle = { showSignInDialog = true },
                                    onRegisterPassenger = { _, _ -> },
                                    onRegisterDriver = { _, _ -> },
                                    onClose = {}
                                )
                            } else if (phoneSignIn == false) {
                                com.example.ui.screens.DriverGateScreen(
                                    isSignedIn = state.isSignedIn,
                                    status = state.registration?.driverStatus,
                                    accountNo = state.driverAccountNo,
                                    onSignIn = { showSignInDialog = true },
                                    onApply = { viewModel.setRole(AppRole.DRIVER) }
                                )
                            }
                        } else PassengerHomeScreen(
                            strings = strings,
                            state = state,
                            viewModel = viewModel,
                            onRequestGps = requestLocationWithPermission,
                            onRequestVoice = launchVoice,
                            onOpenAiChat = {
                                if (FeatureFlags.AI_ASSISTANT) showAiChat = true
                                else viewModel.showComingSoon(t("ИИ-помощник", "ЖИ-жардамчы"))
                            },
                            onOpenDriverChat = { showDriverChat = true },
                            onOpenMyRides = { showProfile = true }
                        )
                        AppRole.DRIVER -> Unit // above
                        AppRole.DISPATCHER -> DispatcherDashboardScreen(
                            strings = strings,
                            state = state,
                            onExportPdfReport = {
                                phone.savePdf("KG_Taxi_Dispatcher_Report.pdf", null)
                            },
                            onSendPromoAlert = viewModel::triggerPromoNotification,
                            onSendTrafficAlert = viewModel::triggerTrafficAlertNotification,
                            onAssignDriver = viewModel::dispatchOrderToDriver,
                            onSimulateSos = {},
                            onResolveSos = viewModel::resolveSosAlert,
                            onSaveOwnerBankConfig = viewModel::saveOwnerBankConfig,
                            onTriggerOwnerPayout = viewModel::triggerOwnerManualPayout,
                            onRunTestOwnerOrderSplit = viewModel::runTestOwnerOrderSplit,
                            onOpenApplicationPhotos = viewModel::loadApplicationPhotos,
                            onCloseApplicationPhotos = viewModel::closeApplicationPhotos,
                            onApproveApplication = viewModel::approveApplication,
                            onRejectApplication = viewModel::rejectApplication,
                            onSetDriverBlocked = viewModel::setDriverBlocked,
                            onSaveAppConfig = viewModel::saveAppConfig,
                            onResolveTicket = viewModel::resolveSupportTicket,
                            onSetStatsDays = viewModel::setOwnerStatsDays,
                            onExportCsv = viewModel::exportOwnerCsv,
                            onLoadBalances = viewModel::loadOwnerDriverBalances,
                            onAddPayment = viewModel::addOwnerDriverPayment,
                            phoneOrders = com.example.ui.screens.PhoneOrderActions(
                                search = viewModel::searchPlacesForPhoneOrder,
                                create = viewModel::createPhoneOrder,
                                cancel = viewModel::cancelPhoneOrder
                            )
                        )
                    }
                }
            }

            // Full-Screen Profile & Wallet Overlay (immediately accessible even without login)
            if (showProfile) {
                ProfileWalletOverlay(
                    strings = strings,
                    state = state,
                    isSigningIn = isSigningIn,
                    authError = authError,
                    viewModel = viewModel,
                    onSignInWithGoogle = { signInStartMode = "choice"; showSignInDialog = true },
                    onRegister = { signInStartMode = "email"; showSignInDialog = true },
                    onSignOut = { if (byPhone) askSignOut = true else signOut() },
                    onExportAllPdf = {
                        phone.savePdf("KG_Taxi_Trips_Report.pdf", null)
                    },
                    onExportSingleTripPdf = { trip ->
                        phone.savePdf("KG_Taxi_Receipt_${trip.id}.pdf", trip)
                    },
                    onReopenOnboarding = viewModel::reopenOnboarding,
                    onDismiss = { showProfile = false }
                )
            }

            // Full-Screen In-Trip Driver Chat + AI Auto-Translation (RU / KG / EN)
            val activeRideForChat = state.activeRide
            if (showDriverChat && activeRideForChat != null) {
                androidx.compose.runtime.LaunchedEffect(state.driverChatMessages.size) { viewModel.markPassengerChatSeen() }
                DriverChatOverlay(
                    driverName = activeRideForChat.driverName,
                    driverCar = activeRideForChat.driverCar,
                    messages = state.driverChatMessages,
                    translateTargetLang = state.chatTranslateTargetLang,
                    isTranslating = state.chatTranslating,
                    onSelectTranslateLang = viewModel::setChatTranslateLang,
                    onTranslateAll = viewModel::translateAllDriverChat,
                    onSendMessage = viewModel::sendDriverChatMessage,
                    onDismiss = { showDriverChat = false },
                    status = activeRideForChat.status,
                    etaMin = activeRideForChat.driverEtaMin,
                    translate = viewModel::translateChatText
                )
            }

            if (phoneCheckReady && !com.example.util.AppKind.isDriver && authUser != null && authUser?.isAnonymous != true &&
                // The page with the name and the number asks for it too: one question at a time.
                state.registration != null && !state.registrationOpen &&
                com.example.ui.components.normalizeKgPhone(state.profile.phone) == null
            ) {
                var phoneText by remember { mutableStateOf("") }
                var phoneError by remember { mutableStateOf(false) }
                AlertDialog(
                    onDismissRequest = {},
                    title = { Text(t("Ваш номер телефона", "Телефон номериңиз")) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(t("Номер нужен, чтобы водитель мог позвонить вам. Без него заказывать нельзя.", "Айдоочу сизге чалышы үчүн номер керек. Номерсиз буйрутма берүүгө болбойт."))
                            androidx.compose.material3.OutlinedTextField(
                                value = phoneText,
                                onValueChange = { phoneText = it.filter { c -> c.isDigit() || c == '+' }.take(16); phoneError = false },
                                label = { Text(t("Телефон, например 0555 123 456", "Телефон, мисалы 0555 123 456")) },
                                singleLine = true,
                                isError = phoneError,
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone),
                                modifier = Modifier.fillMaxWidth().testTag("required_phone_input")
                            )
                            if (phoneError) Text(t("Проверьте номер: 9 цифр, например 0555123456.", "Номерди текшериңиз: 9 сан, мисалы 0555123456."), color = MaterialTheme.colorScheme.error)
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                val n = com.example.ui.components.normalizeKgPhone(phoneText)
                                if (n == null) phoneError = true else viewModel.updateProfile { it.copy(phone = n) }
                            },
                            modifier = Modifier.testTag("required_phone_save")
                        ) { Text(t("Сохранить", "Сактоо")) }
                    },
                    dismissButton = {
                        TextButton(onClick = { signOut() }) { Text(t("Выйти из аккаунта", "Аккаунттан чыгуу")) }
                    }
                )
            }

            if (showGuestOffer) {
                AlertDialog(
                    onDismissRequest = { showGuestOffer = false },
                    title = { Text(t("Спасибо за поездку!", "Сапар үчүн рахмат!")) },
                    text = { Text(t("Добавьте Google или почту: поездки и чеки останутся с вами, даже если смените телефон.", "Google же почта кошуңуз: телефонду алмаштырсаңыз да, сапарлар жана чектер сизде калат.")) },
                    confirmButton = {
                        androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { showGuestOffer = false; signInStartMode = "choice"; showSignInDialog = true },
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("guest_offer_account")
                            ) { Text(t("Добавить Google или почту", "Google же почта кошуу")) }
                            OutlinedButton(
                                onClick = { showGuestOffer = false; showProfile = true },
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("guest_offer_business")
                            ) { Text(t("Создать бизнес-аккаунт", "Бизнес-аккаунт түзүү")) }
                            TextButton(onClick = { showGuestOffer = false }, modifier = Modifier.fillMaxWidth()) { Text(t("Не сейчас", "Азыр эмес")) }
                        }
                    }
                )
            }

            if (askSignOut) {
                AlertDialog(
                    onDismissRequest = { askSignOut = false },
                    title = { Text(t("Выйти из аккаунта?", "Аккаунттан чыгасызбы?")) },
                    text = { Text(t("Вы вошли только по номеру. После выхода поездки и чеки не вернуть.", "Сиз номер менен гана киргенсиз. Чыксаңыз, сапарлар жана чектер кайтпайт.")) },
                    confirmButton = {
                        Button(onClick = { askSignOut = false; signInStartMode = "choice"; showSignInDialog = true }, modifier = Modifier.testTag("sign_out_add_account")) {
                            Text(t("Добавить Google или почту", "Google же почта кошуу"))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { askSignOut = false; signOut() }, modifier = Modifier.testTag("sign_out_anyway")) { Text(t("Всё равно выйти", "Баары бир чыгуу")) }
                    }
                )
            }

            if (showSignInDialog) {
                SignInDialog(
                    byPhone = byPhone,
                    rideRunning = state.activeRide != null,
                    onSignedIn = viewModel::afterSignIn,
                    onNotice = viewModel::say,
                    startMode = signInStartMode,
                    onSignInWithGoogle = { signInBy(phone::signIn) },
                    onSignInWithApple = phone.signInWithApple?.let { window -> { signInBy(window) } },
                    onGuest = { phone -> viewModel.updateProfile { it.copy(phone = phone) } },
                    onRegister = { phone, name, mail -> viewModel.updateProfile { it.copy(phone = phone, displayName = name, email = mail.ifBlank { it.email }) }; viewModel.sendWaitingOrder() },
                    orderWaiting = viewModel.hasPendingRide(),
                    onDismiss = { showSignInDialog = false; if (com.example.data.db.Cloud.accounts.uid == null) viewModel.cancelPendingRide() }
                )
            }

            if (state.driverApplicationOpen) {
                com.example.ui.components.DriverApplicationDialog(
                    status = state.driverApplicationStatus,
                    sending = state.driverApplicationSending,
                    defaultName = state.profile.displayName,
                    defaultPhone = state.profile.phone,
                    defaultCity = state.selectedCity.name,
                    onSubmit = viewModel::submitDriverApplication,
                    onDismiss = viewModel::closeDriverApplication
                )
            }

            // Full-Screen AI Route Planner Overlay (Gemini 3.8 Flash via Firebase AI Logic)
            if (showAiChat) {
                AiRouteChatOverlay(
                    strings = strings,
                    messages = state.aiMessages,
                    isLoading = state.aiLoading,
                    onSendPrompt = viewModel::sendAiMessage,
                    onApplySuggestedPlace = { placeName ->
                        val found = KgGeoCatalog.cities.flatMap { it.landmarks }
                            .firstOrNull { it.name.equals(placeName, ignoreCase = true) }
                        if (found != null) viewModel.selectDestinationPlace(found)
                    },
                    onDismiss = { showAiChat = false }
                )
            }

            // Post-Trip Rating, Tips, Official Receipt PDF, ELQR, Favorite/Block Driver & Lost Item Flow Dialog
            val receipt = state.postTripReceipt
            if (receipt != null) {
                PostTripReceiptDialog(
                    strings = strings,
                    trip = receipt,
                    displayCurrency = state.displayCurrency,
                    companyName = state.profile.companyName,
                    companyInn = state.businessCompanyInn,
                    driverId = state.receiptDriverId,
                    favorites = state.favoriteDrivers,
                    blocked = state.blockedDrivers,
                    onToggleFavoriteDriver = viewModel::toggleFavoriteDriver,
                    onToggleBlockedDriver = viewModel::toggleBlockedDriver,
                    onExportPdf = { tripToExport ->
                        phone.savePdf("KG_Taxi_Receipt_${tripToExport.id}.pdf", tripToExport)
                    },
                    onConfirmElqrPaid = viewModel::markElqrPaymentDone,
                    onTagsChanged = { viewModel.pendingDriverTags = it },
                    onRateVenue = if (viewModel.venueOfRide(receipt.id) != null) { stars -> viewModel.rateVenue(receipt.id, receipt.city, stars) } else null,
                    onCommentVenue = if (viewModel.venueOfRide(receipt.id) != null) { text -> viewModel.commentVenue(receipt.id, text) } else null,
                    onSubmitReview = { rating, tip, lostNote ->
                        viewModel.submitPostTripReview(receipt, rating, tip, lostNote)
                    },
                    onDismiss = viewModel::dismissPostTripReceipt
                )
            }

            // First-Launch Interactive Onboarding Guide
            // The introduction is about ordering rides: the driver app starts with its own sign-in screen.
            if (state.showOnboarding && !com.example.util.AppKind.isDriver) {
                OnboardingOverlay(onComplete = viewModel::completeOnboarding)
            }

            // An offered order waits ten seconds only: no window of ours opens over it, an open one steps aside and comes back.
            val offered = state.driverOnline && !state.driverCoffeeBreakActive && state.driverAcceptedOrder == null && state.driverIncomingOrders.isNotEmpty()

            // A driver is asked right away to let the app work without battery limits.
            if (state.role == AppRole.DRIVER && (com.example.util.AppKind.isDriver || !state.showOnboarding) && state.updateAvailable == null &&
                state.driverAcceptedOrder == null && !offered
            ) {
                // The driver app first explains how to work, then asks about the battery.
                val context = phoneContext()
                var guideSeen by remember { mutableStateOf(com.example.ui.components.driverFirstStepsSeen(context)) }
                if (com.example.util.AppKind.isDriver && !guideSeen) {
                    com.example.ui.components.DriverFirstSteps(context) { guideSeen = true }
                } else {
                    phone.BatteryPrompt()
                }
            }

            // A trip is going on, or its receipt, rating or thanks are still open: our own windows wait for their end.
            val busy = offered || state.activeRide != null || state.driverAcceptedOrder != null ||
                state.postTripReceipt != null || state.driverPendingPassengerRating != null || showGuestOffer

            // A message from the owner. It waits while a trip is going on or another window is open.
            val news = com.example.data.model.Announcement.pick(
                state.announcements, com.example.util.AppKind.isDriver, state.selectedCity.name, state.announcementSeenMillis, nowMillis()
            )
            if (news != null && !busy && state.updateAvailable == null && !state.registrationOpen) {
                AlertDialog(
                    onDismissRequest = { viewModel.closeAnnouncement(news.createdAtMillis) },
                    title = { Text(if (news.audience == "park") t("Объявление таксопарка", "Таксопарктын жарыясы") else t("Объявление KG Taxi", "KG Taxi жарыясы")) },
                    text = { Text(news.text) },
                    confirmButton = { Button(onClick = { viewModel.closeAnnouncement(news.createdAtMillis) }) { Text(t("Понятно", "Түшүндүм")) } }
                )
            }

            // New version on the website (installs outside Google Play).
            // It never covers a trip, unless the person asked for it.
            state.updateAvailable?.takeIf { !busy || (it.byHand && !offered) }?.let { upd ->
                val downloading = state.updateProgress in 0..99
                AlertDialog(
                    onDismissRequest = { if (!downloading) viewModel.dismissUpdate() },
                    title = { Text(t("Новая версия ${upd.versionName}", "Жаңы версия ${upd.versionName}")) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(upd.notes.ifBlank { t("Исправления и новые функции.", "Оңдоолор жана жаңы мүмкүнчүлүктөр.") })
                            Text(t("Обновление ставится поверх — ваши данные и вход сохранятся.", "Жаңыртуу үстүнөн орнотулат — маалыматыңыз жана кирүү сакталат."), style = MaterialTheme.typography.bodySmall)
                            if (state.updateProgress >= 0) {
                                LinearProgressIndicator(progress = { state.updateProgress / 100f }, modifier = Modifier.fillMaxWidth())
                                Text(if (state.updateProgress < 100) t("Скачиваем… ${state.updateProgress}%", "Жүктөлүүдө… ${state.updateProgress}%") else t("Готово — нажмите «Установить» в окне Android", "Даяр — Android терезесинде «Орнотуу» басыңыз"), style = MaterialTheme.typography.bodySmall)
                            }
                            state.updateError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                        }
                    },
                    confirmButton = {
                        Button(onClick = viewModel::startUpdate, enabled = !downloading) {
                            Text(if (state.updateProgress == 100) t("Установить", "Орнотуу") else t("Обновить", "Жаңыртуу"))
                        }
                    },
                    dismissButton = { if (!downloading) TextButton(onClick = viewModel::dismissUpdate) { Text(t("Позже", "Кийинчерээк")) } }
                )
            }

            // KG Taxi: the name and the number, when they are not known yet. KG Driver: "Кто вы?", documents, car and photo check.
            // Somebody here by phone number only has told both already; the offer to add an e-mail comes after the trip.
            if (state.registrationOpen && state.isSignedIn && authUser?.isAnonymous != true) {
                com.example.ui.screens.RegistrationScreen(
                    registration = state.registration,
                    startAsDriver = state.registrationStartAsDriver,
                    sending = state.registrationSending,
                    defaultName = state.profile.displayName,
                    defaultPhone = state.profile.phone,
                    defaultCity = state.selectedCity.name,
                    onRegisterPassenger = viewModel::registerPassenger,
                    onRegisterDriver = viewModel::registerDriver,
                    onClose = viewModel::closeRegistration
                )
            }

            // Floating Status Toast Banner: the last one here, so the whole-screen pages above do not cover it.
            val bannerText = state.statusBanner
            if (!bannerText.isNullOrBlank()) {
                LaunchedEffect(bannerText) {
                    kotlinx.coroutines.delay(com.example.util.bannerMillis(bannerText))
                    viewModel.clearBanner()
                }
                // The greeting of the first start stays alone.
                if (!state.showOnboarding || com.example.util.AppKind.isDriver) Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        // On top, under the header, so it never covers the buttons at the bottom.
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, top = 76.dp)
                ) {
                    Text(
                        text = bannerText,
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

/** A signed-in driver who is not approved yet sees the driver's pages too; GO takes them through registration. */
fun showsDriverPages(role: AppRole, driverApp: Boolean, signedIn: Boolean, guest: Boolean): Boolean =
    role == AppRole.DRIVER || (role == AppRole.PASSENGER && driverApp && signedIn && !guest)
