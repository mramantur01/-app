package com.example.ui.screens

import androidx.compose.foundation.clickable
import com.example.i18n.t
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.FeatureFlags
import com.example.data.local.LocalTripEntity
import com.example.data.model.PaymentMethod
import com.example.i18n.KgStrings
import com.example.ui.KgTaxiUiState
import com.example.ui.KgTaxiViewModel
import com.example.ui.components.ElqrPaymentDialog
import com.example.ui.components.FamilyLiveTrackingCard
import com.example.ui.components.LostFoundAndFavoriteDriversSection
import com.example.ui.components.LostFoundTicketDialog
import com.example.ui.components.ThemeAndMapAppearanceCard
import com.example.ui.components.WalletAndReferralSection
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileWalletOverlay(
    strings: KgStrings,
    state: KgTaxiUiState,
    isSigningIn: Boolean,
    authError: String?,
    viewModel: KgTaxiViewModel,
    onSignInWithGoogle: () -> Unit,
    onRegister: () -> Unit = {},
    onSignOut: () -> Unit,
    onExportAllPdf: () -> Unit,
    onExportSingleTripPdf: (LocalTripEntity) -> Unit,
    onReopenOnboarding: () -> Unit,
    onDismiss: () -> Unit
) {
    // null = main menu (like Yandex Go); otherwise one section is open.
    var section by rememberSaveable { mutableStateOf<String?>(null) }
    var driverInfoOpen by remember { mutableStateOf(false) }
    if (driverInfoOpen) BecomeDriverDialog(onClose = { driverInfoOpen = false; onDismiss() }, onCancel = { driverInfoOpen = false })
    BackHandler { if (section != null) section = null else onDismiss() }
    val context = LocalContext.current

    var nameInput by remember(state.profile.displayName) { mutableStateOf(state.profile.displayName) }
    var homeInput by remember(state.profile.homeAddress) { mutableStateOf(state.profile.homeAddress) }
    var workInput by remember(state.profile.workAddress) { mutableStateOf(state.profile.workAddress) }
    var phoneInput by remember(state.profile.phone) { mutableStateOf(state.profile.phone) }
    var companyInput by remember(state.profile.companyName) { mutableStateOf(state.profile.companyName) }
    var companyEmailInput by remember(state.profile.companyEmail) { mutableStateOf(state.profile.companyEmail) }
    var companyInnInput by remember(state.businessCompanyInn) { mutableStateOf(state.businessCompanyInn) }
    var showAddFamilyDialog by remember { mutableStateOf(false) }
    var showWalletQrDialog by remember { mutableStateOf(false) }
    var businessTripsOnly by remember { mutableStateOf(false) }
    var lostFoundTargetTrip by remember { mutableStateOf<LocalTripEntity?>(null) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(onClick = { if (section != null) section = null else onDismiss() }, modifier = Modifier.testTag("close_profile_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t("Назад", "Артка"))
                    }
                    Text(profileSectionTitle(section), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                }
                if (section == "orders") FilledTonalButton(
                    onClick = onExportAllPdf,
                    modifier = Modifier.testTag("profile_export_pdf_button")
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF")
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (section == null) {
                    PassengerProfileMenu(
                        state = state,
                        onOpen = { section = it },
                        onWorkInTaxi = { driverInfoOpen = true },
                        onSignOut = onSignOut,
                        onSignIn = onSignInWithGoogle,
                        onRegister = onRegister
                    )
                }
                if (section == "family") ClosePeopleSection(people = state.passengerPeople, onSave = viewModel::savePassengerPeople)
                if (section == "promo") PromoSection(state = state, viewModel = viewModel)
                if (section == "safety") SafetySection(state = state, onOpenFamily = { section = "family" }, onOpenSupport = { section = "support" })
                if (section == "support") SupportSection(state = state, viewModel = viewModel)
                if (section == "info") InfoSection(
                    state = state, viewModel = viewModel,
                    onHowTo = { onDismiss(); onReopenOnboarding() },
                    onSupport = { section = "support" }
                )
                if (section == "settings") GeneralSettingsSection(state = state, viewModel = viewModel)
                if (section == "settings") {
                // Google Cloud Account Card (Works without login + Google Sign-In for cloud sync!)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.profile.displayName,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (state.isSignedIn) t("Вы вошли • ${state.profile.phone.ifBlank { state.profile.email }}", "Сиз кирдиңиз • ${state.profile.phone.ifBlank { state.profile.email }}") else t("Войдите, чтобы заказывать такси", "Такси буйрутма кылуу үчүн кириңиз"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f)
                                )
                            }
                            Surface(shape = RoundedCornerShape(10.dp), color = UberGreen) {
                                Text(
                                    text = t("Бонусы: ${state.profile.bonusPoints}", "Бонустар: ${state.profile.bonusPoints}"),
                                    fontFamily = JetBrainsMono,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        if (!state.isSignedIn) {
                            Button(
                                onClick = onSignInWithGoogle,
                                enabled = !isSigningIn,
                                colors = ButtonDefaults.buttonColors(containerColor = UberBlue, contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("profile_google_sign_in_button")
                            ) {
                                if (isSigningIn) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(t("Войти через Google", "Google аркылуу кирүү"), fontWeight = FontWeight.Bold)
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = onSignOut,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onPrimary),
                                modifier = Modifier.fillMaxWidth().testTag("profile_sign_out_button")
                            ) {
                                Text(t("Выйти из аккаунта", "Аккаунттан чыгуу"))
                            }
                        }
                        if (!authError.isNullOrBlank()) {
                            Text(authError, color = UberAmber, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                }

                if (section == "orders") {
                // My rides (real orders), support and account deletion.
                if (state.isSignedIn) {
                    AccountExtrasSection(state = state, viewModel = viewModel, onClose = onDismiss)
                }
                }

                if (section == "addresses") {
                    var editKind by remember { mutableStateOf<String?>(null) }
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                        Column {
                            AddressRow(Icons.Default.Home, strings.home, state.profile.homeAddress, Modifier.testTag("address_home")) {
                                editKind = "home"
                            }
                            HorizontalDivider()
                            AddressRow(Icons.Default.BusinessCenter, strings.work, state.profile.workAddress, Modifier.testTag("address_work")) {
                                editKind = "work"
                            }
                        }
                    }
                    editKind?.let { kind -> SavedAddressDialog(kind == "home", state, viewModel) { editKind = null } }
                }

                if (section == "me" && !com.example.util.AppKind.isDriver) MyDataSection(state = state, viewModel = viewModel, saveLabel = strings.save)
                if (section == "me" && com.example.util.AppKind.isDriver) {
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = nameInput, onValueChange = { nameInput = it }, label = { Text(t("Имя", "Аты")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(
                                value = phoneInput,
                                onValueChange = { phoneInput = it.take(20) },
                                label = { Text(t("Телефон (для водителя и SOS)", "Телефон (айдоочу жана SOS үчүн)")) },
                                placeholder = { Text("0555 123 456") },
                                singleLine = true,
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone),
                                modifier = Modifier.fillMaxWidth().testTag("profile_phone_input")
                            )
                            Button(
                                onClick = {
                                    viewModel.updateProfile {
                                        it.copy(displayName = nameInput.trim().ifBlank { it.displayName }, phone = phoneInput.trim())
                                    }
                                },
                                modifier = Modifier.align(Alignment.End).testTag("save_profile_addresses_button")
                            ) { Text(strings.save) }
                        }
                    }
                }

                if (section == "promo") {
                // Wallet Balance, Top-Up Ledger, ELQR & Referral Program ("Пригласи друга")
                if (FeatureFlags.WALLET) WalletAndReferralSection(
                    walletBalanceSom = state.walletBalanceSom,
                    transactions = state.walletTransactions,
                    referralCode = state.referralCode,
                    referralClaimed = state.referralClaimed,
                    onTopUpWallet = viewModel::topUpWallet,
                    onOpenQrPay = { showWalletQrDialog = true },
                    onShareReferral = {
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                t("Присоединяйся к KG Taxi! Используй мой код ${state.referralCode} и получи 250 сом на первую поездку по Кыргызстану.", "KG Taxi'ге кошул! Менин ${state.referralCode} кодумду колдонуп, Кыргызстан боюнча биринчи сапарга 250 сом ал.")
                            )
                        }
                        context.startActivity(Intent.createChooser(share, t("Поделиться кодом KG Taxi", "KG Taxi кодун бөлүшүү")))
                    },
                    onClaimReferralBonus = viewModel::claimReferralBonus
                )
                }

                if (section == "payment" && state.cardPayOn && state.isSignedIn) {
                    MyCardSection(cards = state.myCards, onLink = viewModel::linkCard, onSelect = viewModel::selectCard, onRemove = { viewModel.unlinkCard(it) })
                }

                if (section == "payment") {
                // Kyrgyzstan Payment Methods (Наличные, MBank, O!Деньги, Элкарт, Visa/Mastercard)
                if (!FeatureFlags.ONLINE_PAYMENTS) PaymentChoiceSection(state, viewModel)
                if (FeatureFlags.ONLINE_PAYMENTS) Text(strings.paymentMethods, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (FeatureFlags.ONLINE_PAYMENTS) Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaymentMethod.entries.filter { FeatureFlags.ONLINE_PAYMENTS || it == PaymentMethod.CASH }.forEach { pm ->
                        val selected = if (FeatureFlags.ONLINE_PAYMENTS) state.profile.paymentMethod == pm.code else pm == PaymentMethod.CASH
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.updateProfile { it.copy(paymentMethod = pm.code) } },
                            label = { Text("${pm.displayName} (${pm.badge})") },
                            modifier = Modifier.testTag("payment_${pm.code.lowercase()}")
                        )
                    }
                }
                }

                if (section == "payment") {
                // KG Plus subscription: paid, so hidden until there is a real payment provider.
                if (FeatureFlags.WALLET) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (state.profile.kgOneActive) UberGreen.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = t("Подписка KG Plus (KG One)", "KG Plus (KG One) жазылуусу"),
                                    fontWeight = FontWeight.Black,
                                    color = if (state.profile.kgOneActive) UberGreen else MaterialTheme.colorScheme.onSurface
                                )
                                Text(t("299 сом / мес", "айына 299 сом"), style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMono)
                            }
                            Switch(
                                checked = state.profile.kgOneActive,
                                onCheckedChange = { active -> viewModel.updateProfile { it.copy(kgOneActive = active) } },
                                modifier = Modifier.testTag("kg_one_switch")
                            )
                        }
                        Text(
                            text = t("• Кэшбэк 10% баллами на все поездки и еду\n• Бесплатная Priority-подача (0 с) и доставка еды 0 с\n• -50% защита от повышенного спроса + скидка 7%", "• Бардык сапарга жана тамакка 10% балл кайтарым\n• Акысыз артыкчылыктуу берүү (0 с) жана тамак жеткирүү 0 с\n• Жогорку суроо-талаптан -50% коргоо + 7% арзандатуу"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                }
                }

                if (section == "settings") {
                // Theme (Auto / Light / Dark) & Map Style (Standard / Satellite / Night)
                ThemeAndMapAppearanceCard(
                    themeMode = state.themeMode,
                    mapLayerStyle = state.mapLayerStyle,
                    onSelectThemeMode = viewModel::setThemeMode,
                    onSelectMapLayerStyle = viewModel::setMapLayerStyle
                )
                }

                if (section == "settings") SettingsMore(state = state, viewModel = viewModel)

                if (section == "business") BusinessSection(
                    state = state, viewModel = viewModel, strings = strings,
                    companyInput = companyInput, onCompany = { companyInput = it },
                    innInput = companyInnInput, onInn = { companyInnInput = it },
                    emailInput = companyEmailInput, onEmail = { companyEmailInput = it },
                    onSignInWithGoogle = onSignInWithGoogle
                )

                if (section == "support") {
                // Lost & Found Support Tickets + Favorite & Blocked Drivers Management
                LostFoundAndFavoriteDriversSection(
                    tickets = state.lostItemTickets,
                    favoriteDrivers = state.favoriteDrivers,
                    blockedDrivers = state.blockedDrivers,
                    onToggleFavoriteDriver = viewModel::toggleFavoriteDriver,
                    onToggleBlockedDriver = viewModel::toggleBlockedDriver
                )
                }

                if (section == "family" && FeatureFlags.FAMILY_LIMITS) {
                // Upgraded Family Profile with Shared Balance & Live Ride Tracking
                FamilyLiveTrackingCard(
                    members = state.familyMembers,
                    sharedWalletSom = state.walletBalanceSom,
                    onOpenAddMember = { showAddFamilyDialog = true },
                    onRemoveMember = viewModel::removeFamilyMember,
                    onTrackMember = { member ->
                        viewModel.trackFamilyMember(member)
                        onDismiss()
                    }
                )
                }

                if (section == "addresses") {
                // Saved Places & Offline Routes
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(t("Избранное", "Тандалмалар"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { viewModel.addSavedPlace(t("Маршрут (${state.selectedCity.name})", "Маршрут (${state.selectedCity.name})"), state.dropoffAddress, "ROUTE") }) {
                        Text(t("+ Добавить адрес", "+ Дарек кошуу"))
                    }
                }
                if (state.savedPlaces.isEmpty()) {
                    Text(t("Пока пусто. Выберите адрес на главном экране и нажмите «Добавить адрес».", "Азырынча бош. Башкы экранда даректи тандап, «Дарек кошуу» баскычын басыңыз."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                state.savedPlaces.forEach { place ->
                    Surface(
                        onClick = {
                            viewModel.loadSavedPlaceToRoute(place)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth().testTag("load_saved_place_${place.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (place.category.contains("ROUTE")) Icons.Default.OfflinePin else Icons.Default.Place,
                                    contentDescription = null,
                                    tint = UberBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text("${place.label} (${place.city})", fontWeight = FontWeight.SemiBold)
                                    Text(place.address, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                }
                            }
                            IconButton(onClick = { viewModel.deleteSavedPlace(place.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete saved place")
                            }
                        }
                    }
                }
                }

                if (section == "orders") {
                // Trip History + B2B Filter + Lost & Found + Receipt Export
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.tripHistory, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    FilterChip(
                        selected = businessTripsOnly,
                        onClick = { businessTripsOnly = !businessTripsOnly },
                        label = { Text(t("Только рабочие", "Жумуш боюнча гана"), style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("filter_b2b_trips_chip")
                    )
                }
                val visibleTrips = remember(state.trips, businessTripsOnly) {
                    val filtered = if (businessTripsOnly) state.trips.filter { it.businessTrip } else state.trips
                    filtered.take(10)
                }
                visibleTrips.forEach { trip ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${com.example.i18n.tariffShown(trip.tariffName)} • ${trip.city}" + if (trip.businessTrip) " (B2B)" else "", fontWeight = FontWeight.Bold)
                                    Text("${trip.pickupAddress} → ${trip.dropoffAddress}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                    Text(
                                        "${state.displayCurrency.formatSom(trip.totalPriceSom)} • ${com.example.i18n.paymentShown(trip.paymentMethod)}",
                                        fontFamily = JetBrainsMono,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = UberBlue
                                    )
                                    if (trip.lostItemNote.isNotBlank()) {
                                        Text(t("Бюро находок: ${trip.lostItemNote}", "Табылгалар бөлүмү: ${trip.lostItemNote}"), style = MaterialTheme.typography.labelSmall, color = UberAmber)
                                    }
                                }
                                Row {
                                    IconButton(
                                        onClick = { lostFoundTargetTrip = trip },
                                        modifier = Modifier.testTag("lost_found_trip_${trip.id}")
                                    ) {
                                        Icon(Icons.Default.WorkOutline, contentDescription = "Lost item", tint = UberAmber)
                                    }
                                    IconButton(
                                        onClick = {
                                            viewModel.repeatTripFromHistory(trip)
                                            onDismiss()
                                        },
                                        modifier = Modifier.testTag("repeat_trip_${trip.id}")
                                    ) {
                                        Icon(Icons.Default.Replay, contentDescription = "Repeat trip", tint = UberBlue)
                                    }
                                    IconButton(onClick = { onExportSingleTripPdf(trip) }) {
                                        Icon(Icons.Default.PictureAsPdf, contentDescription = "Export receipt PDF")
                                    }
                                }
                            }
                        }
                    }
                }
                }

            }
        }
    }

    if (showWalletQrDialog) {
        ElqrPaymentDialog(
            title = t("Пополнение кошелька (ELQR)", "Капчыкты толтуруу (ELQR)"),
            amountSom = 1000,
            referenceCode = state.referralCode,
            onConfirmPaid = {
                viewModel.topUpWallet(1000, "ELQR • MBank")
                showWalletQrDialog = false
            },
            onDismiss = { showWalletQrDialog = false }
        )
    }

    if (showAddFamilyDialog) {
        var famName by remember { mutableStateOf("") }
        var famRelation by remember { mutableStateOf("Teen") }
        var famPhone by remember { mutableStateOf("+996 ") }
        var famLimit by remember { mutableStateOf("10000") }
        AlertDialog(
            onDismissRequest = { showAddFamilyDialog = false },
            title = { Text(t("Добавить в семейный профиль", "Үй-бүлө профилине кошуу")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = famName, onValueChange = { famName = it }, label = { Text(t("Имя", "Аты")) })
                    OutlinedTextField(value = famRelation, onValueChange = { famRelation = it }, label = { Text(t("Роль (Teen / Семья)", "Ролу (Teen / Үй-бүлө)")) })
                    OutlinedTextField(value = famPhone, onValueChange = { famPhone = it }, label = { Text(t("Телефон", "Телефон")) })
                    OutlinedTextField(value = famLimit, onValueChange = { famLimit = it.filter(Char::isDigit) }, label = { Text(t("Лимит (сом/мес)", "Чек (сом/ай)")) })
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.addFamilyMember(famName, famRelation, famPhone, famLimit.toIntOrNull() ?: 10000)
                    showAddFamilyDialog = false
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showAddFamilyDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    val lfTrip = lostFoundTargetTrip
    if (lfTrip != null) {
        LostFoundTicketDialog(
            trip = lfTrip,
            onSubmitTicket = { cat, note -> viewModel.submitLostItemTicket(lfTrip, cat, note) },
            onDismiss = { lostFoundTargetTrip = null }
        )
    }
}


/** Family and trusted contacts: quick "order for them" and sending them your trips. */
@Composable
private fun ClosePeopleSection(people: List<com.example.util.ClosePerson>, onSave: (List<com.example.util.ClosePerson>) -> Unit) {
    var adding by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().testTag("close_people_section")) {
        Surface(shape = RoundedCornerShape(14.dp), color = KgTurquoiseLight, modifier = Modifier.fillMaxWidth()) {
            Text(
                t("Зачем это: закажете такси маме или ребёнку, а в вашей поездке близкие увидят маршрут и машину.", "Эмнеге керек: апаңызга же балаңызга такси буйрутма кыласыз, ал эми сиздин сапарда жакындар маршрутту жана унааны көрө алышат."),
                style = MaterialTheme.typography.bodyMedium, color = KgTurquoiseDark, modifier = Modifier.padding(12.dp)
            )
        }
        if (people.isEmpty()) {
            Surface(shape = RoundedCornerShape(14.dp), color = Color.Transparent, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth().testTag("close_people_empty")) {
                Column(Modifier.padding(20.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(t("Пока никого нет", "Азырынча эч ким жок"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        people.forEachIndexed { i, p ->
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = androidx.compose.foundation.shape.CircleShape, color = KgTurquoiseLight, modifier = Modifier.size(40.dp)) {
                            Box(contentAlignment = Alignment.Center) { Text((p.name.ifBlank { "?" }).take(1).uppercase(), fontWeight = FontWeight.Bold, color = KgTurquoiseDark) }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(p.name.ifBlank { t("Без имени", "Аты жок") }, fontWeight = FontWeight.SemiBold)
                            Text(p.phone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(shape = RoundedCornerShape(50), color = if (p.shareTrips) KgTurquoiseLight else MaterialTheme.colorScheme.surface) {
                            Text(
                                if (p.shareTrips) t("видит поездки", "сапарларды көрөт") else t("только заказ", "буйрутма гана"),
                                style = MaterialTheme.typography.labelMedium, color = if (p.shareTrips) KgTurquoiseDark else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t("Получает мои поездки", "Менин сапарларымды алат"), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = p.shareTrips, onCheckedChange = { on -> onSave(people.mapIndexed { j, q -> if (j == i) q.copy(shareTrips = on) else q }) })
                        IconButton(onClick = { onSave(people.filterIndexed { j, _ -> j != i }) }) { Icon(Icons.Default.Delete, contentDescription = t("Удалить", "Өчүрүү")) }
                    }
                }
            }
        }
        if (people.size < com.example.util.PassengerPeople.MAX) {
            Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth().testTag("close_people_add")) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(t("Добавить близкого", "Жакын адам кошуу"))
            }
        }
    }
    if (adding) {
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("+996 ") }
        var share by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(t("Близкий человек", "Жакын адам")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it.take(40) }, label = { Text(t("Имя (мама, сын…)", "Аты (апа, уул…)")) }, singleLine = true)
                    OutlinedTextField(
                        value = phone, onValueChange = { phone = it.filter { c -> c.isDigit() || c == '+' || c == ' ' }.take(20) },
                        label = { Text(t("Телефон", "Телефон")) }, singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t("Получает мои поездки", "Менин сапарларымды алат"), modifier = Modifier.weight(1f))
                        Switch(checked = share, onCheckedChange = { share = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { onSave(people + com.example.util.ClosePerson(name.trim(), phone.trim(), share)); adding = false },
                    enabled = phone.count { it.isDigit() } >= 9
                ) { Text(t("Сохранить", "Сактоо")) }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text(t("Отмена", "Жокко чыгаруу")) } }
        )
    }
}


private fun profileSectionTitle(section: String?): String = when (section) {
    "orders" -> t("Заказы", "Буйрутмалар")
    "support" -> t("Поддержка", "Колдоо")
    "addresses" -> t("Мои адреса", "Менин даректерим")
    "me" -> t("Мои данные", "Менин маалыматым")
    "settings" -> t("Настройки", "Жөндөөлөр")
    "promo" -> t("Скидки и промокод", "Арзандатуу жана промокод")
    "payment" -> t("Способы оплаты", "Төлөө жолдору")
    "business" -> t("Бизнес-профиль", "Бизнес-профиль")
    "family" -> t("Близкие и семья", "Жакындар жана үй-бүлө")
    "safety" -> t("Безопасность", "Коопсуздук")
    "info" -> t("Информация", "Маалымат")
    else -> t("Профиль", "Профиль")
}

/** Main profile screen: photo, name, phone, 4 round buttons and a list (like Yandex Go). */
@Composable
private fun PassengerProfileMenu(state: KgTaxiUiState, onOpen: (String) -> Unit, onWorkInTaxi: () -> Unit, onSignOut: () -> Unit, onSignIn: () -> Unit = {}, onRegister: () -> Unit = {}) {
    // The driver app shows this only before the driver is let in: no passenger things there.
    val driver = com.example.util.AppKind.isDriver
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().testTag("profile_menu")) {
        if ((!state.isSignedIn || (com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.isAnonymous == true && com.example.ui.components.normalizeKgPhone(state.profile.phone) == null)) && !driver) {
            Surface(shape = RoundedCornerShape(14.dp), color = KgTurquoiseLight, modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
                com.example.ui.theme.WhitePanelTheme { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(t("Вы не вошли в аккаунт", "Сиз аккаунтка кире элексиз"), fontWeight = FontWeight.Bold, color = KgTurquoiseDark)
                    Text(t("Войдите, чтобы поездки, адреса и бонусы сохранялись и не потерялись.", "Сапарлар, даректер жана бонустар сакталышы үчүн кириңиз."), style = MaterialTheme.typography.bodySmall, color = KgTurquoiseDark)
                    Button(onClick = onSignIn, modifier = Modifier.fillMaxWidth().height(48.dp).testTag("profile_sign_in")) { Text(t("Войти", "Кирүү"), fontWeight = FontWeight.Bold) }
                    TextButton(onClick = onRegister, colors = ButtonDefaults.textButtonColors(contentColor = KgTurquoiseDark), modifier = Modifier.fillMaxWidth().testTag("profile_register")) { Text(t("Зарегистрироваться", "Катталуу")) }
                } }
            }
        }
        val name = state.profile.displayName.ifBlank { if (driver) t("Водитель", "Айдоочу") else t("Пассажир", "Жүргүнчү") }
        Surface(shape = androidx.compose.foundation.shape.CircleShape, color = KgTurquoiseLight, modifier = Modifier.size(92.dp)) {
            Box(contentAlignment = Alignment.Center) {
                val myPhoto = if (driver) null else rememberMyPhoto()
                if (myPhoto != null) androidx.compose.foundation.Image(myPhoto, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(androidx.compose.foundation.shape.CircleShape))
                else Text(name.take(1).uppercase(), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = KgTurquoiseDark)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(state.profile.phone.ifBlank { t("Телефон не указан", "Телефон көрсөтүлгөн эмес") }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!driver) {
        com.example.ui.components.RatingBadge(
            stars = state.passengerRides.mapNotNull { it.passengerRating },
            praise = emptyList(),
            notes = state.passengerRides.flatMap { it.passengerRatingReasons }.map { com.example.ui.components.passengerNoteLabel(it) },
            modifier = Modifier.padding(top = 8.dp).testTag("profile_my_rating"),
            background = MaterialTheme.colorScheme.surfaceVariant,
            ink = MaterialTheme.colorScheme.onSurface
        )
        }
        if (!driver) {
            Text(t("${state.profile.bonusPoints} баллов", "${state.profile.bonusPoints} упай"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp).testTag("profile_bonus_line"))
            val steps = listOf(
                state.profile.displayName.isNotBlank(), state.profile.phone.isNotBlank(),
                state.profile.homeAddress.isNotBlank(), state.profile.workAddress.isNotBlank(), state.passengerPeople.isNotEmpty()
            )
            val done = steps.count { it }
            if (done < steps.size) {
                Spacer(Modifier.height(12.dp))
                val next = when {
                    !steps[0] || !steps[1] -> t("Добавьте имя и телефон", "Атыңызды жана телефонуңузду кошуңуз")
                    !steps[2] || !steps[3] -> t("Добавьте адрес дома и работы", "Үй жана иш дарегин кошуңуз")
                    else -> t("Добавьте близких для безопасной поездки", "Коопсуз сапар үчүн жакындарды кошуңуз")
                }
                // A tap opens the page that is still empty.
                val target = when {
                    !steps[0] || !steps[1] -> "me"
                    !steps[2] || !steps[3] -> "addresses"
                    else -> "family"
                }
                Surface(onClick = { onOpen(target) }, shape = RoundedCornerShape(14.dp), color = KgTurquoiseLight, modifier = Modifier.fillMaxWidth().testTag("profile_completeness")) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(t("Профиль заполнен на ${done * 100 / steps.size}%", "Профиль ${done * 100 / steps.size}% толтурулган"), fontWeight = FontWeight.Medium, color = KgTurquoiseDark)
                        LinearProgressIndicator(progress = { done / steps.size.toFloat() }, color = com.example.ui.theme.KgTurquoise, trackColor = KgTurquoiseDark.copy(alpha = 0.2f), modifier = Modifier.fillMaxWidth())
                        Text(next, style = MaterialTheme.typography.bodySmall, color = KgTurquoiseDark)
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            ProfileRoundButton(Icons.Default.Schedule, t("Заказы", "Буйрутмалар")) { onOpen("orders") }
            ProfileRoundButton(Icons.Default.SupportAgent, t("Поддержка", "Колдоо")) { onOpen("support") }
            if (!driver) ProfileRoundButton(Icons.Default.Place, t("Адреса", "Даректер")) { onOpen("addresses") }
            ProfileRoundButton(Icons.Default.Settings, t("Настройки", "Жөндөөлөр")) { onOpen("settings") }
        }
        Spacer(Modifier.height(18.dp))
        if (!driver) {
        ProfileMenuGroup {
            // Here by phone number only: with another phone the trips would be gone.
            if (state.isSignedIn && com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.isAnonymous == true && com.example.ui.components.normalizeKgPhone(state.profile.phone) != null) {
                ProfileMenuItem(Icons.Default.CloudSync, t("Сохранить поездки", "Сапарларды сактоо"), t("Добавить Google или почту", "Google же почта кошуу"), onSignIn)
            }
            ProfileMenuItem(Icons.Default.Person, t("Мои данные", "Менин маалыматым"), t("Фото, контакты, пожелания", "Сүрөт, байланыш, каалоолор")) { onOpen("me") }
            ProfileMenuItem(Icons.Default.CardGiftcard, t("Скидки и промокод", "Арзандатуу жана промокод"), t("Ввести промокод, пригласить друга", "Промокод киргизүү, дос чакыруу")) { onOpen("promo") }
            ProfileMenuItem(Icons.Default.Payments, t("Способы оплаты", "Төлөө жолдору"), if (state.cardPayOn && state.cardMask != null) t("Карта •••• ${state.cardMask}", "Карта •••• ${state.cardMask}") else t("Наличные или QR", "Накталай же QR")) { onOpen("payment") }
        }
        Spacer(Modifier.height(12.dp))
        ProfileMenuGroup {
            ProfileMenuItem(Icons.Default.DirectionsCar, t("Работа в такси", "Таксиде иштөө"), if (com.example.data.model.AppRole.DRIVER in state.allowedRoles) t("Открыть KG Driver", "KG Driver ачуу") else t("Стать водителем KG Taxi", "KG Taxi айдоочусу болуу"), onWorkInTaxi)
            ProfileMenuItem(Icons.Default.BusinessCenter, t("Бизнес-профиль", "Бизнес-профиль"), t("Чеки на фирму", "Фирмага чектер")) { onOpen("business") }
            ProfileMenuItem(Icons.Default.FamilyRestroom, t("Близкие и семья", "Жакындар жана үй-бүлө"), if (state.passengerPeople.isEmpty()) t("Заказывать для близких", "Жакындарга буйрутма кылуу") else t("${state.passengerPeople.size} чел.", "${state.passengerPeople.size} киши")) { onOpen("family") }
            ProfileMenuItem(Icons.Default.Shield, t("Безопасность", "Коопсуздук"), t("SOS, PIN-код, поездка близким", "SOS, PIN-код, сапарды жакындарга жөнөтүү")) { onOpen("safety") }
        }
        Spacer(Modifier.height(12.dp))
        }
        ProfileMenuGroup {
            ProfileMenuItem(Icons.Default.Info, t("Информация", "Маалымат"), t("О приложении, правила", "Тиркеме жөнүндө, эрежелер")) { onOpen("info") }
        }
        if (state.isSignedIn) {
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = onSignOut, modifier = Modifier.testTag("profile_menu_sign_out")) {
                Text(t("Выйти из аккаунта", "Аккаунттан чыгуу"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ProfileRoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(82.dp)) {
        Surface(onClick = onClick, shape = androidx.compose.foundation.shape.CircleShape, color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.size(58.dp).testTag("profile_btn_$label")) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(26.dp)) }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ProfileMenuGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Column(content = content)
    }
}

@Composable
private fun ProfileMenuItem(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String?, onClick: () -> Unit) {
    Surface(onClick = onClick, color = Color.Transparent, modifier = Modifier.fillMaxWidth().testTag("profile_item_$title")) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The linked card. The card number is typed on the bank's page and never reaches us. */
@Composable
private fun MyCardSection(cards: List<com.example.data.model.SavedCard>, onLink: () -> Unit, onSelect: (String) -> Unit, onRemove: (String) -> Unit) {
    var asking by remember { mutableStateOf<com.example.data.model.SavedCard?>(null) }
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Мои карты", "Менин карталарым"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (cards.isEmpty()) {
                Text(t("Карта ещё не привязана", "Карта али байлана элек"), style = MaterialTheme.typography.bodyMedium)
            }
            // A tap chooses which card pays.
            cards.forEach { card ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().testTag("my_card_${card.id}")
                    .clickable { if (!card.active) onSelect(card.id) }) {
                    RadioButton(selected = card.active, onClick = { if (!card.active) onSelect(card.id) })
                    Text("•••• ${card.mask}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = { asking = card }, modifier = Modifier.testTag("my_card_remove_${card.id}")) {
                        Icon(Icons.Default.Delete, contentDescription = t("Отвязать карту", "Картаны ажыратуу"))
                    }
                }
            }
            Button(onClick = onLink, modifier = Modifier.fillMaxWidth().testTag("my_card_link")) {
                Text(if (cards.isEmpty()) t("Привязать карту", "Карта байлоо") else t("Добавить карту", "Карта кошуу"), fontWeight = FontWeight.Bold)
            }
            Text(t("Номер карты вводится на странице банка.", "Картанын номери банктын барагына жазылат."), style = MaterialTheme.typography.bodySmall)
            if (cards.isNotEmpty()) {
                Text(t("Платите картой, это удобно. Деньги списываются при заказе, при отмене возвращаются.", "Карта менен төлөңүз, бул ыңгайлуу. Акча буйрутма берерде алынат, жокко чыгарсаңыз кайтарылат."), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    asking?.let { card ->
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text(t("Отвязать карту?", "Картаны ажыратасызбы?")) },
            text = { Text("•••• ${card.mask}") },
            confirmButton = { TextButton(onClick = { asking = null; onRemove(card.id) }) { Text(t("Отвязать", "Ажыратуу")) } },
            dismissButton = { TextButton(onClick = { asking = null }) { Text(t("Отмена", "Жокко чыгаруу")) } }
        )
    }
}

/** Promo code, my discounts (bonuses and history) and the code to invite a friend. */
@Composable
private fun PromoSection(state: KgTaxiUiState, viewModel: KgTaxiViewModel) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { viewModel.loadPromoHistory() }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(t("Промокод", "Промокод"), fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = state.promoCodeInput,
                onValueChange = { viewModel.setPromoInput(it.uppercase().take(20)) },
                label = { Text(t("Введите промокод", "Промокод киргизиңиз")) },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("profile_promo_input")
            )
            Button(onClick = viewModel::applyPromoCode, enabled = state.promoCodeInput.isNotBlank()) { Text(t("Применить", "Колдонуу")) }
        }
        Text(t("Коды бывают в акциях KG Taxi и от друзей.", "Коддор KG Taxi акцияларында жана достордон болот."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (state.appliedPromoPercent > 0) {
            Surface(shape = RoundedCornerShape(12.dp), color = KgTurquoiseLight, modifier = Modifier.fillMaxWidth().testTag("promo_applied")) {
                Text(
                    t("${state.appliedPromoCode}: скидка ${state.appliedPromoPercent}% на следующий заказ", "${state.appliedPromoCode}: кийинки буйрутмага ${state.appliedPromoPercent}% арзандатуу"),
                    modifier = Modifier.padding(12.dp), color = KgTurquoiseDark, fontWeight = FontWeight.Medium
                )
            }
        }

        Text(t("Мои скидки", "Менин арзандатууларым"), fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t("Бонусы", "Бонустар"))
                    Text(t("Можно списать при оплате поездки", "Сапар үчүн төлөгөндө жумшаса болот"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(t("${state.profile.bonusPoints} баллов", "${state.profile.bonusPoints} упай"), fontWeight = FontWeight.Bold)
            }
        }
        state.promoHistory.firstOrNull()?.let {
            Text(
                t("Раньше: ", "Мурда: ") + state.promoHistory.joinToString(", ") { h -> h.substringBefore("|") + " (" + h.substringAfter("|") + ")" },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        val code = viewModel.myInviteCode()
        if (code != null) {
            Surface(shape = RoundedCornerShape(16.dp), color = KgTurquoiseLight, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                com.example.ui.theme.WhitePanelTheme { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(t("Ваш код для друзей", "Достор үчүн кодуңуз"), color = KgTurquoiseDark)
                    Text(code, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, color = KgTurquoiseDark, modifier = Modifier.testTag("my_invite_code"))
                    Text(t("Друг получит скидку ${state.appConfig.referralPercent}% на первую поездку.", "Досуңуз биринчи сапарга ${state.appConfig.referralPercent}% арзандатуу алат."), style = MaterialTheme.typography.bodySmall, color = KgTurquoiseDark)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, t("Мой код в KG Taxi: $code — скидка на первую поездку. Скачать: https://mramantur-site.vercel.app/", "KG Taxi'деги кодум: $code — биринчи сапарга арзандатуу. Жүктөө: https://mramantur-site.vercel.app/"))
                            }
                            context.startActivity(Intent.createChooser(send, t("Поделиться кодом", "Кодду бөлүшүү")))
                        }, modifier = Modifier.weight(1f)) { Text(t("Поделиться", "Бөлүшүү")) }
                        OutlinedButton(onClick = {
                            (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                                .setPrimaryClip(android.content.ClipData.newPlainText("code", code))
                            android.widget.Toast.makeText(context, t("Код скопирован", "Код көчүрүлдү"), android.widget.Toast.LENGTH_SHORT).show()
                        }, modifier = Modifier.weight(1f)) { Text(t("Копировать", "Көчүрүү")) }
                    }
                } }
            }
        }
    }
}

/** Safety: SOS, PIN code, sending the trip to close people. */
@Composable
private fun SafetySection(state: KgTaxiUiState, onOpenFamily: () -> Unit, onOpenSupport: () -> Unit) {
    val context = LocalContext.current
    var shareHelp by remember { mutableStateOf(false) }
    val sharing = state.passengerPeople.filter { it.shareTrips }
    val red = Color(0xFFC62828)
    @Composable
    fun Tile(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, note: String, bg: Color, fg: Color, tag: String, modifier: Modifier, onClick: () -> Unit) {
        Surface(onClick = onClick, shape = RoundedCornerShape(18.dp), color = bg, modifier = modifier.fillMaxHeight().testTag(tag)) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 18.dp).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(30.dp))
                Text(title, fontWeight = FontWeight.Bold, color = fg)
                Text(note, style = MaterialTheme.typography.bodySmall, color = fg, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
            Tile(Icons.Default.Call, "112", t("Позвонить", "Чалуу"), Color(0xFFFDECEA), red, "safety_call_112", Modifier.weight(1f)) {
                runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:112"))) }
            }
            Tile(
                Icons.Default.Group, t("Близкие", "Жакындар"),
                if (sharing.isEmpty()) t("Добавьте, чтобы видели поездку", "Сапарды көрүшү үчүн кошуңуз") else t("Видят поездки: ${sharing.size}", "Сапарды көрөт: ${sharing.size}"),
                KgTurquoiseLight, KgTurquoiseDark, "safety_close", Modifier.weight(1f), onOpenFamily
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
            Tile(Icons.Default.Share, t("Поделиться", "Бөлүшүү"), t("Маршрут и машина", "Маршрут жана унаа"), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurface, "safety_share", Modifier.weight(1f)) { shareHelp = true }
            Tile(Icons.Default.Report, t("Жалоба", "Даттануу"), t("Написать в поддержку", "Колдоого жазуу"), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurface, "safety_report", Modifier.weight(1f), onOpenSupport)
        }
        Text(t("Как мы защищаем", "Биз кантип коргойбуз"), fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
        listOf(
            Icons.Default.VerifiedUser to t("Водители проверены: паспорт, права, техпаспорт. Фото машины обновляется каждые 30 дней.", "Айдоочулар текшерилген: паспорт, күбөлүк, техпаспорт. Унаанын сүрөтү 30 күндө бир жаңыланат."),
            Icons.Default.Pin to t("PIN-код: назовите его водителю, чтобы убедиться, что это ваша машина.", "PIN-код: бул сиздин унаа экенине ынануу үчүн айдоочуга айтыңыз."),
            Icons.Default.Sos to t("Кнопка SOS в поездке: быстрый звонок 112 и сигнал диспетчеру.", "Сапардагы SOS баскычы: 112ге тез чалуу жана диспетчерге белги.")
        ).forEach { (icon, text) ->
            Row(verticalAlignment = Alignment.Top) {
                Icon(icon, contentDescription = null, tint = com.example.ui.components.inkTurquoise(), modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    if (shareHelp) {
        AlertDialog(
            onDismissRequest = { shareHelp = false },
            title = { Text(t("Поделиться поездкой", "Сапарды бөлүшүү")) },
            text = { Text(t("Во время поездки нажмите «Поделиться»: близкие получат маршрут и машину. Чтобы они видели поездки сами, добавьте их в «Близкие».", "Сапар учурунда «Бөлүшүү» баскычын басыңыз: жакындар маршрутту жана унааны алышат. Алар сапарларды өзү көрүшү үчүн «Жакындар» бөлүмүнө кошуңуз.")) },
            confirmButton = { TextButton(onClick = { shareHelp = false }) { Text(t("Понятно", "Түшүндүм")) } },
            dismissButton = { TextButton(onClick = { shareHelp = false; onOpenFamily() }) { Text(t("Мои близкие", "Менин жакындарым")) } }
        )
    }
}

private fun ticketStatus(status: String): Pair<String, Boolean> = when (status) {
    "resolved" -> t("Решено", "Чечилди") to true
    "answered" -> t("Есть ответ", "Жооп бар") to true
    else -> t("Отправлено", "Жөнөтүлдү") to false
}

private fun fmtWhen(ms: Long): String =
    java.text.SimpleDateFormat("d MMM, HH:mm", com.example.i18n.dateLocale).format(java.util.Date(ms))

/** Message to support: topic, a list of my messages with their state, and the conversation. */
@Composable
private fun SupportSection(state: KgTaxiUiState, viewModel: KgTaxiViewModel) {
    var text by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf<String?>(null) }
    var openId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { viewModel.watchMySupport() }
    val topics = listOf(
        "trip" to t("Поездка", "Сапар"),
        "pay" to t("Оплата", "Төлөм"),
        "lost" to t("Забытая вещь", "Унутулган буюм"),
        "other" to t("Другое", "Башка")
    )
    val open = state.mySupportTickets.firstOrNull { it.id == openId }
    if (open != null) {
        SupportThreadView(open, state, viewModel, onBack = { openId = null; viewModel.openSupportThread(null) })
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(t("Напишите нам: поможем с поездкой, оплатой или забытыми вещами.", "Бизге жазыңыз: сапар, төлөм же унутулган буюм боюнча жардам беребиз."), style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            topics.forEach { (key, label) ->
                FilterChip(selected = topic == key, onClick = { topic = if (topic == key) null else key }, label = { Text(label) })
            }
        }
        OutlinedTextField(value = text, onValueChange = { text = it.take(1000) }, label = { Text(t("Ваш вопрос", "Сурооңуз")) }, minLines = 4, modifier = Modifier.fillMaxWidth().testTag("profile_support_text"))
        Button(onClick = { viewModel.sendSupportMessage(text, null, topic); text = ""; topic = null }, enabled = text.isNotBlank() && !state.supportSending, modifier = Modifier.fillMaxWidth()) { Text(t("Отправить", "Жөнөтүү")) }
        Text(t("Жалоба на конкретную поездку — в «Заказы» → «Пожаловаться».", "Конкреттүү сапарга даттануу — «Буйрутмалар» → «Даттануу»."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(t("Мои обращения", "Менин кайрылууларым"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (!state.isSignedIn) {
            Text(t("Войдите в аккаунт, чтобы видеть свои обращения.", "Кайрылууларды көрүү үчүн аккаунтка кириңиз."), style = MaterialTheme.typography.bodySmall)
        } else if (state.mySupportTickets.isEmpty()) {
            Text(t("Пока нет обращений. Отправленные сообщения появятся здесь.", "Азырынча кайрылуу жок. Жөнөтүлгөн билдирүүлөр ушул жерде көрүнөт."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        state.mySupportTickets.forEach { tk ->
            val (label, done) = ticketStatus(tk.status)
            Surface(
                onClick = { openId = tk.id; viewModel.openSupportThread(tk.id) },
                shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth().testTag("support_ticket_${tk.id}")
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(tk.text, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, fontWeight = if (tk.hasUnreadReply) FontWeight.Bold else FontWeight.Normal)
                        Text(fmtWhen(tk.createdAtMillis), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Surface(shape = RoundedCornerShape(50), color = if (tk.hasUnreadReply) MaterialTheme.colorScheme.primary else if (done) KgTurquoiseLight else MaterialTheme.colorScheme.surface) {
                        Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            color = if (tk.hasUnreadReply) MaterialTheme.colorScheme.onPrimary else if (done) KgTurquoiseDark else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}

/** The conversation: my first message, the answers from support and what I wrote after. */
@Composable
private fun SupportThreadView(tk: com.example.data.firebase.MyTicket, state: KgTaxiUiState, viewModel: KgTaxiViewModel, onBack: () -> Unit) {
    var reply by remember { mutableStateOf("") }
    val (label, _) = ticketStatus(tk.status)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text(t("← Назад", "← Артка")) }
            Spacer(Modifier.weight(1f))
            Text(label, style = MaterialTheme.typography.labelLarge, color = com.example.ui.components.inkTurquoise())
        }
        SupportBubble(fromSupport = false, text = tk.text, whenMs = tk.createdAtMillis)
        state.supportThread.forEach { SupportBubble(it.fromSupport, it.text, it.createdAtMillis) }
        if (tk.status == "open" && state.supportThread.none { it.fromSupport }) {
            Text(t("Получили. Ответим в ближайшее время, ответ появится здесь.", "Алдык. Жакында жооп беребиз, жооп ушул жерде чыгат."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OutlinedTextField(value = reply, onValueChange = { reply = it.take(1000) }, label = { Text(t("Сообщение", "Билдирүү")) }, modifier = Modifier.fillMaxWidth().testTag("support_reply_text"))
        Button(onClick = { viewModel.sendSupportFollowUp(tk.id, reply); reply = "" }, enabled = reply.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text(t("Отправить", "Жөнөтүү")) }
    }
}

@Composable
private fun SupportBubble(fromSupport: Boolean, text: String, whenMs: Long) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (fromSupport) Arrangement.Start else Arrangement.End) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (fromSupport) MaterialTheme.colorScheme.surfaceVariant else KgTurquoiseLight,
            contentColor = if (fromSupport) MaterialTheme.colorScheme.onSurface else com.example.ui.theme.KgInk,
            modifier = Modifier.fillMaxWidth(0.82f)
        ) {
            Column(Modifier.padding(10.dp)) {
                Text(text)
                Text(
                    (if (fromSupport) t("Поддержка • ", "Колдоо • ") else "") + fmtWhen(whenMs),
                    style = MaterialTheme.typography.labelSmall, color = if (fromSupport) MaterialTheme.colorScheme.onSurfaceVariant else KgTurquoiseDark
                )
            }
        }
    }
}

/** About the app: logo and version, help, documents and the site. */
@Composable
private fun InfoSection(state: KgTaxiUiState, viewModel: KgTaxiViewModel, onHowTo: () -> Unit, onSupport: () -> Unit) {
    val context = LocalContext.current
    var faqOpen by remember { mutableStateOf(false) }
    fun open(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(60.dp)) {
                Box(contentAlignment = Alignment.Center) { Text("KG", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleLarge) }
            }
            Text("KG Taxi", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            Text(t("Такси, межгород и доставка по Кыргызстану", "Кыргызстан боюнча такси, шаар аралык жана жеткирүү"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t("Версия ${com.example.BuildConfig.VERSION_NAME}", "Версия ${com.example.BuildConfig.VERSION_NAME}"), fontWeight = FontWeight.Medium)
                    Text(if (state.updateAvailable != null) t("Есть новая версия ${state.updateAvailable.versionName}", "Жаңы версия бар ${state.updateAvailable.versionName}") else t("Проверьте, нет ли обновления", "Жаңыртуу бар-жогун текшериңиз"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(onClick = { viewModel.checkForUpdate(manual = true) }, modifier = Modifier.testTag("info_check_update")) { Text(t("Проверить", "Текшерүү")) }
            }
        }
        Text(t("Помощь", "Жардам"), fontWeight = FontWeight.Bold)
        ProfileMenuGroup {
            ProfileMenuItem(Icons.Default.HelpOutline, t("Как пользоваться", "Кантип пайдалануу"), t("Короткое обучение", "Кыска үйрөтүү"), onHowTo)
            ProfileMenuItem(Icons.Default.QuestionAnswer, t("Частые вопросы", "Көп берилүүчү суроолор"), t("Ответы без звонка", "Чалбай жооп алуу")) { faqOpen = true }
            ProfileMenuItem(Icons.Default.SupportAgent, t("Написать в поддержку", "Колдоого жазуу"), null, onSupport)
        }
        Text(t("Документы и сайт", "Документтер жана сайт"), fontWeight = FontWeight.Bold)
        ProfileMenuGroup {
            ProfileMenuItem(Icons.Default.Policy, t("Правила сервиса", "Кызмат эрежелери"), null) { open("https://mramantur-site.vercel.app/rules.html") }
            ProfileMenuItem(Icons.Default.Policy, t("Публичная оферта", "Ачык оферта"), null) { open("https://mramantur-site.vercel.app/offer.html") }
            ProfileMenuItem(Icons.Default.Policy, t("Политика конфиденциальности", "Купуялык саясаты"), null) { open("https://mramantur-site.vercel.app/privacy.html") }
            ProfileMenuItem(Icons.Default.Language, t("Сайт и последняя версия", "Сайт жана акыркы версия"), null) { open("https://mramantur-site.vercel.app/") }
        }
    }
    if (faqOpen) {
        val faq = listOf(
            t("Как заказать такси?", "Такси кантип буйрутма кылам?") to t("На главном экране укажите «Куда едем?», выберите тариф и нажмите «Заказать». Водитель увидит заказ и приедет.", "Башкы экранда «Кайда барабыз?» деп көрсөтүп, тарифти тандап «Буйрутма» басыңыз. Айдоочу буйрутманы көрүп келет."),
            t("Как платить?", "Кантип төлөйм?") to t("Водителю наличными или по QR. Оплата картой появится позже.", "Айдоочуга накталай же QR менен. Карта менен төлөө кийинчерээк чыгат."),
            t("Что такое PIN-код?", "PIN-код деген эмне?") to t("Это код поездки. Назовите его водителю, чтобы убедиться, что это ваша машина.", "Бул сапардын коду. Бул сиздин унаа экенине ынануу үчүн айдоочуга айтыңыз."),
            t("Как применить промокод?", "Промокодду кантип колдоном?") to t("Профиль → «Скидки и промокод». Код друга действует на первую поездку.", "Профиль → «Арзандатуу жана промокод». Досунун коду биринчи сапарга жарайт."),
            t("Забыл вещь в машине", "Унаада буюм унутуп калдым") to t("Напишите в поддержку и выберите тему «Забытая вещь». Мы свяжемся с водителем.", "Колдоого жазып, «Унутулган буюм» темасын тандаңыз. Биз айдоочу менен байланышабыз."),
            t("Как стать водителем?", "Айдоочу кантип болом?") to t("Профиль → «Работа в такси». Установите приложение «KG Driver» и пройдите регистрацию.", "Профиль → «Таксиде иштөө». «KG Driver» тиркемесин орнотуп, катталыңыз.")
        )
        AlertDialog(
            onDismissRequest = { faqOpen = false },
            title = { Text(t("Частые вопросы", "Көп берилүүчү суроолор")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    faq.forEach { (q, a) ->
                        Column {
                            Text(q, fontWeight = FontWeight.Bold)
                            Text(a, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { faqOpen = false }) { Text(t("Закрыть", "Жабуу")) } }
        )
    }
}


/** Language, sounds and notifications. */
@Composable
private fun GeneralSettingsSection(state: KgTaxiUiState, viewModel: KgTaxiViewModel) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("app_settings", android.content.Context.MODE_PRIVATE) }
    var promoNotes by remember { mutableStateOf(prefs.getBoolean("promo_notifications", true)) }
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().testTag("general_settings")) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Язык", "Тил"), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = viewModel::cycleLanguage) { Text(if (com.example.i18n.Lang.kg) "Кыргызча" else if (com.example.i18n.Lang.en) "English" else "Русский") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Звуки в приложении", "Тиркемедеги үндөр"), modifier = Modifier.weight(1f))
                Switch(checked = state.soundEnabled, onCheckedChange = { viewModel.toggleSound() })
            }
            com.example.ui.components.SoundChoices(driver = com.example.util.AppKind.isDriver)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t("Акции и скидки", "Акциялар жана арзандатуулар"))
                    Text(t("Уведомления о промокодах", "Промокоддор тууралуу билдирмелер"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = promoNotes, onCheckedChange = { promoNotes = it; prefs.edit().putBoolean("promo_notifications", it).apply() })
            }
            TextButton(onClick = {
                runCatching {
                    context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName))
                }
            }) { Text(t("Настройки уведомлений телефона", "Телефондун билдирме жөндөөлөрү")) }
        }
    }
}


/** Explains the two-app setup before sending a passenger to the driver app. */
@Composable
private fun BecomeDriverDialog(onClose: () -> Unit, onCancel: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val installed = remember { com.example.util.AppKind.isDriverInstalled(context) }
    AlertDialog(
        onDismissRequest = onCancel,
        icon = { Icon(Icons.Default.DirectionsCar, contentDescription = null) },
        title = { Text(t("Стать водителем", "Айдоочу болуу")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(t("Для работы нужно отдельное приложение «KG Driver». Вход в него тот же, что и здесь.", "Иштөө үчүн өзүнчө «KG Driver» тиркемеси керек. Кирүү ушул эле."))
                Text(t("1. Установите приложение\n2. Заполните анкету о себе\n3. Таксопарк проверит ваши документы", "1. Тиркемени орнотуңуз\n2. Өзүңүз жөнүндө анкета толтуруңуз\n3. Таксопарк документтериңизди текшерет"))
                TextButton(onClick = {
                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(android.content.Intent.EXTRA_TEXT, t("Работай водителем в KG Taxi. Скачать приложение: ", "KG Taxi айдоочусу бол. Тиркемени жүктөө: ") + com.example.util.AppKind.DRIVER_PAGE_URL)
                    }
                    context.startActivity(android.content.Intent.createChooser(send, t("Отправить ссылку", "Шилтемени жөнөтүү")))
                }) { Text(t("Отправить ссылку другу", "Шилтемени досуңузга жөнөтүү")) }
            }
        },
        confirmButton = {
            Button(onClick = { com.example.util.AppKind.openDriverApp(context); onClose() }) {
                Text(if (installed) t("Открыть KG Driver", "KG Driver ачуу") else t("Установить KG Driver", "KG Driver орнотуу"))
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(t("Не сейчас", "Азыр эмес")) } }
    )
}


@Composable
private fun AddressRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, address: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(
                address.ifBlank { t("Укажите адрес", "Даректи жазыңыз") },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
        Icon(if (address.isBlank()) Icons.Default.Add else Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}


@Composable
private fun SettingsGroupTitle(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun SettingsRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, note: String? = null, trailing: String? = null, tint: Color = MaterialTheme.colorScheme.primary, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Row(
        modifier = modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint)
        Column(Modifier.weight(1f)) {
            Text(title)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (trailing != null) Text(trailing, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Payment, business account, ride wishes, text size, updates and account deletion. */
@Composable
private fun SettingsMore(state: KgTaxiUiState, viewModel: KgTaxiViewModel) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("app_settings", android.content.Context.MODE_PRIVATE) }
    var tripNotes by remember { mutableStateOf(prefs.getBoolean("trip_notifications", true)) }
    var businessOpen by remember { mutableStateOf(false) }
    var deleteOpen by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { viewModel.watchBusinessRequest() }
    val card = MaterialTheme.colorScheme.surfaceVariant

    SettingsGroupTitle(t("Оплата и бизнес", "Төлөм жана бизнес"))
    Surface(shape = RoundedCornerShape(16.dp), color = card, modifier = Modifier.fillMaxWidth()) {
        Column {
            if (state.cardPayOn) {
                SettingsRow(
                    Icons.Default.CreditCard, t("Банковская карта", "Банк картасы"),
                    note = state.cardMask?.let { "•••• $it" } ?: t("Не привязана", "Байланышкан эмес"),
                    trailing = if (state.cardMask != null) t("Отвязать", "Ажыратуу") else t("Привязать", "Байлоо"),
                    modifier = Modifier.testTag("settings_card"),
                    onClick = { if (state.cardMask != null) viewModel.unlinkCard() else viewModel.linkCard() }
                )
            } else {
                SettingsRow(Icons.Default.CreditCard, t("Банковские карты", "Банк карталары"), note = t("Откроется после подключения банка", "Банк туташканда ачылат"), modifier = Modifier.testTag("settings_card"))
            }
            HorizontalDivider()
            SettingsRow(Icons.Default.Payments, t("Оплата по умолчанию", "Демейки төлөм"), trailing = t("Наличные", "Накталай"))
            HorizontalDivider()
            val br = state.businessRequest
            SettingsRow(
                Icons.Default.BusinessCenter, t("Бизнес-аккаунт", "Бизнес-аккаунт"),
                note = when (br?.status) {
                    "approved" -> br.company
                    "pending" -> t("Заявка на проверке: ${br.company}", "Арыз текшерилүүдө: ${br.company}")
                    "rejected" -> t("Отклонено. Можно подать заново", "Четке кагылды. Кайра берсе болот")
                    else -> t("Подать заявку: название, ИНН, контакт", "Арыз берүү: аталышы, ИНН, байланыш")
                },
                trailing = when (br?.status) { "approved" -> t("Одобрен", "Бекитилди"); "pending" -> t("На проверке", "Текшерүүдө"); else -> null },
                modifier = Modifier.testTag("settings_business"),
                onClick = { if (br?.status != "pending" && br?.status != "approved") businessOpen = true }
            )
        }
    }

    SettingsGroupTitle(t("Пожелания водителю", "Айдоочуга каалоолор"))
    Surface(shape = RoundedCornerShape(16.dp), color = card, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
            val p = state.preferences
            listOf(
                Triple(t("Тихая поездка", "Тынч сапар"), p.quietRide) { v: Boolean -> viewModel.updatePreferences { it.copy(quietRide = v) } },
                Triple(t("Кондиционер", "Кондиционер"), p.climateAc) { v: Boolean -> viewModel.updatePreferences { it.copy(climateAc = v) } },
                Triple(t("Помощь с багажом", "Жүк менен жардам"), p.luggageHelp) { v: Boolean -> viewModel.updatePreferences { it.copy(luggageHelp = v) } },
                Triple(t("Еду с животным", "Үй жаныбары менен"), p.petFriendly) { v: Boolean -> viewModel.updatePreferences { it.copy(petFriendly = v) } }
            ).forEach { (label, on, set) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, modifier = Modifier.weight(1f))
                    Switch(checked = on, onCheckedChange = set)
                }
            }
        }
    }

    SettingsGroupTitle(t("Уведомления", "Билдирмелер"))
    Surface(shape = RoundedCornerShape(16.dp), color = card, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t("О поездке", "Сапар жөнүндө"))
                Text(t("Водитель найден, приехал", "Айдоочу табылды, келди"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = tripNotes, onCheckedChange = { tripNotes = it; prefs.edit().putBoolean("trip_notifications", it).apply() }, modifier = Modifier.testTag("trip_notifications_switch"))
        }
    }

    SettingsGroupTitle(t("Приложение", "Тиркеме"))
    Surface(shape = RoundedCornerShape(16.dp), color = card, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("Размер текста", "Тексттин өлчөмү"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0.9f to t("Мелкий", "Кичине"), 1f to t("Обычный", "Кадимки"), 1.15f to t("Крупный", "Чоң"), 1.3f to t("Макс.", "Макс.")).forEach { (v, label) ->
                    FilterChip(selected = state.textScale == v, onClick = { viewModel.setTextScale(v) }, label = { Text(label, maxLines = 1) }, modifier = Modifier.testTag("text_scale_$v"))
                }
            }
        }
    }
    Surface(shape = RoundedCornerShape(16.dp), color = card, modifier = Modifier.fillMaxWidth()) {
        SettingsRow(
            Icons.Default.Refresh, t("Версия ${com.example.BuildConfig.VERSION_NAME}", "Версия ${com.example.BuildConfig.VERSION_NAME}"),
            trailing = t("Проверить обновление", "Жаңыртууну текшерүү"),
            modifier = Modifier.testTag("settings_check_update"),
            onClick = { viewModel.checkForUpdate(manual = true) }
        )
    }

    if (state.isSignedIn) {
        SettingsGroupTitle(t("Данные", "Маалыматтар"))
        Surface(shape = RoundedCornerShape(16.dp), color = card, modifier = Modifier.fillMaxWidth()) {
            SettingsRow(Icons.Default.DeleteForever, t("Удалить аккаунт", "Аккаунтту өчүрүү"), tint = Color(0xFFC62828), modifier = Modifier.testTag("settings_delete_account"), onClick = { deleteOpen = true })
        }
    }

    if (businessOpen) BusinessRequestDialog(state.profile.phone, state.profile.companyEmail, onClose = { businessOpen = false }) { c, i, n, p, m -> viewModel.submitBusinessRequest(c, i, n, p); if (m.isNotBlank()) viewModel.updateProfile { it.copy(companyEmail = m) }; businessOpen = false }
    if (deleteOpen) DeleteAccountDialog(state, viewModel) { deleteOpen = false }
}

@Composable
private fun BusinessRequestDialog(phone: String, email: String, onClose: () -> Unit, onSend: (String, String, String, String, String) -> Unit) {
    var company by remember { mutableStateOf("") }
    var inn by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var ph by remember { mutableStateOf(phone) }
    var mail by remember { mutableStateOf(email.takeIf { it != "receipts@company.kg" }.orEmpty()) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(t("Бизнес-аккаунт", "Бизнес-аккаунт")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(t("Чеки на фирму и один счёт в конце месяца. Мы проверим заявку.", "Фирмага чектер жана айдын аягында бир эсеп. Арызды текшеребиз."), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(company, { company = it.take(80) }, label = { Text(t("Название компании", "Компаниянын аталышы")) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("business_company"))
                OutlinedTextField(inn, { inn = it.filter(Char::isDigit).take(14) }, label = { Text(t("ИНН (14 цифр)", "ИНН (14 сан)")) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("business_inn"))
                OutlinedTextField(contact, { contact = it.take(60) }, label = { Text(t("Контактное лицо", "Байланыш адамы")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(ph, { ph = it.take(20) }, label = { Text(t("Телефон", "Телефон")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(mail, { mail = it.take(80) }, label = { Text(t("Почта бухгалтерии для чеков", "Чектер үчүн бухгалтерия почтасы")) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("business_email"))
                Text(t("Эта почта сохранится в профиле. Чек по поездке можно отправить из «Моих поездок» кнопкой «Чек». Счёт за месяц мы выставим после проверки заявки.", "Бул почта профилде сакталат. Сапардын чегин «Менин сапарларым» бөлүмүндөгү «Чек» баскычы менен жөнөтсө болот. Айлык эсепти арыз текшерилгенден кийин чыгарабыз."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            Button(onClick = { onSend(company, inn, contact, ph, mail.trim()) }, enabled = company.trim().length >= 2 && inn.length == 14 && contact.isNotBlank() && ph.filter(Char::isDigit).length >= 9 && (mail.isBlank() || android.util.Patterns.EMAIL_ADDRESS.matcher(mail.trim()).matches())) {
                Text(t("Отправить заявку", "Арыз жөнөтүү"))
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(t("Отмена", "Жокко чыгаруу")) } }
    )
}


/** Payment choice while online payments are off: cash (or QR to the driver), card soon, bonuses and business receipts. */
@Composable
private fun PaymentChoiceSection(state: KgTaxiUiState, viewModel: KgTaxiViewModel) {
    val outline = MaterialTheme.colorScheme.outlineVariant
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(shape = RoundedCornerShape(14.dp), color = KgTurquoiseLight, border = androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary), modifier = Modifier.fillMaxWidth().testTag("payment_cash")) {
            com.example.ui.theme.WhitePanelTheme { Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Default.Payments, contentDescription = null, tint = KgTurquoiseDark)
                Column(Modifier.weight(1f)) {
                    Text(t("Наличные или QR", "Накталай же QR"), fontWeight = FontWeight.Medium)
                    Text(t("Платите водителю в машине", "Айдоочуга унаада төлөйсүз"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Default.Check, contentDescription = null, tint = KgTurquoiseDark)
            } }
        }
        if (!state.cardPayOn) {
            Surface(shape = RoundedCornerShape(14.dp), color = Color.Transparent, border = androidx.compose.foundation.BorderStroke(1.dp, outline), modifier = Modifier.fillMaxWidth().testTag("payment_card_soon")) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Default.CreditCard, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f)) {
                        Text(t("Банковская карта", "Банк картасы"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(t("Скоро", "Жакында"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t("Списывать бонусы", "Бонустарды жумшоо"))
                        Text(t("Сейчас ${state.profile.bonusPoints} баллов", "Азыр ${state.profile.bonusPoints} упай"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = state.useBonusPoints, onCheckedChange = { viewModel.toggleUseBonusPoints() }, modifier = Modifier.testTag("payment_bonus_switch"))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t("Для работы", "Иш үчүн"))
                        Text(t("Чек на компанию", "Компанияга чек"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = state.profile.businessProfileActive, onCheckedChange = { on -> viewModel.updateProfile { it.copy(businessProfileActive = on) } }, modifier = Modifier.testTag("payment_business_switch"))
                }
            }
        }
    }
}


/** Work trips: the switch and company data for receipts, and the business account request with its status. */
@Composable
private fun BusinessSection(
    state: KgTaxiUiState, viewModel: KgTaxiViewModel, strings: KgStrings,
    companyInput: String, onCompany: (String) -> Unit, innInput: String, onInn: (String) -> Unit, emailInput: String, onEmail: (String) -> Unit,
    onSignInWithGoogle: () -> Unit = {}
) {
    LaunchedEffect(Unit) { viewModel.watchBusinessRequest() }
    val br = state.businessRequest
    var requestOpen by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(t("Для рабочих поездок в чеке будут название фирмы и ИНН. Чек можно отправить из «Моих поездок» кнопкой «Чек».", "Жумуш сапарларынын чегинде фирманын аталышы жана ИНН болот. Чекти «Менин сапарларым» бөлүмүндөгү «Чек» баскычы менен жөнөтсө болот."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (state.profile.companyName.isNotBlank() && state.profile.businessProfileActive) {
            Surface(shape = RoundedCornerShape(14.dp), color = KgTurquoiseLight, modifier = Modifier.fillMaxWidth().testTag("business_company_card")) {
                Column(Modifier.padding(12.dp)) {
                    Text(state.profile.companyName, fontWeight = FontWeight.Bold, color = KgTurquoiseDark)
                    Text(t("ИНН ${state.businessCompanyInn.ifBlank { "не указан" }} • чеки: ${state.profile.companyEmail.ifBlank { "почта не указана" }}", "ИНН ${state.businessCompanyInn.ifBlank { "көрсөтүлгөн эмес" }} • чектер: ${state.profile.companyEmail.ifBlank { "почта көрсөтүлгөн эмес" }}"), style = MaterialTheme.typography.bodySmall, color = KgTurquoiseDark)
                }
            }
        }
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t("Поездки по работе", "Жумуш сапарлары"), fontWeight = FontWeight.Bold)
                        Text(t("Чеки с названием и ИНН фирмы", "Фирманын аталышы жана ИНН менен чектер"), style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = state.profile.businessProfileActive, onCheckedChange = { on -> viewModel.updateProfile { it.copy(businessProfileActive = on) } }, modifier = Modifier.testTag("business_profile_switch"))
                }
                if (state.profile.businessProfileActive) {
                    OutlinedTextField(value = companyInput, onValueChange = { onCompany(it.take(80)) }, label = { Text(t("Название компании", "Компаниянын аталышы")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = innInput, onValueChange = { onInn(it.filter(Char::isDigit).take(14)) },
                        label = { Text(t("ИНН (14 цифр) • ${innInput.length} из 14", "ИНН (14 сан) • ${innInput.length} / 14")) },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(value = emailInput, onValueChange = { onEmail(it.take(80)) }, label = { Text(t("Почта для чеков", "Чектер үчүн почта")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    FilledTonalButton(
                        onClick = {
                            viewModel.updateProfile { it.copy(companyName = companyInput.trim(), companyEmail = emailInput.trim()) }
                            viewModel.setBusinessCompanyInn(innInput)
                        },
                        enabled = companyInput.isNotBlank() && (innInput.isEmpty() || innInput.length == 14),
                        modifier = Modifier.align(Alignment.End).testTag("business_save")
                    ) { Text(strings.save) }
                }
            }
        }
        val context = LocalContext.current
        // Month report: pick the month (this one and five before), see every work trip, send a table to the accountant.
        var monthBack by remember { mutableStateOf(0) }
        val (monthStart, monthEnd) = remember(monthBack) {
            val c = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.DAY_OF_MONTH, 1); set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0); add(java.util.Calendar.MONTH, -monthBack)
            }
            val start = c.timeInMillis
            c.add(java.util.Calendar.MONTH, 1)
            start to c.timeInMillis
        }
        val monthTitle = remember(monthStart, com.example.i18n.Lang.en) { java.text.SimpleDateFormat("LLLL yyyy", com.example.i18n.dateLocale).format(java.util.Date(monthStart)).replaceFirstChar { it.uppercase() } }
        val work = state.trips.filter { it.businessTrip && it.createdAtMillis in monthStart until monthEnd && it.status.equals("COMPLETED", ignoreCase = true) }
            .sortedBy { it.createdAtMillis }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (monthBack < 5) monthBack++ }, enabled = monthBack < 5, modifier = Modifier.testTag("business_month_prev")) { Text("‹") }
            Text(monthTitle, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            TextButton(onClick = { if (monthBack > 0) monthBack-- }, enabled = monthBack > 0, modifier = Modifier.testTag("business_month_next")) { Text("›") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().testTag("business_month_stats")) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.weight(1f)) {
                Column(Modifier.padding(12.dp)) {
                    Text(t("Поездок", "Сапар"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${work.size}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                }
            }
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.weight(1f)) {
                Column(Modifier.padding(12.dp)) {
                    Text(t("Сумма", "Суммасы"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${work.sumOf { it.totalPriceSom }} сом", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if (work.isNotEmpty()) {
            val rowFmt = java.text.SimpleDateFormat("d.MM HH:mm", java.util.Locale("ru"))
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().testTag("business_trip_list")) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    work.forEach { tr ->
                        Row(verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                Text(rowFmt.format(java.util.Date(tr.createdAtMillis)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${tr.pickupAddress} → ${tr.dropoffAddress}", style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                            Text("${tr.totalPriceSom} ${t("сом", "сом")}", fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        OutlinedButton(
            onClick = {
                val fmt = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale("ru"))
                fun csv(v: String) = "\"" + v.replace("\"", "\"\"") + "\""
                val table = buildString {
                    append('\uFEFF')
                    appendLine(listOf(t("Дата и время", "Күнү жана убактысы"), t("Откуда", "Кайдан"), t("Куда", "Кайда"), t("Водитель", "Айдоочу"), t("Машина", "Унаа"), t("Сумма, сом", "Суммасы, сом"), t("Заказ №", "Буйрутма №")).joinToString(";"))
                    work.forEach {
                        appendLine(listOf(fmt.format(java.util.Date(it.createdAtMillis)), it.pickupAddress, it.dropoffAddress, it.driverName, it.driverCar, it.totalPriceSom.toString(), it.id.takeLast(8)).joinToString(";") { v -> csv(v) })
                    }
                    appendLine(listOf("", "", "", "", t("ИТОГО", "ЖАЛПЫ"), work.sumOf { it.totalPriceSom }.toString(), "").joinToString(";") { v -> csv(v) })
                }
                val body = buildString {
                    append(t("Рабочие поездки: ", "Жумуш сапарлары: ")).append(monthTitle).append('\n')
                    if (state.profile.companyName.isNotBlank()) append(state.profile.companyName).append(" • ИНН ").append(state.businessCompanyInn).append('\n')
                    append('\n')
                    work.forEach { append(fmt.format(java.util.Date(it.createdAtMillis))).append("\n").append(it.pickupAddress).append(" → ").append(it.dropoffAddress).append("\n").append(it.driverName).append(" • ").append(it.totalPriceSom).append(" сом\n\n") }
                    append(t("Итого: ${work.size} поездок, ${work.sumOf { it.totalPriceSom }} сом", "Жалпы: ${work.size} сапар, ${work.sumOf { it.totalPriceSom }} сом"))
                }
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/csv"
                    putExtra(Intent.EXTRA_SUBJECT, "KG Taxi: " + monthTitle)
                    putExtra(Intent.EXTRA_TEXT, body)
                    state.profile.companyEmail.takeIf { it.contains("@") && it != "receipts@company.kg" }?.let { putExtra(Intent.EXTRA_EMAIL, arrayOf(it)) }
                    runCatching {
                        val dir = java.io.File(context.cacheDir, "exports").apply { mkdirs() }
                        val file = java.io.File(dir, "kgtaxi-work-trips-${java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).format(java.util.Date(monthStart))}.csv")
                        file.writeText(table)
                        putExtra(Intent.EXTRA_STREAM, androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file))
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }
                context.startActivity(Intent.createChooser(send, t("Отчёт за месяц", "Айлык отчёт")))
            },
            enabled = work.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().testTag("business_report")
        ) { Text(if (work.isEmpty()) t("Рабочих поездок за этот месяц нет", "Бул айда жумуш сапарлары жок") else t("Отправить отчёт с таблицей", "Таблица менен отчётту жөнөтүү")) }
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().testTag("business_account_card")) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("Бизнес-аккаунт", "Бизнес-аккаунт"), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    val (label, color) = when (br?.status) {
                        "approved" -> t("Одобрен", "Бекитилди") to KgTurquoiseDark
                        "pending" -> t("На проверке", "Текшерүүдө") to Color(0xFF8A4B00)
                        "rejected" -> t("Отклонён", "Четке кагылды") to Color(0xFFC62828)
                        else -> "" to Color.Unspecified
                    }
                    if (label.isNotEmpty()) Text(label, color = color, style = MaterialTheme.typography.labelLarge)
                }
                Text(
                    when (br?.status) {
                        "approved" -> t("Компания «${br.company}» подтверждена. Счёт за рабочие поездки выставляем в конце месяца.", "«${br.company}» компаниясы бекитилди. Жумуш сапарлары үчүн эсеп айдын аягында чыгарылат.")
                        "pending" -> t("Заявка от «${br.company}» принята. Мы проверим её и ответим.", "«${br.company}» арызы кабыл алынды. Текшерип, жооп беребиз.")
                        "rejected" -> t("Заявку не одобрили. Проверьте данные и подайте снова.", "Арыз бекитилген жок. Маалыматты текшерип, кайра бериңиз.")
                        else -> t("Один счёт в конце месяца вместо чеков за каждую поездку.", "Ар бир сапар үчүн чектин ордуна айдын аягында бир эсеп.")
                    },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (br == null || br.status == "rejected") {
                    val isGuest = !state.isSignedIn || (com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.isAnonymous == true && com.example.ui.components.normalizeKgPhone(state.profile.phone) == null)
                    if (isGuest) {
                        Button(
                            onClick = onSignInWithGoogle,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("business_create_account")
                        ) { Text(t("Создать аккаунт", "Аккаунт түзүү")) }
                    }
                    OutlinedButton(
                        onClick = { if (!isGuest) requestOpen = true else onSignInWithGoogle() },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("business_apply")
                    ) { Text(t("Создать бизнес-аккаунт", "Бизнес-аккаунт түзүү")) }
                }
            }
        }
    }
    if (requestOpen) BusinessRequestDialog(state.profile.phone, state.profile.companyEmail, onClose = { requestOpen = false }) { c, i, n, p, m -> viewModel.submitBusinessRequest(c, i, n, p); if (m.isNotBlank()) viewModel.updateProfile { it.copy(companyEmail = m) }; requestOpen = false }
}
