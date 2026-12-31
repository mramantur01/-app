package com.example.ui

import com.example.util.lastKnownPlace
import com.example.util.SoundKind
import com.example.data.model.rateAt
import com.example.i18n.t
import com.example.util.DriverWorkPrefs
import com.example.util.VoiceAnnouncer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.FeatureFlags
import com.example.data.firebase.AiRouteAssistant
import com.example.data.firebase.AiStreamEvent
import com.example.data.firebase.FirestoreSyncRepository
import com.example.data.firebase.RideRepository
import com.example.data.firebase.RideStatus
import com.example.util.formatDeparture
import com.example.data.firebase.SharedRide
import com.example.data.local.AppPreferencesStore
import com.example.data.local.KgTaxiDao
import com.example.data.local.LocalFamilyMemberEntity
import com.example.data.local.LocalMaintenanceEntity
import com.example.data.local.LocalProfileEntity
import com.example.data.local.LocalSavedPlaceEntity
import com.example.data.local.LocalTripEntity
import com.example.data.local.SavedProfile
import com.example.data.local.isOwnName
import com.example.data.local.withoutMadeUpValues
import com.example.data.model.*
import com.example.i18n.AppLanguage
import com.example.util.EmergencyHelper
import com.example.util.KgWeatherAndPassesClient
import com.example.util.KyrgyzstanRoutingClient
import com.example.util.AppKind
import com.example.util.openDriverApp
import com.example.util.LocationAndVoiceHelper
import com.example.util.OwnerPayoutGatewayClient
import com.example.util.SoundCue
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.uuid.Uuid
import com.example.util.watchOnline
import com.example.util.upTimeMillis
import com.example.util.shareFile
import com.example.util.say
import com.example.util.openPage
import com.example.util.nowMillis
import com.example.util.momentOf
import com.example.util.millisOf
import com.example.util.isOnScreen
import com.example.util.isOnline
import com.example.util.formatDate
import com.example.util.PhoneJobs
import com.example.data.db.keyValues
import com.example.data.db.PhoneContext
import com.example.data.db.Cloud

class KgTaxiViewModel(
    private val appContext: PhoneContext,
    private val phoneJobs: PhoneJobs,
    private val dao: KgTaxiDao,
    private val firestoreSync: FirestoreSyncRepository,
    private val aiAssistant: AiRouteAssistant,
    private val prefsStore: AppPreferencesStore,
    private val rides: RideRepository
) : ViewModel() {
    // Before init: it is needed there at once.
    private val savedProfile = SavedProfile(dao::getProfileOnce, dao::upsertProfile)

    private val _uiState = MutableStateFlow(KgTaxiUiState())
    val uiState: StateFlow<KgTaxiUiState> = _uiState.asStateFlow()

    private var rideSimulationJob: Job? = null

    // Real rides (Firestore). Null when the current ride is a local demo ride.
    private var passengerRideId: String? = null
    /** The order the server has not answered about yet. */
    private var sendingRideId: String? = null
    private var passengerRideJob: Job? = null
    private var driverRideId: String? = null
    private val driverSteps = com.example.util.DriverSteps(viewModelScope)
    private var driverOpenRidesJob: Job? = null
    private var driverLocationJob: Job? = null
    private var driverRideWatchJob: Job? = null
    private var dispatcherFeedJob: Job? = null
    private var passengerChatJob: Job? = null
    private var driverChatJob: Job? = null
    private var driverHistoryJob: Job? = null
    private var roleTariffsJob: Job? = null
    private var passengerPreordersJob: Job? = null
    private val registrationRepo by lazy { com.example.data.firebase.RegistrationRepository(appContext) }
    private val ownerRepo by lazy { com.example.data.firebase.OwnerRepository(appContext) }
    private val ownerJobs = mutableListOf<Job>()
    private var configJob: Job? = null
    private var applicationWatchJob: Job? = null
    private val configRepo by lazy { com.example.data.firebase.AppConfigRepository(appContext) }
    private val supportRepo by lazy { com.example.data.firebase.SupportRepository(appContext) }
    private val referralRepo by lazy { com.example.data.firebase.ReferralRepository(appContext) }

    /** My invite code for "Пригласи друга". */
    fun myInviteCode(): String? = referralRepo.myCode()
    private val deletionRepo by lazy { com.example.data.firebase.AccountDeletionRepository(appContext) }
    private val appWatcher by lazy { com.example.data.firebase.DriverApplicationWatcher(appContext) }
    private val docPrefs by lazy { appContext.keyValues("driver_docs") }
    private var driverPreordersJob: Job? = null
    private var driverBookingsJob: Job? = null
    private var verifiedDriverCar: String = ""
    private var verifiedDriverPlate: String = ""
    private var verifiedDriverPayPhone: String = ""
    /** The number passengers dial: the payment number, else the phone from the driver's profile. */
    private fun driverPhoneForOrders(): String = verifiedDriverPayPhone.ifBlank { _uiState.value.profile.phone }
    private var driverWaitingTimerJob: Job? = null
    private var routeFetchJob: Job? = null
    private var addressSearchJob: Job? = null
    private var cloudObserverJobs: MutableList<Job> = mutableListOf()

    private var stopWatchingNetwork: () -> Unit = {}

    init {
        themePrefs().getString("theme_mode", null)?.let { saved ->
            runCatching { AppThemeMode.valueOf(saved) }.getOrNull()?.let { m -> _uiState.update { it.copy(themeMode = m) } }
        }
        // A trip has ended while the account ran out: leave the line now.
        viewModelScope.launch {
            _uiState.map { it.driverOnline && it.driverAcceptedOrder == null && it.appConfig.prepaid }.distinctUntilChanged().collect { free ->
                if (free && AppKind.isDriver) recomputeDriverBalance()
            }
        }
        _uiState.update { it.copy(passengerPeople = com.example.util.PassengerPeople.load(appContext)) }
        phoneJobs.ensureChannels()
        // Background notifications need to know about the sound button; the first value is only the default.
        viewModelScope.launch {
            _uiState.map { it.soundEnabled }.distinctUntilChanged().drop(1).collect { phoneJobs.setSoundOn(it) }
        }
        DriverWorkPrefs.closeStaleShift(appContext)
        seedAndObserveLocalDatabase()
        observePreferences()
        loadDriverDocs()
        checkForUpdate()
        startDriverNavigationLoop()
        startDriverPresenceLoop()
        keepPassengerOrderAlive()
        phoneJobs.scheduleUpdateCheck()
        generateNearbyDrivers(_uiState.value.selectedCity)
        generateDriverIncomingOrders(_uiState.value.selectedCity)
        _uiState.update { it.copy(offlineMode = !appContext.isOnline()) }
        watchNetwork()
        refreshLiveRoadRoute()
        refreshCityWeatherAndPasses()
    }

    private fun watchNetwork() {
        stopWatchingNetwork = appContext.watchOnline { online -> setOffline(!online) }
    }

    private fun setOffline(offline: Boolean) {
        viewModelScope.launch {
            if (_uiState.value.offlineMode == offline) return@launch
            _uiState.update { it.copy(offlineMode = offline) }
            if (!offline) {
                refreshLiveRoadRoute()
                refreshCityWeatherAndPasses()
            }
        }
    }

    private fun observePreferences() {
        viewModelScope.launch {
            prefsStore.prefsFlow.collect { snap ->
                _uiState.update {
                    it.copy(
                        showOnboarding = !snap.onboardingSeen,
                        prefsLoaded = true,
                        walletBalanceSom = snap.walletBalanceSom,
                        referralClaimed = snap.referralClaimed,
                        displayCurrency = DisplayCurrency.fromCode(snap.displayCurrencyCode),
                        businessCompanyInn = snap.businessCompanyInn,
                        favoriteDrivers = snap.favoriteDrivers,
                        blockedDrivers = snap.blockedDrivers,
                        ownerBankConfig = snap.ownerBankConfig,
                        ownerPendingBalanceSom = snap.ownerPendingBalanceSom,
                        ownerTotalSettledSom = snap.ownerTotalSettledSom
                    )
                }
            }
        }
    }

    private fun seedAndObserveLocalDatabase() {
        viewModelScope.launch {
            savedProfile.change { it }
            // Older versions seeded made-up data on first launch (a fake family member would even
            // receive SOS text messages). Remove those demo rows if they are still on the phone.
            listOf("home_1", "work_1", "fav_1").forEach { dao.deleteSavedPlace(it) }
            dao.deleteFamilyMember("fam_demo")
            dao.deleteMaintenance("maint_1")
            dao.deleteTrip("trip_seed_1")
        }

        viewModelScope.launch {
            dao.observeProfile().filterNotNull().collect { stored ->
                val profile = stored.withoutMadeUpValues()
                val city = KgGeoCatalog.cityByName(profile.preferredCity)
                _uiState.update { state ->
                    state.copy(
                        profile = profile,
                        language = AppLanguage.fromCode(profile.language),
                        darkTheme = profile.darkTheme,
                        // The saved choice decides the theme after a restart ("Авто" stays as chosen in this session).
                        themeMode = state.themeMode,
                        soundEnabled = profile.soundEnabled,
                        selectedCity = if (!cityFromGps && state.selectedCity.name != city.name) city else state.selectedCity
                    )
                }
            }
        }
        viewModelScope.launch {
            dao.observeTrips().collect { list ->
                _uiState.update { it.copy(trips = list) }
            }
        }
        viewModelScope.launch {
            dao.observeSavedPlaces().collect { list ->
                _uiState.update { it.copy(savedPlaces = list) }
            }
        }
        viewModelScope.launch {
            dao.observeFamilyMembers().collect { list ->
                _uiState.update { it.copy(familyMembers = list) }
            }
        }
        viewModelScope.launch {
            dao.observeMaintenance().collect { list ->
                _uiState.update { it.copy(maintenanceLogs = list) }
            }
        }
    }

    /** The database's own error inside [e], or null when it was something else. */
    private fun databaseError(e: Throwable): Throwable? =
        generateSequence(e) { it.cause }.firstOrNull { Cloud.database().errorOf(it) != null }

    // --- GOOGLE AUTH & REALTIME FIRESTORE SYNC ---

    /** Sends the order or the food basket that waited for the account. */
    fun sendWaitingOrder() {
        pendingFood?.let { food ->
            pendingFood = null
            viewModelScope.launch {
                delay(2500)
                food()
            }
        }
        if (pendingRide) {
            pendingRide = false
            val price = pendingRidePrice
            viewModelScope.launch {
                delay(2500) // let the profile and the pickup point load
                requestRealRide(price)
            }
        }
    }

    /**
     * A sign-in window closed. [guest]: the account by phone number only that was here before it, null if there was none.
     * When Google, Apple or an e-mail was added to it, the account is the same: nothing is loaded again, so what a new
     * sign-in would do is done here.
     */
    fun afterSignIn(guest: String?) {
        val accounts = com.example.data.db.Cloud.accounts
        if (guest == null || accounts.uid != guest || accounts.isAnonymous) return
        // They have told their name and number already: "Кто вы?" is not opened at every start.
        themePrefs().edit().putString("by_phone_uid", guest).apply()
        _uiState.update {
            it.copy(
                registrationOpen = it.registrationOpen && com.example.ui.components.normalizeKgPhone(it.profile.phone) == null,
                statusBanner = t("Готово. Поездки и чеки теперь не потеряются.", "Даяр. Сапарлар жана чектер эми жоголбойт.")
            )
        }
        accounts.email?.takeIf { it.isNotBlank() }?.let { mail -> updateProfile { it.copy(email = mail) } }
        sendWaitingOrder()
    }

    fun onUserSignedIn(uid: String, displayName: String?, email: String?, phoneNumber: String? = null) {
        if (_uiState.value.signedInUid == uid && cloudObserverJobs.isNotEmpty()) return
        stopCloudObservers()
        runCatching { phoneJobs.crashReportsFor(uid) }

        // Signed out and in again with another account: maybe another person, so nothing of the one before goes to it.
        val before = themePrefs().getString("profile_owner", null)
        val another = _uiState.value.signedInUid == null && before != null && before != uid
        val ready = viewModelScope.launch {
            savedProfile.signedIn(uid, another)
            if (another) { dao.forgetTrips(); dao.forgetSavedPlaces(); dao.forgetFamily(); dao.forgetMaintenance() }
            // Only now: if the phone goes off in between, the next start clears everything again.
            themePrefs().edit().putString("profile_owner", uid).apply()
        }
        _uiState.update {
            // Straight from one account to another: somebody here by phone number only opened a Google or an e-mail they had before.
            val moved = !AppKind.isDriver && it.signedInUid != null && it.signedInUid != uid
            it.copy(
                isSignedIn = true, signedInUid = uid,
                statusBanner = if (moved) t("Открыт ваш прежний аккаунт. Поездки, сделанные только по номеру, в нём не видны.", "Мурунку аккаунтуңуз ачылды. Номер менен гана жасалган сапарлар анда көрүнбөйт.")
                else t("Вы вошли в аккаунт", "Аккаунтка кирдиңиз")
            )
        }
        refreshAllowedRoles()
        syncPushToken()
        if (!AppKind.isDriver) {
            startPassengerPreorders()
            watchNearbyCars(_uiState.value.selectedCity.name)
        }
        refreshRegistration()
        startAppConfig()
        watchDriverApplication()
        viewModelScope.launch { referralRepo.ensureMyCode() }
        sendWaitingOrder()

        viewModelScope.launch {
            // From the saved profile: the screen state may still be the empty default at startup,
            // and writing it back would wipe the phone and saved addresses.
            ready.join()
            savedProfile.change { current ->
                val keepName = current.displayName.takeIf(::isOwnName)
                current.copy(
                    displayName = keepName ?: displayName?.takeIf { it.isNotBlank() } ?: current.displayName,
                    email = email ?: current.email,
                    phone = phoneNumber?.takeIf { it.isNotBlank() } ?: current.phone
                )
            }
            sendProfile()
        }

        // Attach scoped Firestore realtime snapshot listeners with two-tier CancellationException unwrapping
        cloudObserverJobs += viewModelScope.launch {
            ready.join()
            firestoreSync.observeProfile(uid)
                .catch { error ->
                    val fsErr = databaseError(error)
                    if (fsErr == null && error is CancellationException) throw error
                }
                .collect { remote ->
                    if (remote != null) {
                        // Changed here while the database could not be asked: send it now.
                        if (savedProfile.fromDatabase(uid, remote)) sendProfile()
                    }
                }
        }

        cloudObserverJobs += viewModelScope.launch {
            ready.join()
            firestoreSync.observeTrips(uid)
                .catch { error ->
                    val fsErr = databaseError(error)
                    if (fsErr == null && error is CancellationException) throw error
                    println("KgTaxiVM: trips sync error: ${(fsErr ?: error).message}")
                }
                .collect { remoteTrips ->
                    if (remoteTrips.isNotEmpty()) {
                        dao.upsertTrips(
                            remoteTrips.map { t ->
                                LocalTripEntity(
                                    id = t.id.ifBlank { Uuid.random().toString() },
                                    serviceType = t.serviceType,
                                    tariffName = t.tariffName,
                                    city = t.city,
                                    pickupAddress = t.pickupAddress,
                                    dropoffAddress = t.dropoffAddress,
                                    distanceKm = t.distanceKm,
                                    durationMin = t.durationMin.toInt(),
                                    totalPriceSom = t.totalPriceSom.toInt(),
                                    paymentMethod = t.paymentMethod,
                                    status = t.status,
                                    driverName = t.driverName,
                                    driverCar = t.driverCar,
                                    safetyPin = t.safetyPin,
                                    rating = t.rating.toInt(),
                                    tipSom = t.tipSom.toInt(),
                                    businessTrip = t.businessTrip,
                                    lostItemNote = t.lostItemNote,
                                    createdAtMillis = t.createdAtMillis ?: nowMillis()
                                )
                            }
                        )
                    }
                }
        }

        cloudObserverJobs += viewModelScope.launch {
            ready.join()
            firestoreSync.observeSavedPlaces(uid)
                .catch { error ->
                    val fsErr = databaseError(error)
                    if (fsErr == null && error is CancellationException) throw error
                }
                .collect { list ->
                    if (list.isNotEmpty()) {
                        dao.upsertSavedPlaces(
                            list.map { p ->
                                LocalSavedPlaceEntity(p.id, p.label, p.address, p.city, p.lat, p.lng, p.category, p.rating)
                            }
                        )
                    }
                }
        }

        cloudObserverJobs += viewModelScope.launch {
            ready.join()
            firestoreSync.observeFamilyMembers(uid)
                .catch { error ->
                    val fsErr = databaseError(error)
                    if (fsErr == null && error is CancellationException) throw error
                }
                .collect { list ->
                    if (list.isNotEmpty()) {
                        dao.upsertFamilyMembers(
                            list.map { m ->
                                LocalFamilyMemberEntity(m.id, m.name, m.relation, m.phone, m.monthlyLimitSom.toInt(), m.teenControlEnabled)
                            }
                        )
                    }
                }
        }

        cloudObserverJobs += viewModelScope.launch {
            ready.join()
            firestoreSync.observeMaintenanceLogs(uid)
                .catch { error ->
                    val fsErr = databaseError(error)
                    if (fsErr == null && error is CancellationException) throw error
                }
                .collect { list ->
                    if (list.isNotEmpty()) {
                        dao.upsertMaintenanceAll(
                            list.map { m ->
                                LocalMaintenanceEntity(
                                    m.id, m.vehicleName, m.serviceTitle,
                                    m.dueMileageKm.toInt(), m.currentMileageKm.toInt(),
                                    m.fuelLitersPer100Km, m.completed
                                )
                            }
                        )
                    }
                }
        }
    }

    fun stopCloudObservers() {
        cloudObserverJobs.forEach { it.cancel() }
        cloudObserverJobs.clear()
    }

    /** On a new phone what the database keeps comes first, see [SavedProfile]. */
    private suspend fun sendProfile() {
        val uid = _uiState.value.signedInUid ?: return
        savedProfile.send(uid, { firestoreSync.loadProfile(uid) }) { firestoreSync.syncProfile(it) }
    }

    fun onUserSignedOut() {
        viewModelScope.launch { savedProfile.signedOut() }
        // Signing out ends the shift: otherwise "Вы на линии" would stay with no orders behind it.
        if (_uiState.value.driverOnline) toggleDriverOnline()
        stopOwnerFeeds()
        configJob?.cancel(); configJob = null
        taxJob?.cancel(); taxJob = null
        parkJob?.cancel(); parkJob = null
        parkMirrorJob?.cancel(); parkMirrorJob = null
        driverParkPeriods = emptyList()
        newsJob?.cancel(); newsJob = null
        _uiState.update { it.copy(announcements = emptyList()) }
        applicationWatchJob?.cancel(); applicationWatchJob = null
        roleTariffsJob?.cancel(); roleTariffsJob = null
        _uiState.update { it.copy(passengerRides = emptyList(), supportTickets = emptyList(), accountDeleting = false) }
        rolesLoaded = false
        _uiState.update { it.copy(registration = null, registrationOpen = false, isAdmin = false, driverAllowedTariffs = emptySet(), driverAccountNo = "") }
        passengerPreordersJob?.cancel()
        passengerPreordersJob = null
        driverPreordersJob?.cancel()
        driverPreordersJob = null
        driverBookingsJob?.cancel()
        driverBookingsJob = null
        phoneJobs.stopBookings()
        _uiState.update { it.copy(passengerPreorders = emptyList(), driverOpenPreorders = emptyList(), driverBookedPreorders = emptyList()) }
        stopDispatcherFeed()
        stopDriverOrderFeed()
        stopCloudObservers()
        _uiState.update {
            it.copy(
                isSignedIn = false,
                signedInUid = null,
                role = AppRole.PASSENGER,
                allowedRoles = setOf(AppRole.PASSENGER),
                driverPagesKnown = false,
                // On start Firebase has not restored the session yet: say nothing unless the user really was signed in.
                statusBanner = if (it.isSignedIn) t("Вы вышли из аккаунта. Локальные данные сохранены.", "Аккаунттан чыктыңыз. Телефондогу маалымат сакталды.") else it.statusBanner
            )
        }
    }

    /** Roles not loaded yet after sign-in: a tap on "Водитель" waits for them instead of opening registration. */
    private var rolesLoaded = false
    private var pendingRole: AppRole? = null

    /** Driver app: dates the owner set win over the ones typed on the phone; then the usual daily reminder. */
    private fun applyOwnerDocDates(insuranceUntil: String, inspectionUntil: String) {
        if (!AppKind.isDriver) return
        val osago = com.example.ui.screens.parseRuDate(insuranceUntil)
        val insp = com.example.ui.screens.parseRuDate(inspectionUntil)
        if (osago == null && insp == null) return
        osago?.let { docPrefs.edit().putLong("osago", it).apply() }
        insp?.let { docPrefs.edit().putLong("inspection", it).apply() }
        loadDriverDocs()
    }

    /** Tariffs the owner opens later reach the driver without restarting the app. */
    private fun watchRoleTariffs() {
        roleTariffsJob?.cancel()
        roleTariffsJob = viewModelScope.launch {
            firestoreSync.observeRoleTariffs().collect { tariffs ->
                if (tariffs.isEmpty()) return@collect
                _uiState.update {
                    it.copy(
                        driverAllowedTariffs = tariffs.toSet(),
                        isCourier = "courier" in tariffs,
                        driverEnabledTariffs = DriverWorkPrefs.enabledTariffs(appContext, tariffs.toSet())
                    )
                }
            }
        }
    }

    private fun refreshAllowedRoles() {
        viewModelScope.launch {
            val info = firestoreSync.fetchRoleInfo()
            verifiedDriverCar = info.car
            verifiedDriverPlate = info.plate
            verifiedDriverPayPhone = info.payPhone
            _uiState.update {
                it.copy(
                    driverCar = info.car,
                    driverPlate = info.plate,
                    isAdmin = info.role == "admin",
                    driverAllowedTariffs = info.tariffs.toSet(),
                    driverDocWarning = if (info.role == "driver") com.example.util.DocExpiry.warning(info.insuranceUntil, info.inspectionUntil, info.taxiLicenseUntil) else null,
                    isCourier = "courier" in info.tariffs,
                    driverEnabledTariffs = DriverWorkPrefs.enabledTariffs(appContext, if (info.tariffs.isNotEmpty()) info.tariffs.toSet() else it.driverEnabledTariffs)
                )
            }
            if (info.role == "admin") startOwnerFeeds() else stopOwnerFeeds()
            if (info.role == "driver") applyOwnerDocDates(info.insuranceUntil, info.inspectionUntil)
            if (AppKind.isDriver && info.role == "driver") watchRoleTariffs()
            if (AppKind.isDriver && (info.role == "driver" || info.role == "admin")) {
                startDriverHistory()
                startDriverPreorders(_uiState.value.selectedCity.name)
            } else stopDriverHistory()
            // Matches firestore.rules: only "driver" may take orders; dispatchers see the panel.
            val allowed = when (info.role) {
                "driver" -> setOf(AppRole.PASSENGER, AppRole.DRIVER)
                "admin" -> setOf(AppRole.PASSENGER, AppRole.DRIVER, AppRole.DISPATCHER)
                "dispatcher" -> setOf(AppRole.PASSENGER, AppRole.DISPATCHER)
                else -> setOf(AppRole.PASSENGER)
            }
            _uiState.update {
                it.copy(
                    allowedRoles = allowed,
                    driverPagesKnown = it.driverPagesKnown || AppRole.DRIVER !in allowed,
                    registrationOpen = it.registrationOpen && !(AppKind.isDriver && AppRole.DRIVER in allowed && it.registration?.type == null && !it.registrationStartAsDriver),
                    role = when {
                        AppKind.isDriver && AppRole.DRIVER in allowed -> AppRole.DRIVER
                        it.role in allowed -> it.role
                        else -> AppRole.PASSENGER
                    }
                )
            }
            rolesLoaded = true
            pendingRole?.let { p -> pendingRole = null; setRole(p) }
        }
    }

    /** Tells the server this phone's push token, city and whether the driver is on the line. */
    private fun syncPushToken() {
        if (!_uiState.value.isSignedIn) return
        val s = _uiState.value
        viewModelScope.launch {
            phoneJobs.updatePushToken(
                city = s.selectedCity.name,
                driverOnline = AppKind.isDriver && s.driverOnline && AppRole.DRIVER in s.allowedRoles
            )
        }
    }

    // --- DRIVER HISTORY & REAL EARNINGS ---

    private fun startDriverHistory() {
        driverHistoryJob?.cancel()
        driverHistoryJob = viewModelScope.launch {
            // The same depth as the owner panel: the account is the sum of every order.
            rides.observeMyRides(asDriver = true, limit = 10000).collect { list ->
                restoreDriverActiveRide(list)
                driverHistoryCache = list
                driverHistoryLoaded = true
                recomputeDriverBalance()
                fun net(r: SharedRide) = OwnerPayoutGatewayClient.calculateOrderSplit(r.priceSom, _uiState.value.commissionAt(r.createdAtMillis)).driverNetSom
                val done = list.filter { it.status == RideStatus.COMPLETED }
                val now = momentOf(nowMillis())
                fun dayStart(daysAgo: Int): Long = millisOf(now.year, now.month, now.day - daysAgo)
                val todayStart = dayStart(0)
                val today = done.filter { it.createdAtMillis >= todayStart }
                val dayNames = listOf("Вс", "Пн", "Вт", "Ср", "Чт", "Пт", "Сб")
                val week = (6 downTo 0).map { ago ->
                    val from = dayStart(ago)
                    val to = from + 24 * 60 * 60 * 1000L
                    dayNames[momentOf(from).weekDay - 1] to
                        done.filter { it.createdAtMillis in from until to }.sumOf { net(it) }
                }
                val rated = list.mapNotNull { it.driverRating }
                phoneJobs.remindOf(
                    list.filter { r -> r.status == RideStatus.BOOKED && r.scheduledAtMillis != null }.map { r ->
                        com.example.util.BookedTrip(r.id, r.scheduledAtMillis!!, "${r.pickupAddress} → ${r.dropoffAddress}")
                    }
                )
                // Every booked passenger of one trip sees how many seats of the car are taken.
                syncCarSeats(list.filter { r -> r.status == RideStatus.BOOKED })
                _uiState.update {
                    it.copy(
                        driverRatingAvg = if (rated.isEmpty()) null else rated.average(),
                        driverHistory = list,
                        driverPagesKnown = true,
                        driverBookedPreorders = list.filter { r -> r.status == RideStatus.BOOKED }
                            .sortedBy { r -> r.scheduledAtMillis ?: 0L },
                        driverTodayEarningsSom = today.sumOf { r -> net(r) },
                        driverQuestTripsDone = today.size,
                        driverWeeklyEarnings = week
                    )
                }
            }
        }
    }

    private fun stopDriverHistory() {
        driverHistoryJob?.cancel()
        driverHistoryJob = null
        driverHistoryLoaded = false
        driverPreordersJob?.cancel()
        driverPreordersJob = null
        driverBookingsJob?.cancel()
        driverBookingsJob = null
        phoneJobs.stopBookings()
        _uiState.update { it.copy(driverHistory = emptyList(), driverOpenPreorders = emptyList(), driverBookedPreorders = emptyList()) }
    }

    /** After the app restarts mid-trip, bring the driver's current order back on the screen. */
    private fun restoreDriverActiveRide(list: List<SharedRide>) {
        if (driverRideId != null || _uiState.value.driverAcceptedOrder != null) return
        val active = list.firstOrNull { it.status in setOf(RideStatus.ASSIGNED, RideStatus.ARRIVED, RideStatus.IN_PROGRESS) } ?: return
        // A run with several passengers is driven from «Мой рейс», not as one order.
        if (com.example.data.model.SharedTrip.running(list)?.let { com.example.data.model.SharedTrip.sameTrip(it, active) } == true) {
            shareTripLocation()
            return
        }
        driverRideId = active.id
        if (!_uiState.value.driverOnline) toggleDriverOnline()
        applyAcceptedDriverOrder(active.toDriverOrder(_uiState.value.pickupPoint))
        val stage = when (active.status) {
            RideStatus.ARRIVED -> DriverOrderStage.WAITING_AT_PICKUP
            RideStatus.IN_PROGRESS -> DriverOrderStage.IN_TRIP
            else -> DriverOrderStage.EN_ROUTE_TO_PICKUP
        }
        val fromDispatcher = active.assignedByDispatcher && active.status == RideStatus.ASSIGNED
        if (fromDispatcher) {
            if (DriverWorkPrefs.orderVibration(appContext)) phoneJobs.vibrateNewOrder()
            phoneJobs.postNotification(t("Диспетчер назначил вам заказ", "Диспетчер сизге буйрутма берди"), "${active.pickupAddress} → ${active.dropoffAddress}")
            if (voiceOn()) VoiceAnnouncer.speak(appContext, "Диспетчер назначил вам заказ")
        }
        val banner = if (fromDispatcher) t("Диспетчер назначил вам заказ", "Диспетчер сизге буйрутма берди")
        // The list may show the order before the answer to the driver's own tap comes: nothing was restored then.
        else if ("accept" in com.example.util.Busy) _uiState.value.statusBanner
        else t("Текущий заказ восстановлен", "Учурдагы буйрутма калыбына келтирилди")
        _uiState.update { it.copy(driverOrderStage = stage, statusBanner = banner) }
        startDriverLocationSharing(active.id)
        watchDriverRide(active.id)
        startDriverChat(active.id)
    }

    // --- INTERCITY PRE-ORDERS ---

    private val MAX_OPEN_PREORDERS = 1
    private val ORDER_ON_ITS_WAY_MS = 2 * 60_000L
    private val MAX_OTHER_PREORDERS = 3

    private var ordersJob: kotlinx.coroutines.Job? = null

    /** Looks for news every minute while the app runs, and every 15 minutes when it is closed. */
    private fun startNews() {
        if (!FeatureFlags.REAL_RIDES) return
        phoneJobs.scheduleNews()
        ordersJob?.cancel()
        ordersJob = viewModelScope.launch {
            while (true) {
                runCatching { phoneJobs.checkNews() }
                kotlinx.coroutines.delay(60_000L)
            }
        }
    }

    /** Passenger: watches own pre-orders; when the driver starts one, it opens like a normal trip. */
    private fun startPassengerPreorders() {
        startNews()
        if (!FeatureFlags.REAL_RIDES) return
        passengerPreordersJob?.cancel()
        passengerPreordersJob = viewModelScope.launch {
            var known = emptyMap<String, String>()
            rides.observeMyRides(asDriver = false, limit = 100).collect { everything ->
                // Orders made for callers are not the dispatcher's own trips.
                val (byPhone, list) = everything.partition { it.comment?.startsWith(PHONE_MARK) == true }
                _uiState.update { it.copy(passengerRides = list, phoneOrders = byPhone) }
                val pre = list.filter { it.scheduledAtMillis != null }
                pre.forEach { r ->
                    if (known[r.id] == RideStatus.SEARCHING && r.status == RideStatus.BOOKED) {
                        val text = "${r.driverName ?: "Водитель"} • ${r.driverCar.orEmpty()} ${r.driverPlate.orEmpty()}".trim()
                        phoneJobs.playCue(SoundCue.DRIVER_ASSIGNED, _uiState.value.soundEnabled)
                        phoneJobs.tellRideNews(r)
                        _uiState.update { it.copy(statusBanner = t("Водитель взял ваш предзаказ: $text", "Айдоочу алдын ала буйрутмаңызды алды: $text")) }
                    }
                }
                known = pre.associate { it.id to it.status }
                val waiting = pre.filter { it.status == RideStatus.SEARCHING || it.status == RideStatus.BOOKED }
                    .sortedBy { it.scheduledAtMillis ?: 0L }
                _uiState.update { it.copy(passengerPreorders = waiting) }
                phoneJobs.remindOf(
                    waiting.filter { r -> r.scheduledAtMillis != null }.map { r ->
                        com.example.util.BookedTrip(
                            r.id, r.scheduledAtMillis!!, "${r.pickupAddress} → ${r.dropoffAddress}",
                            driverFound = r.status == RideStatus.BOOKED
                        )
                    },
                    passenger = true
                )
                phoneJobs.remindOfLate(
                    waiting.filter { r -> r.scheduledAtMillis != null }.map { r ->
                        com.example.util.BookedTrip(
                            r.id, r.scheduledAtMillis!!, "${r.city} → ${r.dropoffAddress}",
                            driverFound = r.status == RideStatus.BOOKED
                        )
                    }
                )
                // Bring back an unfinished order after the app restarts (or a pre-order the driver started).
                val started = list.firstOrNull {
                    it.status in setOf(RideStatus.ASSIGNED, RideStatus.ARRIVED, RideStatus.IN_PROGRESS) ||
                        (it.status == RideStatus.SEARCHING && it.scheduledAtMillis == null)
                }
                if (started != null && _uiState.value.activeRide == null && passengerRideId == null) {
                    attachPassengerRide(started)
                }
            }
        }
    }

    /** The way of a running order on the map: when the app was opened again, and when the destination changed. */
    private fun showWayOf(ride: ActiveRideState) {
        if (ride.serviceType == ServiceType.FOOD) return
        _uiState.update {
            it.copy(pickupPoint = ride.pickupPoint, pickupAddress = ride.pickupAddress, dropoffPoint = ride.dropoffPoint, dropoffAddress = ride.dropoffAddress)
        }
        refreshLiveRoadRoute()
    }

    private fun attachPassengerRide(shared: SharedRide) {
        val pickup = GeoPoint(shared.pickupLat, shared.pickupLng)
        val dropoff = GeoPoint(shared.dropoffLat, shared.dropoffLng)
        val km = KgGeoCatalog.haversineKm(pickup, dropoff)
        val ride = ActiveRideState(
            tripId = shared.id,
            serviceType = when (shared.serviceType) { "INTERCITY" -> ServiceType.INTERCITY; "FOOD" -> ServiceType.FOOD; else -> ServiceType.TAXI },
            tariffName = shared.tariffName ?: when (shared.serviceType) { "INTERCITY" -> "Межгород"; "FOOD" -> "Доставка"; else -> "Такси" },
            city = shared.city,
            pickupAddress = shared.pickupAddress,
            dropoffAddress = shared.dropoffAddress,
            pickupPoint = pickup,
            dropoffPoint = dropoff,
            distanceKm = (km * 10).roundToInt() / 10.0,
            durationMin = max(3, (km / 0.45).roundToInt()),
            totalPriceSom = shared.priceSom,
            paymentMethod = PaymentMethod.CASH,
            status = TripStatus.SEARCHING,
            driverName = shared.driverName ?: when {
                shared.serviceType == "FOOD" -> "Ищем курьера…"
                shared.status == RideStatus.SEARCHING -> "Ищем водителя…"
                else -> "Водитель"
            },
            driverCar = shared.driverCar.orEmpty(),
            driverRating = shared.driverRatingAvg ?: 0.0,
            driverEtaMin = 0,
            safetyPin = shared.comment?.substringAfterLast("PIN ", "")?.take(4).orEmpty(),
            progress = 0f,
            scheduledLabel = shared.scheduledAtMillis?.let { formatDeparture(it) }
        )
        passengerRideId = shared.id
        _uiState.update { it.copy(activeRide = ride, driverChatMessages = emptyList()) }
        showWayOf(ride)
        startPassengerChat(shared.id)
        observePassengerRide(shared.id)
    }

    suspend fun searchPlacesForPhoneOrder(query: String, cityName: String): List<com.example.data.model.KgPlace> =
        com.example.util.KyrgyzstanRoutingClient.searchKyrgyzstanAddresses(query, cityName, false, KgGeoCatalog.cityByName(cityName).center)

    /** A dispatcher takes an order by phone: drivers see it like any other, with the caller's number. */
    fun createPhoneOrder(
        clientName: String, clientPhone: String, cityName: String,
        from: com.example.data.model.KgPlace, to: com.example.data.model.KgPlace,
        priceSom: Int, note: String, onDone: (Boolean) -> Unit
    ) {
        if (_uiState.value.offlineMode) {
            _uiState.update { it.copy(statusBanner = t("Заказ не отправлен: нет связи.", "Буйрутма жөнөтүлгөн жок: байланыш жок.")) }
            onDone(false)
            return
        }
        val pin = (1000..9999).random()
        val comment = listOfNotNull(
            PHONE_MARK,
            note.trim().take(200).takeIf { it.isNotBlank() }?.let { "Комментарий: $it" },
            "PIN $pin"
        ).joinToString(" • ")
        viewModelScope.launch {
            val created = rides.createRide(
                passengerName = clientName.trim().ifBlank { "Клиент по звонку" }.take(80),
                serviceType = ServiceType.TAXI.name,
                city = cityName,
                pickupAddress = from.name,
                dropoffAddress = to.name,
                pickupLat = from.point.lat,
                pickupLng = from.point.lng,
                dropoffLat = to.point.lat,
                dropoffLng = to.point.lng,
                priceSom = priceSom,
                comment = comment,
                passengerPhone = clientPhone.trim()
            )
            if (created.isSuccess) _uiState.update { it.copy(statusBanner = t("Заказ отправлен водителям. PIN для клиента: $pin", "Буйрутма айдоочуларга жөнөтүлдү. Кардарга PIN: $pin")) }
            else _uiState.update { it.copy(statusBanner = t("Заказ не отправлен: нет связи.", "Буйрутма жөнөтүлгөн жок: байланыш жок.")) }
            onDone(created.isSuccess)
        }
    }

    fun cancelPhoneOrder(rideId: String) {
        viewModelScope.launch {
            if (rides.cancelAsPassenger(rideId, "Отменил диспетчер").isFailure) {
                _uiState.update { it.copy(statusBanner = t("Не получилось отменить: поездка уже идёт или нет связи.", "Жокко чыгаруу болбой калды: сапар башталган же байланыш жок.")) }
            }
        }
    }

    fun setIntercityDeparture(millis: Long?) =
        _uiState.update { it.copy(intercityDepartureMillis = millis) }

    /**
     * A waiting pre-order with a new sum, time or number of seats. A higher price goes into the same order;
     * otherwise a new order is sent first and the old one cancelled, so a failure leaves the old one in place.
     */
    fun editPreorder(r: com.example.data.firebase.SharedRide, change: com.example.ui.screens.PreorderChange) {
        val s = _uiState.value
        viewModelScope.launch {
            val done = if (s.offlineMode) false else if (change.onlyRaises(r)) rides.raisePrice(r.id, change.priceSom).isSuccess else {
                val created = rides.createRide(
                    blockedDrivers = com.example.data.model.DriverMarks.ids(s.blockedDrivers),
                    favoriteDrivers = com.example.data.model.DriverMarks.ids(s.favoriteDrivers),
                    passengerName = r.passengerName,
                    serviceType = r.serviceType,
                    city = r.city,
                    pickupAddress = r.pickupAddress,
                    dropoffAddress = r.dropoffAddress,
                    pickupLat = r.pickupLat,
                    pickupLng = r.pickupLng,
                    dropoffLat = r.dropoffLat,
                    dropoffLng = r.dropoffLng,
                    priceSom = change.priceSom,
                    comment = r.comment,
                    passengerPhone = r.passengerPhone,
                    scheduledAtMillis = change.departureMillis,
                    seats = change.seats,
                    tariffId = r.tariffId,
                    tariffName = r.tariffName,
                    paymentMethod = r.paymentMethod,
                    passengerRatingAvg = s.passengerRides.mapNotNull { it.passengerRating }.takeIf { it.isNotEmpty() }?.average(),
                    passengerTrips = s.passengerRides.count { it.status == RideStatus.COMPLETED }
                )
                val cancelled = created.isSuccess && rides.cancelAsPassenger(r.id, "Изменил предзаказ").isSuccess
                // The old one stayed: take the new one back, so there are never two of them.
                if (!cancelled) created.getOrNull()?.let { rides.cancelAsPassenger(it, "Изменил предзаказ") }
                cancelled
            }
            _uiState.update {
                it.copy(statusBanner = if (done) t("Заказ изменён", "Буйрутма өзгөртүлдү") else t("Не удалось изменить заказ. Проверьте интернет.", "Буйрутма өзгөртүлбөй калды. Интернетти текшериңиз."))
            }
        }
    }

    fun cancelPreorder(rideId: String) {
        viewModelScope.launch {
            val res = rides.cancelAsPassenger(rideId, "Отменил предзаказ")
            _uiState.update {
                it.copy(statusBanner = if (res.isSuccess) t("Предзаказ отменён", "Алдын ала буйрутма жокко чыгарылды") else t("Не удалось отменить. Проверьте интернет.", "Жокко чыгарылбай калды. Интернетти текшериңиз."))
            }
        }
    }

    /** Driver: open pre-orders in the city (visible even when not on the line). */
    /** Tells every booked passenger how many seats of the car are taken and how many the car has. */
    fun syncCarSeats(booked: List<SharedRide> = _uiState.value.driverBookedPreorders) {
        com.example.data.model.SharedTrip.run {
            booked.filter { it.serviceType == "INTERCITY" && it.scheduledAtMillis != null }.forEach { r ->
                val taken = seatsTaken(members(booked, r))
                val total = com.example.util.CarSeats.get(appContext)
                if (r.carSeatsTaken != taken || r.carSeatsTotal != total) viewModelScope.launch { rides.setCarSeats(r.id, taken, total) }
            }
        }
    }

    private fun startDriverPreorders(city: String) {
        if (!FeatureFlags.REAL_RIDES) return
        driverPreordersJob?.cancel()
        phoneJobs.setPreorderCity(city)
        _uiState.update { it.copy(driverPreorderAlertDays = phoneJobs.preorderDays()) }
        loadDriverWorkPrefs()
        phoneJobs.schedulePreorders()
        // A seat booked on my trip is announced wherever I am in the app; closed, a background check does it.
        driverBookingsJob?.cancel()
        _uiState.value.signedInUid?.let { me ->
            startNews()
            phoneJobs.scheduleBookings()
            driverBookingsJob = viewModelScope.launch {
                com.example.data.firebase.IntercityRepository(appContext).observeMyDriverTrips(me).collectLatest { mine ->
                    // Looked at every minute: a time that passes does not change anything in the database.
                    while (true) {
                        phoneJobs.checkBookings(mine)
                        kotlinx.coroutines.delay(60_000L)
                    }
                }
            }
        }
        driverPreordersJob = viewModelScope.launch {
            rides.observeOpenRides(city).collect { open ->
                val pre = if (accountEmpty()) emptyList() else open.filter { r -> r.scheduledAtMillis != null }.sortedBy { r -> r.scheduledAtMillis ?: 0L }
                val demand = open.filter { r -> !r.isFuturePreorder && r.serviceType != "INTERCITY" && r.pickupLat != 0.0 }.map { r -> GeoPoint(r.pickupLat, r.pickupLng) }
                _uiState.update { // Intercity orders live on the Межгород tab («Заказы пассажиров»), not among the city pre-orders.
                it.copy(driverOpenPreorders = pre.filter { r -> r.serviceType != "INTERCITY" }, driverDemandPoints = demand) }
                phoneJobs.checkPreorders(pre)
            }
        }
    }

    private fun keepPassengerOrderAlive() {
        if (!FeatureFlags.REAL_RIDES || AppKind.isDriver) return
        viewModelScope.launch {
            _uiState.map { it.activeRide != null }.distinctUntilChanged().collect { waiting ->
                if (waiting) phoneJobs.keepWaiting(true)
                else phoneJobs.keepWaiting(false)
            }
        }
    }

    private var driverHistoryCache: List<SharedRide> = emptyList()
    private var driverPaidSom = 0
    /** The account is judged only after both the orders and the payments have arrived. */
    private var driverPaidLoaded = false
    private var driverHistoryLoaded = false
    private var accountWasEmpty = false

    private fun prepaidOn() = FeatureFlags.REAL_RIDES && AppKind.isDriver && _uiState.value.appConfig.prepaid

    /** Prepaid and nothing on the account: no orders reach this driver. */
    private fun accountEmpty() = prepaidOn() && driverPaidLoaded && driverHistoryLoaded && _uiState.value.driverBalance.accountSom <= 0

    /** False (with a message) when the account cannot cover this order. */
    private fun canAfford(order: DriverIncomingOrder): Boolean {
        val s = _uiState.value
        val need = s.accountNeedFor(order) ?: return true
        _uiState.update { it.copy(statusBanner = t("На счету ${s.driverBalance.accountSom} сом, а нужно $need сом. Пополните счёт.", "Эсепте ${s.driverBalance.accountSom} сом, керектүүсү $need сом. Эсепти толуктаңыз.")) }
        return false
    }

    /** Reacts to the prepaid account running out or being topped up. */
    private fun watchAccount() {
        val s = _uiState.value
        if (prepaidOn() && !(driverPaidLoaded && driverHistoryLoaded)) return
        val empty = accountEmpty()
        phoneJobs.setPreordersPaused(empty)
        if (empty && s.driverOnline && s.driverAcceptedOrder == null) {
            toggleDriverOnline()
            val text = t("На счету ${s.driverBalance.accountSom} сом — вы сняты с линии. Пополните счёт и нажмите GO.", "Эсепте ${s.driverBalance.accountSom} сом — линиядан чыгарылдыңыз. Эсепти толуктап, GO басыңыз.")
            _uiState.update { it.copy(statusBanner = text) }
            phoneJobs.postNotification(t("Пополните счёт", "Эсепти толуктаңыз"), text)
        }
        if (empty == accountWasEmpty) return
        accountWasEmpty = empty
        // The pre-order list follows the account.
        if (driverPreordersJob != null) startDriverPreorders(s.selectedCity.name)
        if (!empty && prepaidOn()) {
            val text = t("Счёт пополнен: ${s.driverBalance.accountSom} сом. Нажмите GO, чтобы выйти на линию.", "Эсеп толукталды: ${s.driverBalance.accountSom} сом. Линияга чыгуу үчүн GO басыңыз.")
            _uiState.update { it.copy(statusBanner = text) }
            phoneJobs.postNotification(t("Счёт пополнен", "Эсеп толукталды"), text)
        }
    }
    private var driverPaidJob: Job? = null
    private var driverOnlineTickJob: Job? = null
    private var driverFix: GeoPoint? = null

    private var driverIntercityCache: List<com.example.data.firebase.IntercityTrip> = emptyList()
    private var driverIntercityJob: Job? = null

    private fun recomputeDriverBalance() {
        val s = _uiState.value
        val b = com.example.data.model.DriverBalance.compute(
            driverHistoryCache, s.ownerBankConfig.commissionPercent, s.appConfig.goalTrips, s.appConfig.goalBonusSom, driverPaidSom,
            s.appConfig.commissionHistory
        ).copy(
            intercityCommissionSom = com.example.data.model.DriverBalance.intercityCommission(
                driverIntercityCache, s.ownerBankConfig.commissionPercent, history = s.appConfig.commissionHistory
            ),
            taxSom = com.example.data.model.DriverBalance.tax(driverHistoryCache, driverIntercityCache, s.taxPeriods),
            parkSom = com.example.data.model.DriverBalance.tax(driverHistoryCache, driverIntercityCache, driverParkPeriods)
        )
        val mine = driverHistoryCache.filter { it.status != RideStatus.SEARCHING && it.status != RideStatus.BOOKED }.take(100)
        val byDriver = mine.count { it.status == RideStatus.CANCELLED && it.cancelReason?.startsWith("Водитель") == true }
        val rate = if (mine.isEmpty()) 0 else (byDriver * 100 / mine.size)
        _uiState.update { it.copy(driverBalance = b, driverCancelRatePercent = rate, driverFeePeriods = s.taxPeriods + driverParkPeriods) }
        watchAccount()
        // With prepayment switched on the debt limit below does not apply.
        if (prepaidOn()) return
        // Debt went over the owner's limit while on the line: finish the current order, then off the line.
        val limit = s.appConfig.debtLimitSom
        // Warn before that happens: from 70% of the limit, once for each new debt amount.
        if (FeatureFlags.REAL_RIDES && AppKind.isDriver && limit > 0 && b.debtSom <= limit && b.debtSom * 10 >= limit * 7 && b.debtSom != warnedDebtSom) {
            warnedDebtSom = b.debtSom
            val text = t("Долг ${b.debtSom} сом из $limit. Ещё ${limit - b.debtSom} сом — и выйти на линию будет нельзя.", "Карыз ${b.debtSom} сом, лимит $limit. Дагы ${limit - b.debtSom} сом кошулса, линияга чыгууга болбойт.")
            phoneJobs.postNotification(t("Скоро лимит долга", "Карыз лимитине аз калды"), text)
            _uiState.update { it.copy(statusBanner = text) }
        }
        val now = _uiState.value
        if (FeatureFlags.REAL_RIDES && AppKind.isDriver && limit > 0 && b.debtSom > limit &&
            now.driverOnline && now.driverAcceptedOrder == null
        ) {
            toggleDriverOnline()
            _uiState.update { it.copy(statusBanner = t("Долг сервису ${b.debtSom} сом больше лимита $limit сом. Оплатите во вкладке «Деньги», чтобы снова выйти на линию.", "Кызматка карыз ${b.debtSom} сом, лимит $limit сом. Линияга кайра чыгуу үчүн «Акча» бөлүмүндө төлөңүз.")) }
        }
    }

    /**
     * Driver navigation: every few seconds takes the GPS position, keeps an OSRM route with turns to the
     * passenger (then to point B after boarding), rebuilds it when the driver leaves the route and speaks
     * the next turn in Russian.
     */
    private fun startDriverNavigationLoop() {
        viewModelScope.launch {
            var route: com.example.util.NavRoute? = null
            var routeKey = ""
            var stepIdx = 0
            var farSpoken = -1
            var nearSpoken = -1
            var arrivedSpoken = false
            var fetchedAt = 0L
            while (true) {
                delay(3_000)
                val s = _uiState.value
                val order = s.driverAcceptedOrder
                val stage = s.driverOrderStage
                if (order == null || stage == DriverOrderStage.WAITING_AT_PICKUP) {
                    if (s.driverNav != null || s.driverNavLine.isNotEmpty()) {
                        _uiState.update { it.copy(driverNav = null, driverNavLine = emptyList()) }
                    }
                    route = null
                    routeKey = ""
                    continue
                }
                val target = if (stage == DriverOrderStage.IN_TRIP) order.dropoffPoint else order.pickupPoint
                val key = order.id + stage.name
                val gps = withTimeoutOrNull(7_000) {
                    runCatching { LocationAndVoiceHelper.fetchCurrentLocation(appContext, s.selectedCity, withAddress = false) }.getOrNull()
                } ?: continue
                if (!gps.fromRealGps) continue
                val pos = gps.point
                // At once: with slow or no internet the road comes late or not at all, the map and SOS need the place now.
                driverFix = pos
                _uiState.update { it.copy(driverGpsPoint = pos) }
                val current = route
                // During a trip the route is also asked again every 3 minutes, so the time left follows the jams.
                val old = stage == DriverOrderStage.IN_TRIP && nowMillis() - fetchedAt > 180_000
                val lost = current == null || key != routeKey || com.example.util.TurnByTurnNavigator.offRouteMeters(current, pos) > 80.0
                if (current == null || lost || old) {
                    val fresh = com.example.util.TurnByTurnNavigator.fetchRoute(pos, target)
                    fetchedAt = nowMillis()
                    if (fresh != null) {
                        val newOrder = key != routeKey
                        route = fresh
                        routeKey = key
                        stepIdx = 0
                        farSpoken = -1
                        nearSpoken = -1
                        if (lost) arrivedSpoken = false
                        // A refresh for the jams is silent.
                        if (lost && s.driverVoiceAnnounce && s.soundEnabled) {
                            VoiceAnnouncer.speak(
                                appContext,
                                if (!newOrder) "Маршрут перестроен"
                                else if (stage == DriverOrderStage.IN_TRIP) "Маршрут до точки назначения построен"
                                else "Маршрут до пассажира построен"
                            )
                        }
                    }
                }
                val r = route ?: continue
                if (stage == DriverOrderStage.EN_ROUTE_TO_PICKUP) {
                    val toPickupKm = (r.distanceM / 100.0).roundToInt() / 10.0
                    val eta = max(1, (r.durationS / 60.0).roundToInt())
                    val cur = _uiState.value.driverAcceptedOrder
                    if (cur != null && cur.id == order.id && (cur.pickupDistanceKm != toPickupKm || cur.pickupEtaMin != eta)) {
                        _uiState.update { it.copy(driverAcceptedOrder = it.driverAcceptedOrder?.takeIf { o -> o.id == order.id }?.copy(pickupDistanceKm = toPickupKm, pickupEtaMin = eta) ?: it.driverAcceptedOrder) }
                    }
                }
                stepIdx = com.example.util.TurnByTurnNavigator.nextStepIndex(r, pos, stepIdx)
                val g = com.example.util.TurnByTurnNavigator.guidance(r, pos, stepIdx)
                _uiState.update { it.copy(driverNav = g, driverNavLine = r.line, driverPosition = pos) }
                if (!voiceOn()) continue
                when {
                    g.arrived -> if (!arrivedSpoken) {
                        arrivedSpoken = true
                        VoiceAnnouncer.speak(appContext, if (stage == DriverOrderStage.IN_TRIP) "Вы прибыли в точку назначения" else "Вы на месте подачи")
                    }
                    g.distanceM <= 70 && nearSpoken != stepIdx -> {
                        nearSpoken = stepIdx
                        farSpoken = stepIdx
                        VoiceAnnouncer.speak(appContext, com.example.util.TurnByTurnNavigator.spoken(g, near = true))
                    }
                    g.distanceM in 150..450 && farSpoken != stepIdx -> {
                        farSpoken = stepIdx
                        VoiceAnnouncer.speak(appContext, com.example.util.TurnByTurnNavigator.spoken(g, near = false))
                    }
                }
            }
        }
    }

    /**
     * Shows the car on the dispatcher's live map while the driver is on the line or on an order.
     * Writes only when the car moved or once a minute, to stay inside the free database quota.
     */
    private fun startDriverPresenceLoop() {
        viewModelScope.launch {
            val repo = com.example.data.firebase.DriverLocationRepository(appContext)
            var published = false
            var lastPoint: GeoPoint? = null
            var lastAt = 0L
            var lastBusy = false
            var otherCity = ""
            while (true) {
                delay(15_000)
                val s = _uiState.value
                val active = s.isSignedIn && (s.driverOnline || s.driverAcceptedOrder != null)
                if (!active || s.driverAcceptedOrder != null) updateDriverQueue(null)
                if (!active) {
                    if (published && repo.remove().isSuccess) published = false
                    lastPoint = null
                    driverFix = null
                    continue
                }
                val gps = withTimeoutOrNull(7_000) {
                    runCatching { LocationAndVoiceHelper.fetchCurrentLocation(appContext, s.selectedCity, withAddress = false) }.getOrNull()
                } ?: continue
                if (!gps.fromRealGps) continue
                driverFix = gps.point
                _uiState.update { it.copy(driverGpsPoint = gps.point) }
                autoAdvanceTrip(gps.point)
                // Keep the road home starting at the car.
                if (s.driverHomeModeOn && s.driverAcceptedOrder == null && homeLineFrom?.let { KgGeoCatalog.straightKm(it, gps.point) > 0.3 } == true) buildHomeLine()
                if (s.driverOnline && s.driverAcceptedOrder == null) updateDriverQueue(com.example.data.firebase.QueueSpots.at(gps.point))
                // Two readings in a row, so a car on the border of two places does not flip back and forth.
                if (s.driverOnline && s.driverAcceptedOrder == null && gps.matchedCityName != s.selectedCity.name) {
                    if (gps.matchedCityName == otherCity) {
                        applyCity(KgGeoCatalog.cityByName(gps.matchedCityName))
                        val address = LocationAndVoiceHelper.reverseGeocode(appContext, _uiState.value.selectedCity, gps.point)
                        _uiState.update {
                            it.copy(pickupPoint = gps.point, pickupAddress = address, statusBanner = t("Теперь заказы: ${gps.matchedCityName}", "Эми буйрутмалар: ${gps.matchedCityName}"))
                        }
                        otherCity = ""
                    } else {
                        otherCity = gps.matchedCityName
                    }
                } else {
                    otherCity = ""
                }
                val busy = s.driverAcceptedOrder != null
                val now = nowMillis()
                val movedM = lastPoint?.let { com.example.util.TurnByTurnNavigator.meters(it, gps.point) }
                if (!com.example.util.PresencePolicy.shouldPublish(movedM, now - lastAt, busy, busy != lastBusy)) continue
                val sent = repo.publish(gps.point.lat, gps.point.lng, gps.matchedCityName, s.profile.displayName, s.driverCar, s.driverPlate, busy, s.isCourier || s.driverTakesDelivery)
                if (sent.isSuccess) {
                    published = true
                    lastPoint = gps.point
                    lastAt = now
                    lastBusy = busy
                }
            }
        }
    }

    private val queueRepo by lazy { com.example.data.firebase.DriverQueueRepository(appContext) }
    private var queueJob: Job? = null
    private var queueSpotId: String? = null
    private var queueBeatAt = 0L

    /** Joins, keeps or leaves the line, depending on where the free car stands. */
    private suspend fun updateDriverQueue(spot: com.example.data.firebase.QueueSpot?) {
        if (!FeatureFlags.REAL_RIDES) return
        val now = nowMillis()
        if (spot?.id == queueSpotId) {
            if (spot != null && now - queueBeatAt >= 60_000) {
                if (queueRepo.beat().isSuccess) queueBeatAt = now
            }
            return
        }
        queueJob?.cancel()
        _uiState.update { it.copy(driverQueueSpotId = null, driverQueuePosition = 0, driverQueueSize = 0) }
        if (spot == null) {
            queueSpotId = null
            queueRepo.leave()
            return
        }
        if (queueRepo.join(spot.id).isFailure) return
        queueSpotId = spot.id
        queueBeatAt = now
        queueJob = viewModelScope.launch {
            queueRepo.observe(spot.id).collect { list ->
                val me = _uiState.value.signedInUid
                val line = list.filter { it.uid == me || nowMillis() - it.updatedAtMillis < 3 * 60_000L }
                    .sortedBy { it.joinedAtMillis }
                val place = line.indexOfFirst { it.uid == me } + 1
                _uiState.update { it.copy(driverQueueSpotId = if (place > 0) spot.id else null, driverQueuePosition = place, driverQueueSize = line.size) }
            }
        }
    }

    /** Orders from the place where I stand in line reach me 15 seconds later for each car ahead. */
    private fun queueAllows(order: DriverIncomingOrder, createdAtMillis: Long): Boolean {
        val st = _uiState.value
        val spot = com.example.data.firebase.QueueSpots.all.firstOrNull { it.id == st.driverQueueSpotId } ?: return true
        if (st.driverQueuePosition <= 1 || createdAtMillis <= 0L) return true
        if (KgGeoCatalog.straightKm(order.pickupPoint, spot.point) > spot.radiusKm) return true
        val delayMs = ((st.driverQueuePosition - 1) * 15_000L).coerceAtMost(90_000L)
        return nowMillis() - createdAtMillis >= delayMs
    }

    fun setDriverTakesPets(on: Boolean) {
        DriverWorkPrefs.setTakesPets(appContext, on)
        _uiState.update { it.copy(driverTakesPets = on) }
    }

    fun setDriverTakesDelivery(on: Boolean) {
        DriverWorkPrefs.setTakesDelivery(appContext, on)
        _uiState.update { it.copy(driverTakesDelivery = on) }
    }

    fun setDriverMinTripKm(km: Int) {
        DriverWorkPrefs.setMinTripKm(appContext, km)
        _uiState.update { it.copy(driverMinTripKm = km) }
    }

    fun setDriverDeafMode(on: Boolean) {
        DriverWorkPrefs.setDeaf(appContext, on)
        _uiState.update { it.copy(driverDeafMode = on) }
    }

    fun setTaxiSchedule(millis: Long?) {
        _uiState.update {
            it.copy(
                taxiScheduledMillis = millis,
                statusBanner = millis?.let { m -> t("Заказ на ${formatDeparture(m)}", "Буйрутма: ${formatDeparture(m)}") } ?: t("Заказ на сейчас", "Азыркыга буйрутма")
            )
        }
    }

    /** Stop on the way picked on the map. */
    fun addWaypointPoint(point: GeoPoint) {
        viewModelScope.launch {
            val address = LocationAndVoiceHelper.reverseGeocode(appContext, _uiState.value.selectedCity, point)
            addWaypoint(KgPlace("map_${nowMillis()}", address, address, _uiState.value.selectedCity.name, point, "Остановка", 0.0, 0, 1))
        }
    }

    fun setDriverMinPassengerRating(v: Double) {
        DriverWorkPrefs.setMinRating(appContext, v)
        _uiState.update { it.copy(driverMinPassengerRating = v) }
    }

    private var warnedDebtSom = -1
    private var queuedRideId: String? = null
    private var queuedWatchJob: Job? = null

    /** Take one more order while on a trip: it starts right after the current one ("цепочка"). */
    fun acceptNextDriverOrder(order: DriverIncomingOrder) {
        phoneJobs.stopOrderVibration()
        if (driverRideId == null || _uiState.value.driverAcceptedOrder == null) {
            acceptDriverOrder(order)
            return
        }
        if (!canAfford(order)) return
        if (queuedRideId != null) {
            _uiState.update { it.copy(statusBanner = t("Следующий заказ уже взят", "Кийинки буйрутма алынган")) }
            return
        }
        viewModelScope.launch {
            val res = rides.acceptAsDriver(
                rideId = order.id,
                driverName = _uiState.value.profile.displayName,
                driverCar = verifiedDriverCar,
                driverPlate = verifiedDriverPlate,
                driverPayPhone = driverPhoneForOrders(),
                driverRatingAvg = _uiState.value.driverRatingAvg,
                driverTrips = _uiState.value.driverHistory.count { it.status == RideStatus.COMPLETED }
            )
            res.onSuccess {
                queuedRideId = order.id
                _uiState.update {
                    it.copy(
                        driverQueuedNextOrder = order,
                        driverRadarOrders = it.driverRadarOrders.filterNot { o -> o.id == order.id },
                        driverIncomingOrders = it.driverIncomingOrders.filterNot { o -> o.id == order.id },
                        statusBanner = t("Следующий заказ взят: начнётся после этой поездки", "Кийинки буйрутма алынды: ушул сапардан кийин башталат")
                    )
                }
                queuedWatchJob?.cancel()
                queuedWatchJob = viewModelScope.launch {
                    rides.observeRide(order.id).collect { shared ->
                        if (shared?.status == RideStatus.CANCELLED && queuedRideId == order.id) {
                            queuedRideId = null
                            _uiState.update { it.copy(driverQueuedNextOrder = null, statusBanner = t("Пассажир следующего заказа отменил его", "Кийинки буйрутманын жүргүнчүсү аны жокко чыгарды")) }
                            queuedWatchJob?.cancel()
                        }
                    }
                }
            }.onFailure { e ->
                _uiState.update { it.copy(statusBanner = e.message ?: t("Не удалось взять заказ", "Буйрутма алынбай калды")) }
            }
        }
    }

    /** After the current ride ends, the queued ride becomes the current one. */
    private fun promoteQueuedRide() {
        val next = queuedRideId ?: return
        queuedRideId = null
        queuedWatchJob?.cancel()
        driverRideId = next
        startDriverLocationSharing(next)
        watchDriverRide(next)
        startDriverChat(next)
    }

    private fun loadDriverWorkPrefs() {
        val c = appContext
        val home = DriverWorkPrefs.home(c)
        _uiState.update {
            it.copy(
                driverPickupRadiusKm = DriverWorkPrefs.radiusKm(c),
                driverMinPassengerRating = DriverWorkPrefs.minRating(c),
                driverMinTripKm = DriverWorkPrefs.minTripKm(c),
                driverTakesDelivery = DriverWorkPrefs.takesDelivery(c),
                driverTakesPets = DriverWorkPrefs.takesPets(c),
                driverEnabledTariffs = DriverWorkPrefs.enabledTariffs(c, it.driverEnabledTariffs),
                driverDeafMode = DriverWorkPrefs.deaf(c),
                driverAcceptancePercent = DriverWorkPrefs.acceptanceRate(c),
                driverVoiceAnnounce = DriverWorkPrefs.voice(c),
                driverArea = DriverWorkPrefs.area(c),
                driverHomePoint = if (it.driverErrandOn) it.driverHomePoint else home?.first,
                driverHomeAddress = if (it.driverErrandOn) it.driverHomeAddress else home?.second.orEmpty(),
                driverHomeUsesLeft = DriverWorkPrefs.homeUsesLeft(c),
                driverOnlineMinutes24h = DriverWorkPrefs.onlineMinutes24h(c),
                driverRestUntil = DriverWorkPrefs.restUntil(c)
            )
        }
        if (driverIntercityJob == null) {
            val repo = com.example.data.firebase.IntercityRepository(appContext)
            repo.uid?.let { me ->
                driverIntercityJob = viewModelScope.launch {
                    repo.observeAllDriverTrips(me).collect { list ->
                        driverIntercityCache = list
                        recomputeDriverBalance()
                    }
                }
            }
        }
        loadAccountNumber()
        if (driverPaidJob == null) {
            driverPaidJob = viewModelScope.launch {
                rides.observeMyPaidSom().collect { paid ->
                    // The money has arrived: tell the driver. The QR stays, it belongs to the account.
                    if (driverPaidLoaded && paid > driverPaidSom) {
                        val text = t("Оплата получена: ${paid - driverPaidSom} сом", "Төлөм алынды: ${paid - driverPaidSom} сом")
                        _uiState.update { it.copy(statusBanner = text) }
                    }
                    driverPaidSom = paid
                    driverPaidLoaded = true
                    recomputeDriverBalance()
                }
            }
        }
    }

    /** Driver photo check: needed every 30 days (only for drivers registered in the app). */
    fun photoCheckOverdue(now: Long = nowMillis()): Boolean {
        val reg = _uiState.value.registration ?: return false
        if (reg.type != "driver") return false
        val at = reg.photoCheckAt ?: return false
        return now - at > PHOTO_CHECK_DAYS * 24 * 3600_000L
    }

    private fun docPhotoPrefs() = appContext.keyValues("driver_doc_photos")

    suspend fun driverCarPhoto(): String? = registrationRepo.fetchOwnCarPhoto()

    fun loadDriverDocPhotos() {
        val uid = Cloud.accounts.uid ?: return
        val got = docPhotoPrefs().getStringSet("sent_$uid", emptySet()).orEmpty()
        _uiState.update { it.copy(driverDocPhotos = got) }
        // The phone forgets after a reinstall or on a new phone, the server does not: ask it once.
        if (docPhotoPrefs().getBoolean("synced_$uid", false) || docSyncJob?.isActive == true) return
        docSyncJob = viewModelScope.launch {
            val onServer = registrationRepo.fetchOwnPhotoKinds() ?: return@launch
            val all = docPhotoPrefs().getStringSet("sent_$uid", emptySet()).orEmpty() + onServer
            docPhotoPrefs().edit().putStringSet("sent_$uid", all).putBoolean("synced_$uid", true).apply()
            _uiState.update { it.copy(driverDocPhotos = all) }
        }
    }

    private var docSyncJob: kotlinx.coroutines.Job? = null

    /** One document photo from the profile or car page: shrink, send, remember. */
    fun uploadDriverDocPhoto(kind: com.example.data.firebase.RegPhoto, uri: com.example.data.firebase.PhotoRef) {
        _uiState.update { it.copy(driverDocSending = kind.id) }
        viewModelScope.launch {
            val data = com.example.data.firebase.encodePhoto(appContext, uri)
            if (data == null) {
                _uiState.update { it.copy(driverDocSending = null, statusBanner = t("Не удалось прочитать фото. Снимите ещё раз.", "Сүрөт окулбай калды. Кайра тартыңыз.")) }
                return@launch
            }
            val res = registrationRepo.saveDocPhoto(kind, data)
            // Passengers see the front photo of the car on the intercity trip tile.
            if (res.isSuccess && kind == com.example.data.firebase.RegPhoto.CAR_FRONT) com.example.data.firebase.IntercityRepository(appContext).shareCarPhoto()
            if (res.isSuccess && kind in com.example.data.firebase.RegPhoto.CAR) com.example.data.firebase.IntercityRepository(appContext).shareCarShot(kind)
            val uid = Cloud.accounts.uid
            if (res.isSuccess && uid != null) {
                val now = docPhotoPrefs().getStringSet("sent_$uid", emptySet()).orEmpty() + kind.id
                docPhotoPrefs().edit().putStringSet("sent_$uid", now).apply()
            }
            _uiState.update {
                it.copy(
                    driverDocSending = null,
                    driverDocPhotos = if (res.isSuccess) it.driverDocPhotos + kind.id else it.driverDocPhotos,
                    statusBanner = if (res.isSuccess) t("Фото «${kind.title}» отправлено.", "«${kind.title}» сүрөтү жөнөтүлдү.") else t("Не удалось отправить фото. Проверьте интернет.", "Сүрөт жөнөтүлбөй калды. Интернетти текшериңиз.")
                )
            }
        }
    }

    /** The driver removes one of their photos (car page and documents). */
    fun deleteDriverPhoto(kind: com.example.data.firebase.RegPhoto) {
        _uiState.update { it.copy(driverDocSending = kind.id) }
        viewModelScope.launch {
            val ok = registrationRepo.deletePhoto(kind).isSuccess
            val uid = Cloud.accounts.uid
            if (ok) {
                if (kind == com.example.data.firebase.RegPhoto.CAR_FRONT) com.example.data.firebase.IntercityRepository(appContext).forgetCarPhoto()
                if (uid != null) {
                    val left = docPhotoPrefs().getStringSet("sent_$uid", emptySet()).orEmpty() - kind.id
                    docPhotoPrefs().edit().putStringSet("sent_$uid", left).apply()
                }
            }
            _uiState.update {
                it.copy(
                    driverDocSending = null,
                    driverDocPhotos = if (ok) it.driverDocPhotos - kind.id else it.driverDocPhotos,
                    statusBanner = if (ok) t("Фото удалено.", "Сүрөт өчүрүлдү.") else t("Не удалось удалить фото. Проверьте интернет.", "Сүрөт өчүрүлбөй калды. Интернетти текшериңиз.")
                )
            }
        }
    }

    fun submitDriverPhotoCheck(photos: Map<com.example.data.firebase.RegPhoto, com.example.data.firebase.PhotoRef>, checkedFace: String? = null, full: Boolean = true) {
        _uiState.update { it.copy(driverPhotoCheckSending = true) }
        viewModelScope.launch {
            val encoded = mutableMapOf<com.example.data.firebase.RegPhoto, String>()
            for ((kind, uri) in photos) {
                // The face goes as the portrait that passed the automatic check.
                val data = if (kind == com.example.data.firebase.RegPhoto.DRIVER_FACE && checkedFace != null) checkedFace else com.example.data.firebase.encodePhoto(appContext, uri)
                if (data == null) {
                    _uiState.update { it.copy(driverPhotoCheckSending = false, statusBanner = t("Не удалось прочитать фото «${kind.title}». Снимите ещё раз.", "«${kind.title}» сүрөтү окулбай калды. Кайра тартыңыз.")) }
                    return@launch
                }
                encoded[kind] = data
            }
            val res = registrationRepo.submitPhotoCheck(encoded, markChecked = full)
            if (res.isSuccess && checkedFace != null) registrationRepo.saveOwnAvatar(checkedFace)
            _uiState.update {
                it.copy(
                    driverPhotoCheckSending = false,
                    driverDocPhotos = if (res.isSuccess) it.driverDocPhotos + encoded.keys.map { k -> k.id } else it.driverDocPhotos,
                    registration = if (res.isSuccess && full) it.registration?.copy(photoCheckAt = nowMillis()) else it.registration,
                    statusBanner = if (res.isSuccess && !full) t("Фото отправлены.", "Сүрөттөр жөнөтүлдү.") else if (res.isSuccess) t("Фотоконтроль пройден. Следующий — через $PHOTO_CHECK_DAYS дней.", "Фотоконтролдон өттүңүз. Кийинкиси — $PHOTO_CHECK_DAYS күндөн кийин.") else t("Не удалось отправить фото. Проверьте интернет.", "Сүрөт жөнөтүлбөй калды. Интернетти текшериңиз.")
                )
            }
        }
    }

    fun togglePassengerAccessibility(key: String) {
        _uiState.update {
            val cur = it.passengerAccessibility
            it.copy(passengerAccessibility = if (key in cur) cur - key else cur + key)
        }
    }

    fun savePassengerPeople(list: List<com.example.util.ClosePerson>) {
        com.example.util.PassengerPeople.save(appContext, list)
        _uiState.update { it.copy(passengerPeople = list.take(com.example.util.PassengerPeople.MAX)) }
    }

    fun setDriverPickupRadius(km: Int) {
        DriverWorkPrefs.setRadiusKm(appContext, km)
        _uiState.update { it.copy(driverPickupRadiusKm = km) }
    }

    fun setDriverVoice(on: Boolean) {
        DriverWorkPrefs.setVoice(appContext, on)
        // Voice hints need the app sound, so turning them on also turns the speaker button on.
        if (on && !_uiState.value.soundEnabled) toggleSound()
        _uiState.update { it.copy(driverVoiceAnnounce = on) }
        if (on) VoiceAnnouncer.speak(appContext, "Голосовые подсказки включены")
    }

    fun toggleDriverDemandMap() {
        _uiState.update { it.copy(driverShowDemand = !it.driverShowDemand) }
    }

    /** Saves "Мой район"; null switches it off (the whole city again). */
    fun setDriverArea(center: GeoPoint?, km: Int) {
        viewModelScope.launch {
            val area = center?.let { DriverWorkPrefs.Area(it, km, LocationAndVoiceHelper.reverseGeocode(appContext, _uiState.value.selectedCity, it)) }
            DriverWorkPrefs.setArea(appContext, area)
            val me = driverFix ?: _uiState.value.pickupPoint
            _uiState.update {
                it.copy(
                    driverArea = area,
                    driverOutsideArea = area != null && KgGeoCatalog.straightKm(me, area.center) > area.km,
                    statusBanner = if (area == null) t("Работаете по всему городу", "Бүт шаар боюнча иштейсиз") else t("Мой район сохранён", "Менин районум сакталды")
                )
            }
        }
    }

    fun setDriverHome(point: GeoPoint) {
        viewModelScope.launch {
            val address = LocationAndVoiceHelper.reverseGeocode(appContext, _uiState.value.selectedCity, point)
            DriverWorkPrefs.setHome(appContext, point, address)
            _uiState.update { it.copy(driverErrandOn = false, driverHomePoint = point, driverHomeAddress = address, statusBanner = t("Домашний адрес сохранён", "Үй дареги сакталды")) }
            // The route home appears at once.
            if (_uiState.value.driverHomeModeOn) buildHomeLine()
            else if (DriverWorkPrefs.homeUsesLeft(appContext) > 0) toggleDriverHomeMode()
        }
    }

    private var homeLineFrom: GeoPoint? = null
    private var homeLineJob: Job? = null

    /** Draws the road home from where the driver is now; a straight line if the road service is silent. */
    private fun buildHomeLine() {
        val s = _uiState.value
        val home = s.driverHomePoint ?: return
        val from = driverFix ?: s.driverGpsPoint ?: s.pickupPoint
        homeLineFrom = from
        homeLineJob?.cancel()
        homeLineJob = viewModelScope.launch {
            val road = com.example.util.TurnByTurnNavigator.fetchRoute(from, home)?.line
            _uiState.update {
                if (!it.driverHomeModeOn) it else it.copy(driverHomeLine = if (road != null && road.size >= 2) road else listOf(from, home))
            }
        }
    }

    /** "Еду по делам": the same filter as "Домой", to any address; the saved home stays. Shares the 2 uses a day. */
    fun startDriverErrand(point: GeoPoint) {
        val s = _uiState.value
        if (!s.driverHomeModeOn && DriverWorkPrefs.homeUsesLeft(appContext) <= 0) {
            val text = t("Сегодня уже включали 2 раза. Попробуйте завтра.", "Бүгүн 2 жолу күйгүздүңүз. Эртең аракет кылыңыз.")
            appContext.say(text)
            return
        }
        viewModelScope.launch {
            val address = LocationAndVoiceHelper.reverseGeocode(appContext, _uiState.value.selectedCity, point)
            if (!_uiState.value.driverHomeModeOn) DriverWorkPrefs.useHome(appContext)
            _uiState.update {
                it.copy(
                    driverErrandOn = true, driverHomeModeOn = true, driverHomePoint = point, driverHomeAddress = address,
                    driverHomeUsesLeft = DriverWorkPrefs.homeUsesLeft(appContext),
                    statusBanner = t("«По делам»: заказы в сторону $address", "«Жумуш боюнча»: $address тарапка буйрутмалар")
                )
            }
            buildHomeLine()
            generateDriverIncomingOrders(_uiState.value.selectedCity)
        }
    }

    fun toggleDriverHomeMode() {
        val s = _uiState.value
        if (s.driverErrandOn) {
            val home = DriverWorkPrefs.home(appContext)
            _uiState.update {
                it.copy(
                    driverErrandOn = false, driverHomeModeOn = false, driverHomeLine = emptyList(),
                    driverHomePoint = home?.first, driverHomeAddress = home?.second.orEmpty(),
                    statusBanner = t("«По делам» выключен", "«Жумуш боюнча» өчүрүлдү")
                )
            }
        } else if (s.driverHomeModeOn) {
            _uiState.update { it.copy(driverHomeModeOn = false, driverHomeLine = emptyList(), statusBanner = t("Режим «Домой» выключен", "«Үйгө» режими өчүрүлдү")) }
        } else {
            when {
                s.driverHomePoint == null -> _uiState.update { it.copy(statusBanner = t("Сначала укажите домашний адрес в настройках линии", "Адегенде линия жөндөөлөрүндө үй дарегин көрсөтүңүз")) }
                DriverWorkPrefs.homeUsesLeft(appContext) <= 0 -> _uiState.update { it.copy(statusBanner = t("«Домой» можно включать 2 раза в день. Попробуйте завтра.", "«Үйгө» режимин күнүнө 2 жолу күйгүзсө болот. Эртең аракет кылыңыз.")) }
                else -> {
                    DriverWorkPrefs.useHome(appContext)
                    _uiState.update {
                        it.copy(
                            driverHomeModeOn = true,
                            driverHomeUsesLeft = DriverWorkPrefs.homeUsesLeft(appContext),
                            statusBanner = t("«Домой»: будем предлагать заказы в сторону дома", "«Үйгө»: үй тарапка буйрутмаларды сунуштайбыз")
                        )
                    }
                    buildHomeLine()
                }
            }
        }
        generateDriverIncomingOrders(_uiState.value.selectedCity)
    }

    /** "My location": finds the driver by GPS, shows the dot on the map and moves the map there. */
    fun locateDriver(announce: Boolean = true) {
        viewModelScope.launch {
            val gps = withTimeoutOrNull(8_000) {
                runCatching { LocationAndVoiceHelper.fetchCurrentLocation(appContext, _uiState.value.selectedCity, withAddress = false) }.getOrNull()
            }
            if (gps == null || !gps.fromRealGps) {
                if (announce) _uiState.update { it.copy(statusBanner = t("Не нашли, где вы. Включите геолокацию в телефоне.", "Сиз кайдасыз — таба алган жокпуз. Телефондо геолокацияны иштетиңиз.")) }
                return@launch
            }
            driverFix = gps.point
            _uiState.update { it.copy(driverGpsPoint = gps.point, driverLocateTick = it.driverLocateTick + 1) }
        }
    }

    fun toggleDriverLastOrder() {
        _uiState.update {
            val next = !it.driverLastOrder
            it.copy(driverLastOrder = next, statusBanner = if (next) t("После этой поездки вы уйдёте с линии", "Ушул сапардан кийин линиядан чыгасыз") else t("Продолжаете работать после поездки", "Сапардан кийин иштей бересиз"))
        }
    }

    /** Driver answers the passenger's route change. */
    fun answerRouteChange(accept: Boolean) {
        val req = _uiState.value.driverRouteRequest ?: return
        val id = driverRideId ?: return
        viewModelScope.launch {
            val res = rides.answerRouteChange(id, req, accept)
            if (res.isFailure) {
                _uiState.update { it.copy(statusBanner = t("Нет связи с сервером. Попробуйте ещё раз.", "Сервер менен байланыш жок. Кайра аракет кылыңыз.")) }
                return@launch
            }
            _uiState.update { st ->
                val order = st.driverAcceptedOrder
                val updated = if (accept && order != null) {
                    val split = OwnerPayoutGatewayClient.calculateOrderSplit(req.priceSom, st.ownerBankConfig.commissionPercent)
                    order.copy(
                        dropoffAddress = if (req.stopAddress.isNullOrBlank()) req.dropoffAddress else "${req.stopAddress} → ${req.dropoffAddress}",
                        dropoffPoint = GeoPoint(req.dropoffLat, req.dropoffLng),
                        grossFareSom = req.priceSom,
                        upfrontNetEarningsSom = split.driverNetSom
                    )
                } else order
                st.copy(
                    driverAcceptedOrder = updated,
                    driverRouteRequest = null,
                    statusBanner = if (accept) t("Маршрут изменён. Новая цена ${req.priceSom} сом", "Маршрут өзгөрдү. Жаңы баа ${req.priceSom} сом") else t("Вы отказались менять маршрут", "Маршрутту өзгөртүүдөн баш тарттыңыз")
                )
            }
        }
    }

    /**
     * Passenger changes the destination (and maybe adds a stop). Before the driver presses "Поехали"
     * it changes at once; during the trip the driver must agree.
     */
    fun requestRouteChange(newDropoff: GeoPoint, stop: GeoPoint?) {
        val ride = _uiState.value.activeRide ?: return
        val id = passengerRideId ?: return
        viewModelScope.launch {
            val city = _uiState.value.selectedCity
            val dropAddr = LocationAndVoiceHelper.reverseGeocode(appContext, city, newDropoff)
            val stopAddr = stop?.let { LocationAndVoiceHelper.reverseGeocode(appContext, city, it) }
            val tariff = KgGeoCatalog.taxiTariffs.firstOrNull { it.nameRu == ride.tariffName }?.let { _uiState.value.priced(it) }
            val price = com.example.data.model.RouteRequest.newPrice(
                oldPrice = ride.totalPriceSom,
                pickup = ride.pickupPoint,
                oldDropoff = ride.dropoffPoint,
                newDropoff = newDropoff,
                stop = stop,
                perKmSom = tariff?.perKmSom ?: 20,
                baseSom = tariff?.baseSom ?: 90
            )
            val req = com.example.data.model.RouteRequest(
                dropoffAddress = dropAddr, dropoffLat = newDropoff.lat, dropoffLng = newDropoff.lng,
                stopAddress = stopAddr, stopLat = stop?.lat, stopLng = stop?.lng, priceSom = price
            )
            if (ride.status != TripStatus.IN_PROGRESS) {
                val changed = rides.changeRouteAsPassenger(id, req)
                _uiState.update {
                    val current = it.activeRide
                    if (changed.isSuccess && current != null) it.copy(
                        activeRide = current.copy(dropoffAddress = dropAddr, dropoffPoint = newDropoff, totalPriceSom = price),
                        statusBanner = t("Адрес изменён. Новая цена $price сом", "Дарек өзгөрдү. Жаңы баа $price сом")
                    )
                    else it.copy(statusBanner = t("Не удалось изменить адрес. Проверьте интернет.", "Дарек өзгөргөн жок. Интернетти текшериңиз."))
                }
                if (changed.isSuccess) _uiState.value.activeRide?.let { showWayOf(it) }
                return@launch
            }
            val res = rides.requestRouteChange(id, req)
            _uiState.update {
                it.copy(
                    passengerRouteRequestStatus = if (res.isSuccess) "pending" else it.passengerRouteRequestStatus,
                    statusBanner = if (res.isSuccess) t("Запрос отправлен водителю. Новая цена $price сом — если водитель согласится.", "Суроо айдоочуга жөнөтүлдү. Жаңы баа $price сом — айдоочу макул болсо.")
                    else t("Не удалось отправить. Проверьте интернет.", "Жөнөтүлбөй калды. Интернетти текшериңиз.")
                )
            }
        }
    }

    fun loadOwnerDriverBalances() {
        val s = _uiState.value
        val drivers = s.ownerDrivers + s.ownerBlockedDrivers
        viewModelScope.launch {
            val map = mutableMapOf<String, com.example.data.model.DriverBalance>()
            drivers.forEach { d ->
                ownerRepo.fetchDriverBalance(d.uid, s.ownerBankConfig.commissionPercent, s.appConfig.goalTrips, s.appConfig.goalBonusSom, s.taxPeriods, s.appConfig.commissionHistory)
                    ?.let { map[d.uid] = it }
            }
            _uiState.update { it.copy(ownerDriverBalances = map) }
        }
    }

    fun addOwnerDriverPayment(uid: String, amountSom: Int) {
        if (amountSom <= 0) return
        viewModelScope.launch {
            val res = ownerRepo.addDriverPayment(uid, amountSom)
            _uiState.update { it.copy(statusBanner = if (res.isSuccess) t("Оплата $amountSom сом записана", "$amountSom сом төлөм жазылды") else t("Не удалось сохранить. Проверьте интернет.", "Сакталбай калды. Интернетти текшериңиз.")) }
            if (res.isSuccess) loadOwnerDriverBalances()
        }
    }

    /** Driver: turn pre-order alerts on/off for a week day. */
    fun toggleDriverPreorderAlertDay(day: Int) {
        val now = _uiState.value.driverPreorderAlertDays
        val next = if (day in now) now - day else now + day
        phoneJobs.setPreorderDays(next)
        _uiState.update { it.copy(driverPreorderAlertDays = next) }
    }

    /** The driver offers himself for a passenger's pre-order at [priceSom] for the whole order. */
    fun offerOnPreorder(rideId: String, priceSom: Int) {
        if (accountEmpty()) {
            _uiState.update { it.copy(statusBanner = t("Счёт пуст. Пополните счёт, чтобы предлагать цену.", "Эсеп бош. Баа сунуштоо үчүн эсепти толуктаңыз.")) }
            return
        }
        com.example.util.Busy.launch(viewModelScope, "offer:$rideId") {
            val res = com.example.data.firebase.IntercityRepository(appContext).sendOffer(
                rideId = rideId, name = _uiState.value.profile.displayName, car = verifiedDriverCar, plate = verifiedDriverPlate,
                payPhone = driverPhoneForOrders(), ratingAvg = _uiState.value.driverRatingAvg,
                trips = _uiState.value.driverHistory.count { it.status == RideStatus.COMPLETED }, priceSom = priceSom
            )
            _uiState.update {
                it.copy(statusBanner = res.fold(
                    { t("Предложение отправлено пассажиру: $priceSom сом", "Сунуш жүргүнчүгө жөнөтүлдү: $priceSom сом") },
                    { e -> t("Не удалось отправить предложение: ${e.message}", "Сунуш жөнөтүлгөн жок: ${e.message}") }
                ))
            }
        }
    }

    fun bookDriverPreorder(rideId: String) {
        val s = _uiState.value
        val wanted = s.driverOpenPreorders.firstOrNull { it.id == rideId }
        if (prepaidOn() && wanted != null && !wanted.paidOnline) {
            val need = com.example.data.model.DriverBalance.orderFee(wanted.priceSom, s.ownerBankConfig.commissionPercent, s.driverFeePeriods)
            if (s.driverBalance.accountSom < need) {
                _uiState.update { it.copy(statusBanner = t("На счету ${s.driverBalance.accountSom} сом, а нужно $need сом. Пополните счёт.", "Эсепте ${s.driverBalance.accountSom} сом, керектүүсү $need сом. Эсепти толуктаңыз.")) }
                return
            }
        }
        com.example.util.Busy.launch(viewModelScope, "preorder:$rideId") {
            val res = rides.bookPreorder(
                rideId = rideId,
                driverName = _uiState.value.profile.displayName,
                driverCar = verifiedDriverCar,
                driverPlate = verifiedDriverPlate,
                driverPayPhone = driverPhoneForOrders(),
                driverRatingAvg = _uiState.value.driverRatingAvg,
                driverTrips = _uiState.value.driverHistory.count { it.status == RideStatus.COMPLETED }
            )
            if (res.isSuccess) phoneJobs.rideIsMine(rideId)
            _uiState.update {
                it.copy(
                    statusBanner = res.fold(
                        { t("Предзаказ ваш. Пассажир получил уведомление.", "Алдын ала буйрутма сиздики. Жүргүнчү билдирме алды.") },
                        { e -> e.message ?: t("Не удалось взять предзаказ", "Алдын ала буйрутма алынбай калды") }
                    )
                )
            }
        }
    }

    fun releaseDriverPreorder(rideId: String) {
        com.example.util.Busy.launch(viewModelScope, "preorder:$rideId") {
            val res = rides.releasePreorder(rideId)
            _uiState.update {
                it.copy(statusBanner = if (res.isSuccess) t("Вы отказались от предзаказа. Он снова доступен другим водителям.", "Алдын ала буйрутмадан баш тарттыңыз. Ал башка айдоочуларга кайра ачык.") else t("Не удалось. Проверьте интернет.", "Ишке ашкан жок. Интернетти текшериңиз."))
            }
        }
    }

    /** Driver starts the booked pre-order: from here it is a normal trip. */
    fun startDriverPreorder(ride: SharedRide) {
        if (driverRideId != null || _uiState.value.driverAcceptedOrder != null) {
            _uiState.update { it.copy(statusBanner = t("Сначала завершите текущий заказ.", "Адегенде учурдагы буйрутманы бүтүрүңүз.")) }
            return
        }
        com.example.util.Busy.launch(viewModelScope, "preorder:${ride.id}") {
            val res = rides.setStatusAsDriver(ride.id, RideStatus.ASSIGNED)
            res.onSuccess {
                if (!_uiState.value.driverOnline) toggleDriverOnline()
                driverRideId = ride.id
                applyAcceptedDriverOrder(ride.toDriverOrder(_uiState.value.pickupPoint))
                startDriverLocationSharing(ride.id)
                watchDriverRide(ride.id)
                startDriverChat(ride.id)
            }.onFailure {
                _uiState.update { it.copy(statusBanner = t("Не удалось начать поездку. Проверьте интернет.", "Сапар башталбай калды. Интернетти текшериңиз.")) }
            }
        }
    }

    /** «Начать рейс» with several passengers: all of them learn that the driver set off. */
    fun startDriverTrip(members: List<SharedRide>) {
        if (driverRideId != null || _uiState.value.driverAcceptedOrder != null) {
            _uiState.update { it.copy(statusBanner = t("Сначала завершите текущий заказ.", "Адегенде учурдагы буйрутманы бүтүрүңүз.")) }
            return
        }
        com.example.util.Busy.launch(viewModelScope, "trip") {
            // No city orders while the car is on its way to another town.
            if (_uiState.value.driverOnline) toggleDriverOnline()
            // All at once: without a connection the first one would hold back the others.
            var failed = 0
            val sending = members.filter { it.status == RideStatus.BOOKED }.map { m ->
                launch { if (rides.setStatusAsDriver(m.id, RideStatus.ASSIGNED).isFailure) failed++ }
            }
            val answered = kotlinx.coroutines.withTimeoutOrNull(15_000L) { sending.forEach { it.join() }; true } == true
            if (!answered) _uiState.update { it.copy(statusBanner = t("Нет связи. Отправим сами, когда появится интернет.", "Байланыш жок. Интернет пайда болгондо өзүбүз жөнөтөбүз.")) }
            if (failed > 0) _uiState.update { it.copy(statusBanner = t("Нет связи с сервером. Попробуйте ещё раз.", "Сервер менен байланыш жок. Кайра аракет кылыңыз.")) }
            shareTripLocation()
        }
    }

    /** The next step for one passenger of the run: set off, arrived, boarded, delivered. */
    fun stepDriverTrip(ride: SharedRide) {
        com.example.util.Busy.launch(viewModelScope, "preorder:${ride.id}") {
            val res = when (ride.status) {
                RideStatus.BOOKED -> rides.setStatusAsDriver(ride.id, RideStatus.ASSIGNED)
                RideStatus.ASSIGNED -> rides.setArrived(ride.id)
                RideStatus.ARRIVED -> rides.setStatusAsDriver(ride.id, RideStatus.IN_PROGRESS)
                else -> rides.setStatusAsDriver(ride.id, RideStatus.COMPLETED)
            }
            if (res.isFailure) _uiState.update { it.copy(statusBanner = t("Нет связи с сервером. Попробуйте ещё раз.", "Сервер менен байланыш жок. Кайра аракет кылыңыз.")) }
        }
    }

    private var tripLocationJob: Job? = null

    /** Every passenger of a running trip sees where the car is. */
    private fun shareTripLocation() {
        if (tripLocationJob?.isActive == true) return
        tripLocationJob = viewModelScope.launch {
            var idle = 0
            while (idle < 6) {
                val active = com.example.data.model.SharedTrip.running(driverHistoryCache)
                    ?.let { com.example.data.model.SharedTrip.members(driverHistoryCache, it) }
                    ?.filter { it.status in RideStatus.ACTIVE }
                    .orEmpty()
                if (active.isEmpty()) idle++ else {
                    idle = 0
                    val gps = withTimeoutOrNull(8_000) {
                        runCatching { LocationAndVoiceHelper.fetchCurrentLocation(appContext, _uiState.value.selectedCity, withAddress = false) }.getOrNull()
                    }
                    // Without a signal there is only the middle of the city: the car is not there.
                    if (gps?.fromRealGps == true) active.forEach { rides.updateDriverLocation(it.id, gps.point.lat, gps.point.lng) }
                }
                delay(15_000)
            }
        }
    }

    // --- DRIVER APPLICATION ---

    // --- REGISTRATION (passenger: name and number; driver: passport, licence, car, photo check) ---

    private val payments by lazy { com.example.data.firebase.PaymentRepository(appContext) }
    private var qrSwitchJob: Job? = null

    fun requestTopupQr(amountSom: Int) {
        if (_uiState.value.qrTopupBusy) return
        _uiState.update { it.copy(qrTopupBusy = true) }
        viewModelScope.launch {
            val res = payments.createTopupLink(amountSom)
            _uiState.update {
                it.copy(
                    qrTopupBusy = false,
                    qrTopupLink = res.getOrNull(),
                    statusBanner = if (res.isSuccess) it.statusBanner
                    else t("QR пока недоступен. Пополните по номеру лицевого счёта.", "QR азырынча жеткиликсиз. Жеке эсептин номери менен толуктаңыз.")
                )
            }
        }
    }

    private var cardJob: Job? = null

    private fun watchPassengerCard() {
        cardJob?.cancel()
        cardJob = viewModelScope.launch {
            _uiState.update { it.copy(preferences = com.example.util.MyData.preferences(appContext)) }
            launch { payments.observeCardOn().collect { on -> _uiState.update { it.copy(cardPayOn = on) } } }
            val uid = Cloud.accounts.uid ?: return@launch
            payments.observeMyCards(uid).collect { cards ->
                val byCard = com.example.util.MyData.payByCard(appContext)
                _uiState.update { it.copy(myCards = cards, ridePayment = if (cards.isEmpty()) "CASH" else if (byCard) "CARD" else it.ridePayment) }
            }
        }
    }

    private fun openBankPage(rideId: String?) {
        viewModelScope.launch {
            payments.cardPage(rideId)
                .onSuccess { link ->
                    // The bank's page opens in a window over the app; the back button returns to KG Taxi.
                    appContext.openPage(link)
                }
                .onFailure { e -> _uiState.update { it.copy(statusBanner = e.message ?: t("Не получилось. Проверьте интернет.", "Болбой калды. Интернетти текшериңиз.")) } }
        }
    }

    fun linkCard() = openBankPage(null)

    fun payActiveRideByCard() {
        val id = passengerRideId ?: return
        if (_uiState.value.cardMask != null) chargeLinkedCard(id) else openBankPage(id)
    }

    fun selectCard(id: String) {
        viewModelScope.launch {
            if (payments.selectCard(id).isFailure) {
                _uiState.update { it.copy(statusBanner = t("Не получилось. Проверьте интернет.", "Болбой калды. Интернетти текшериңиз.")) }
            }
        }
    }

    /** Removes one card: the chosen one unless another is named. */
    fun unlinkCard(id: String? = _uiState.value.myCards.firstOrNull { it.active }?.id) {
        viewModelScope.launch {
            val res = payments.unbindCard(id)
            _uiState.update {
                it.copy(statusBanner = if (res.isSuccess) t("Карта отвязана", "Карта ажыратылды") else t("Не получилось. Проверьте интернет.", "Болбой калды. Интернетти текшериңиз."))
            }
        }
    }

    /** Money is taken as soon as the order is made; the server returns it if the order is cancelled. */
    private fun chargeLinkedCard(rideId: String) {
        viewModelScope.launch {
            val res = payments.payWithLinkedCard(rideId)
            val text = when (res.getOrNull()) {
                "moved", "settled" -> t("Оплачено с карты", "Картадан төлөндү")
                null -> res.exceptionOrNull()?.message ?: t("С карты снять не удалось. Оплата осталась наличными.", "Картадан алынган жок. Төлөм накталайча калды.")
                else -> t("Оплата проверяется. Водителю пока не платите, напишите в поддержку.", "Төлөм текшерилүүдө. Айдоочуга азырынча төлөбөй, колдоо кызматына жазыңыз.")
            }
            _uiState.update { it.copy(statusBanner = text) }
        }
    }

    fun closeTopupQr() = _uiState.update { it.copy(qrTopupLink = null) }

    fun requestCardPayout(amountSom: Int, phone: String) {
        if (_uiState.value.payoutBusy) return
        _uiState.update { it.copy(payoutBusy = true) }
        viewModelScope.launch {
            val res = payments.requestPayout(amountSom, phone, Uuid.random().toString())
            val text = when (res.getOrNull()) {
                "sent" -> t("Деньги отправлены: $amountSom сом", "Акча жөнөтүлдү: $amountSom сом")
                null -> res.exceptionOrNull()?.message ?: t("Не получилось. Проверьте интернет.", "Болбой калды. Интернетти текшериңиз.")
                else -> t("Перевод проверяется. Поддержка свяжется с вами.", "Которуу текшерилүүдө. Колдоо кызматы байланышат.")
            }
            _uiState.update { it.copy(payoutBusy = false, statusBanner = text) }
        }
    }

    /** Given at driver registration; people registered before get it the next time the app opens. */
    fun loadAccountNumber() {
        if (_uiState.value.driverAccountNo.isNotEmpty()) return
        viewModelScope.launch {
            rides.myAccountNumber()?.let { number -> _uiState.update { it.copy(driverAccountNo = number) } }
        }
    }

    fun refreshRegistration() {
        if (!_uiState.value.isSignedIn) return
        viewModelScope.launch {
            val info = registrationRepo.fetch()
            val byPhone = _uiState.value.signedInUid.let { it != null && it == themePrefs().getString("by_phone_uid", null) }
            // A driver let in without this form is not asked "Кто вы?": wait a moment for the role.
            if (AppKind.isDriver && info.type == null) kotlinx.coroutines.withTimeoutOrNull(5_000) { while (!rolesLoaded) delay(100) }
            // In KG Taxi somebody whose name and number are known is not asked either: on a new phone both come from the database.
            val known = !AppKind.isDriver && info.type == null && _uiState.value.signedInUid?.let { uid ->
                kotlinx.coroutines.withTimeoutOrNull(5_000) { while (!savedProfile.isJoined(uid)) delay(100) }
                dao.getProfileOnce()?.let { isOwnName(it.displayName) && com.example.ui.components.normalizeKgPhone(it.phone) != null }
            } == true
            // Restore the phone from registration if the local profile lost it.
            if (info.phone.isNotBlank()) {
                val saved = dao.getProfileOnce()
                if (saved != null && saved.phone.isBlank()) {
                    savedProfile.change { it.copy(phone = it.phone.ifBlank { info.phone }) }
                    sendProfile()
                }
            }
            _uiState.update {
                it.copy(
                    registration = info,
                    // First sign-in: ask who the user is.
                    registrationOpen = it.registrationOpen || (info.type == null && !byPhone && !known && !(AppKind.isDriver && (AppRole.DRIVER in it.allowedRoles || com.example.util.RegistrationDraft.load(appContext)["phoneDone"] == "true"))),
                    driverApplicationStatus = info.driverStatus ?: it.driverApplicationStatus
                )
            }
            if (info.driverStatus != null) loadAccountNumber()
        }
    }

    fun openRegistration(asDriver: Boolean) {
        if (asDriver && !AppKind.isDriver) {
            AppKind.openDriverApp(appContext)
            return
        }
        if (!_uiState.value.isSignedIn) {
            _uiState.update { it.copy(statusBanner = t("Сначала войдите через Google", "Адегенде Google аркылуу кириңиз")) }
            return
        }
        _uiState.update { it.copy(registrationOpen = true, registrationStartAsDriver = asDriver) }
    }

    fun closeRegistration() = _uiState.update { it.copy(registrationOpen = false, registrationStartAsDriver = false) }

    /** A passenger gives a name and a number, nothing else: both are kept in the profile. */
    fun registerPassenger(name: String, phone: String) {
        updateProfile { it.copy(displayName = name.trim(), phone = phone.trim()) }
        _uiState.update {
            it.copy(registrationOpen = false, role = AppRole.PASSENGER, statusBanner = t("Готово. Можно заказывать такси!", "Даяр. Такси буйрутма кылсаңыз болот!"))
        }
    }

    fun registerDriver(reg: com.example.data.firebase.DriverRegistration, photos: Map<com.example.data.firebase.RegPhoto, com.example.data.firebase.PhotoRef>) {
        _uiState.update { it.copy(registrationSending = true) }
        viewModelScope.launch {
            val encoded = mutableMapOf<com.example.data.firebase.RegPhoto, String>()
            for ((kind, uri) in photos) {
                val data = com.example.data.firebase.encodePhoto(appContext, uri)
                if (data == null) {
                    _uiState.update { it.copy(registrationSending = false, statusBanner = t("Не удалось прочитать фото «${kind.title}». Сфотографируйте ещё раз.", "«${kind.title}» сүрөтү окулбай калды. Кайра сүрөткө тартыңыз.")) }
                    return@launch
                }
                encoded[kind] = data
            }
            val res = registrationRepo.registerDriver(reg, encoded)
            res.onSuccess {
                com.example.util.RegistrationDraft.clear(appContext)
                updateProfile { p -> p.copy(displayName = reg.fullName.trim(), phone = reg.phone.trim()) }
                loadAccountNumber()
            }
            _uiState.update {
                it.copy(
                    registrationSending = false,
                    registrationOpen = res.isFailure,
                    registration = if (res.isSuccess) com.example.data.firebase.RegistrationInfo("driver", reg.fullName.trim(), "pending") else it.registration,
                    driverApplicationStatus = if (res.isSuccess) "pending" else it.driverApplicationStatus,
                    statusBanner = if (res.isSuccess) t("Заявка водителя отправлена. После проверки документов войдите в приложение «KG Driver».", "Айдоочунун арызы жөнөтүлдү. Документтер текшерилгенден кийин «KG Driver» тиркемесине кириңиз.") else t("Не удалось отправить. Проверьте интернет и попробуйте снова.", "Жөнөтүлбөй калды. Интернетти текшерип, кайра аракет кылыңыз.")
                )
            }
        }
    }

    // --- OWNER PANEL (role "admin") ---

    private fun startOwnerFeeds() {
        if (ownerJobs.isNotEmpty()) return
        val dayStart = momentOf(nowMillis()).let { millisOf(it.year, it.month, it.day) }
        // New ticket or driver application while the app is open: a notification, not only a number in the panel.
        ownerJobs += viewModelScope.launch {
            var seen: Set<String>? = null
            supportRepo.observeAll().collect { list ->
                _uiState.update { it.copy(supportTickets = list) }
                val fresh = seen?.let { old -> list.filter { it.status == "open" && it.id !in old } }.orEmpty()
                seen = list.map { it.id }.toSet()
                fresh.firstOrNull()?.let { tk ->
                    phoneJobs.postNotification(
                        "Новое обращение в поддержку" + if (fresh.size > 1) " (${fresh.size})" else "",
                        "${tk.name}: ${tk.text.take(140)}"
                    )
                }
            }
        }
        ownerJobs += viewModelScope.launch {
            var seen: Set<String>? = null
            ownerRepo.observeApplications().collect { list ->
                _uiState.update { it.copy(ownerApplications = list) }
                val fresh = seen?.let { old -> list.filter { it.status == "pending" && it.uid !in old } }.orEmpty()
                seen = list.map { it.uid }.toSet()
                fresh.firstOrNull()?.let { a ->
                    phoneJobs.postNotification(
                        "Новая заявка водителя" + if (fresh.size > 1) " (${fresh.size})" else "",
                        "${a.fullName} • ${a.city}. Проверьте документы в панели владельца."
                    )
                }
            }
        }
        ownerJobs += viewModelScope.launch {
            ownerRepo.observeDrivers().collect { list -> _uiState.update { it.copy(ownerDrivers = list) } }
        }
        ownerJobs += viewModelScope.launch {
            ownerRepo.observeBlockedDrivers().collect { list -> _uiState.update { it.copy(ownerBlockedDrivers = list) } }
        }
        ownerJobs += viewModelScope.launch {
            ownerRepo.observeRidesSince(dayStart).collect { st -> _uiState.update { it.copy(ownerToday = st) } }
        }
        startOwnerStats(_uiState.value.ownerStatsDays)
    }

    private var ownerStatsJob: Job? = null

    private fun startOwnerStats(days: Int) {
        ownerStatsJob?.cancel()
        val from = momentOf(nowMillis()).let { millisOf(it.year, it.month, it.day - (days - 1)) }
        ownerStatsJob = viewModelScope.launch {
            ownerRepo.observeRidesSince(from).collect { st -> _uiState.update { it.copy(ownerStats = st) } }
        }
    }

    fun setOwnerStatsDays(days: Int) {
        _uiState.update { it.copy(ownerStatsDays = days) }
        if (_uiState.value.isAdmin) startOwnerStats(days)
    }

    /** Saves the period's orders as a CSV table and opens "Поделиться" (Excel, Google Sheets, Telegram…). */
    fun exportOwnerCsv() {
        val s = _uiState.value
        val rows = s.ownerStats.rows
        if (rows.isEmpty()) {
            _uiState.update { it.copy(statusBanner = t("За этот период заказов нет", "Бул мезгилде буйрутма жок")) }
            return
        }
        viewModelScope.launch {
            val table = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                fun cell(v: String) = "\"" + v.replace("\"", "\"\"") + "\""
                val sb = StringBuilder("\uFEFF") // BOM so Excel opens Cyrillic correctly
                sb.append("Дата;Город;Откуда;Куда;Тариф;Цена, сом;Статус;Оплата;Пассажир;Водитель\n")
                rows.forEach { r ->
                    sb.append(listOf(
                        if (r.createdAtMillis > 0) formatDate(r.createdAtMillis, "dd.MM.yyyy HH:mm") else "",
                        r.city, r.from, r.to, r.tariff, r.priceSom.toString(), r.status, r.payment, r.passenger, r.driver
                    ).joinToString(";") { cell(it) }).append("\n")
                }
                // Totals per driver for the period: trips, money, commission owed to the service.
                val pct = s.appConfig.commissionPercent?.takeIf { it > 0 } ?: s.ownerBankConfig.commissionPercent
                sb.append("\n").append(cell("Итоги по водителям")).append("\n")
                sb.append("Водитель;Выполнено поездок;Отмен;Выручка, сом;Комиссия $pct%, сом\n")
                rows.filter { it.driver.isNotBlank() }.groupBy { it.driver }.toList()
                    .sortedByDescending { (_, list) -> list.filter { it.status == "COMPLETED" }.sumOf { it.priceSom } }
                    .forEach { (driver, list) ->
                        val done = list.filter { it.status == "COMPLETED" }
                        val revenue = done.sumOf { it.priceSom }
                        sb.append(listOf(
                            driver, done.size.toString(), list.count { it.status == "CANCELLED" }.toString(),
                            revenue.toString(), (revenue * pct / 100).toString()
                        ).joinToString(";") { cell(it) }).append("\n")
                    }
                sb.toString()
            }
            appContext.shareFile("kgtaxi_zakazy_${s.ownerStatsDays}d.csv", table, "Выгрузка заказов")
        }
    }

    private fun stopOwnerFeeds() {
        ownerJobs.forEach { it.cancel() }
        ownerJobs.clear()
    }

    fun loadApplicationPhotos(uid: String) {
        _uiState.update { it.copy(ownerPhotosUid = uid, ownerPhotos = emptyMap()) }
        viewModelScope.launch {
            val photos = ownerRepo.fetchPhotos(uid)
            _uiState.update { if (it.ownerPhotosUid == uid) it.copy(ownerPhotos = photos) else it }
        }
    }

    fun closeApplicationPhotos() = _uiState.update { it.copy(ownerPhotosUid = null, ownerPhotos = emptyMap()) }

    fun approveApplication(app: com.example.data.firebase.OwnerApplication) {
        viewModelScope.launch {
            val res = ownerRepo.approve(app)
            _uiState.update {
                it.copy(statusBanner = if (res.isSuccess) "${app.fullName}: водитель одобрен" else "Не удалось одобрить. Проверьте интернет.")
            }
        }
    }

    fun rejectApplication(uid: String, reason: String) {
        viewModelScope.launch {
            val res = ownerRepo.reject(uid, reason.ifBlank { "Документы не прошли проверку" })
            _uiState.update { it.copy(statusBanner = if (res.isSuccess) "Заявка отклонена" else t("Не удалось. Проверьте интернет.", "Ишке ашкан жок. Интернетти текшериңиз.")) }
        }
    }

    fun setDriverBlocked(uid: String, blocked: Boolean) {
        viewModelScope.launch {
            val res = ownerRepo.setBlocked(uid, blocked)
            _uiState.update {
                it.copy(statusBanner = if (res.isFailure) t("Не удалось. Проверьте интернет.", "Ишке ашкан жок. Интернетти текшериңиз.") else if (blocked) "Водитель заблокирован" else "Водитель разблокирован")
            }
        }
    }

    // --- OWNER SETTINGS (prices, commission, promo) ---

    /** An option the owner switched off must not stay applied to the next order. */
    private fun KgTaxiUiState.dropHiddenOptions(): KgTaxiUiState {
        fun off(key: String) = key in appConfig.hiddenOptions
        val opt = com.example.data.model.OrderOptions
        return copy(
            taxiScheduledMillis = if (off(opt.SCHEDULE)) null else taxiScheduledMillis,
            passengerComment = if (off(opt.COMMENT)) "" else passengerComment,
            pickupSpeed = if (off(opt.SPEED)) PickupSpeed.STANDARD else pickupSpeed,
            preferences = if (off(opt.PREFS)) RidePreferences() else preferences,
            bookingForOther = if (off(opt.OTHER)) false else bookingForOther,
            waypoints = if (off(opt.STOP)) emptyList() else waypoints
        )
    }

    private var taxJob: Job? = null
    private var parkJob: Job? = null
    private var parkMirrorJob: Job? = null
    private var driverParkPeriods: List<com.example.data.model.TaxPeriod> = emptyList()
    private val taxiParks by lazy { com.example.data.firebase.TaxiParkRepository(appContext) }
    private var newsJob: Job? = null
    private val announcementRepo by lazy { com.example.data.firebase.AnnouncementRepository(appContext) }
    private val newsPrefs by lazy { appContext.keyValues("kg_news") }

    private fun startAnnouncements() {
        newsJob?.cancel()
        _uiState.update { it.copy(announcementSeenMillis = newsPrefs.getLong("seen", 0L)) }
        newsJob = viewModelScope.launch {
            val uid = rides.currentUid
            val myPark = if (AppKind.isDriver && uid != null) taxiParks.parkId(uid) else kotlinx.coroutines.flow.flowOf("")
            kotlinx.coroutines.flow.combine(announcementRepo.observe(), myPark) { all, park ->
                com.example.data.model.Announcement.forPark(all, park)
            }.collect { list ->
                _uiState.update { it.copy(announcements = list) }
                val s = _uiState.value
                val news = com.example.data.model.Announcement.pick(list, AppKind.isDriver, s.selectedCity.name, s.announcementSeenMillis, nowMillis())
                if (news != null && news.createdAtMillis > newsPrefs.getLong("notified", 0L)) {
                    newsPrefs.edit().putLong("notified", news.createdAtMillis).apply()
                    val title = if (news.audience == "park") t("Объявление таксопарка", "Таксопарктын жарыясы") else t("Объявление KG Taxi", "KG Taxi жарыясы")
                    phoneJobs.postNotification(title, news.text)
                }
            }
        }
    }

    fun closeAnnouncement(createdAtMillis: Long) {
        newsPrefs.edit().putLong("seen", createdAtMillis).apply()
        _uiState.update { it.copy(announcementSeenMillis = createdAtMillis) }
    }

    private fun startAppConfig() {
        startAnnouncements()
        parkJob?.cancel()
        val uid = rides.currentUid
        if (AppKind.isDriver && uid != null) parkJob = viewModelScope.launch {
            taxiParks.observe(uid).collect { periods ->
                driverParkPeriods = periods
                recomputeDriverBalance()
            }
        }
        parkMirrorJob?.cancel()
        if (AppKind.isDriver && uid != null) parkMirrorJob = viewModelScope.launch {
            taxiParks.mirrorRides(uid, appContext.keyValues("kg_park_rides_$uid")).collect { }
        }
        taxJob?.cancel()
        taxJob = viewModelScope.launch {
            configRepo.observeTax().collect { periods ->
                _uiState.update { it.copy(taxPeriods = periods) }
                if (AppKind.isDriver) recomputeDriverBalance()
            }
        }
        if (AppKind.isDriver && qrSwitchJob == null) {
            qrSwitchJob = viewModelScope.launch {
                launch { payments.observeKeepSom().collect { som -> _uiState.update { it.copy(payoutKeepSom = som) } } }
                launch { payments.observePayoutOn().collect { on -> _uiState.update { it.copy(payoutOn = on) } } }
                payments.observeQrOn().collect { on -> _uiState.update { it.copy(qrTopupOn = on) } }
            }
        }
        if (!AppKind.isDriver) watchPassengerCard()
        configJob?.cancel()
        configJob = viewModelScope.launch {
            configRepo.observe().collect { cfg ->
                _uiState.update {
                    it.copy(
                        appConfig = cfg,
                        ownerBankConfig = cfg.commissionPercent?.let { pct -> it.ownerBankConfig.copy(commissionPercent = pct) } ?: it.ownerBankConfig
                    ).dropHiddenOptions()
                }
                if (driverHistoryLoaded) recomputeDriverBalance()
                refreshLiveRoadRoute()
            }
        }
    }

    fun saveAppConfig(config: com.example.data.firebase.AppConfig) {
        viewModelScope.launch {
            val res = configRepo.save(config)
            _uiState.update { it.copy(statusBanner = if (res.isSuccess) "Цены и промокод сохранены — у всех обновятся сразу" else t("Не удалось сохранить. Проверьте интернет.", "Сакталбай калды. Интернетти текшериңиз.")) }
        }
    }

    // --- DRIVER APPLICATION STATUS (approved / rejected) ---

    private fun watchDriverApplication() {
        applicationWatchJob?.cancel()
        applicationWatchJob = viewModelScope.launch {
            var last: String? = null
            appWatcher.observe().collect { (status, reason) ->
                val prev = last
                last = status
                if (prev == null || status == prev) return@collect
                if (status == "approved") {
                    refreshAllowedRoles()
                    _uiState.update {
                        it.copy(
                            registration = it.registration?.copy(driverStatus = "approved"),
                            driverApplicationStatus = "approved",
                            role = if (AppKind.isDriver) AppRole.DRIVER else it.role,
                            statusBanner = t("Вас одобрили! Вы водитель KG Taxi — откройте «KG Driver» и нажмите GO", "Сиз жактырылдыңыз! Сиз KG Taxi айдоочусусуз — «KG Driver» тиркемесин ачып, GO басыңыз")
                        )
                    }
                    phoneJobs.playCue(SoundCue.TRIP_COMPLETED, _uiState.value.soundEnabled)
                    phoneJobs.postNotification(t("Вас одобрили в KG Taxi", "KG Taxi сизди жактырды"), t("Откройте «KG Driver» и нажмите GO, чтобы выйти на линию.", "Линияга чыгуу үчүн «KG Driver» тиркемесин ачып, GO басыңыз."))
                } else if (status == "rejected") {
                    _uiState.update {
                        it.copy(
                            registration = it.registration?.copy(driverStatus = "rejected", rejectReason = reason),
                            driverApplicationStatus = "rejected",
                            statusBanner = t("Заявка водителя отклонена: ${reason ?: t("документы не прошли проверку", "документтер өткөн жок")}", "Айдоочунун арызы четке кагылды: ${reason ?: t("документы не прошли проверку", "документтер өткөн жок")}")
                        )
                    }
                    phoneJobs.postNotification(t("Заявка водителя отклонена", "Айдоочунун арызы четке кагылды"), reason ?: t("Документы не прошли проверку. Можно подать заново.", "Документтер текшерүүдөн өткөн жок. Кайра берсе болот."))
                }
            }
        }
    }

    // --- MY RIDES, SUPPORT, ACCOUNT DELETION ---

    // --- PASSENGER HOME MENU ---

    fun openPassengerOrder(service: ServiceType) {
        if (!_uiState.value.pickupConfirmed) locateMyGps()
        if (_uiState.value.serviceType != service) setServiceType(service)
        if (service == ServiceType.INTERCITY) { setIntercityDeparture(null); syncIntercityDestination() }
        _uiState.update { it.copy(passengerHome = false) }
    }

    /** Intercity pre-order: opens the intercity order with tomorrow 08:00 already chosen. */
    fun openPassengerPreorder() {
        if (_uiState.value.serviceType != ServiceType.INTERCITY) setServiceType(ServiceType.INTERCITY)
        setIntercityDeparture(com.example.util.departureMillis(1, 8))
        _uiState.update { it.copy(passengerHome = false) }
    }

    fun backToPassengerHome() = _uiState.update { it.copy(passengerHome = true) }

    fun setRidePayment(method: String) {
        if (method == "CARD" && (!_uiState.value.cardPayOn || _uiState.value.cardMask == null)) {
            _uiState.update { it.copy(statusBanner = t("Оплата картой появится после подключения платёжной системы", "Карта менен төлөө төлөм системасы туташкандан кийин чыгат")) }
            return
        }
        _uiState.update { it.copy(ridePayment = method) }
    }

    // --- PICKUP POINT (point A) ---

    fun openPickupDialog(open: Boolean) =
        _uiState.update { it.copy(pickupDialogOpen = open, pickupSearchQuery = "", pickupSearchResults = emptyList()) }

    private var pickupSearchJob: Job? = null

    fun setPickupSearchQuery(q: String) {
        _uiState.update { it.copy(pickupSearchQuery = q) }
        pickupSearchJob?.cancel()
        if (q.trim().length < 2) {
            _uiState.update { it.copy(pickupSearchResults = emptyList()) }
            return
        }
        pickupSearchJob = viewModelScope.launch {
            delay(380)
            val s = _uiState.value
            val live = KyrgyzstanRoutingClient.searchKyrgyzstanAddresses(
                query = q,
                cityName = s.selectedCity.name,
                offlineMode = s.offlineMode,
                cityCenter = s.selectedCity.center
            )
            val curated = KgGeoCatalog.cities.flatMap { it.landmarks }.filter {
                it.name.contains(q, ignoreCase = true) || it.address.contains(q, ignoreCase = true)
            }
            _uiState.update { it.copy(pickupSearchResults = (live + curated).distinctBy { p -> p.name }.take(8)) }
        }
    }

    fun setPickupFromPlace(place: KgPlace) {
        _uiState.update {
            it.copy(
                pickupPoint = place.point,
                pickupAddress = place.address.ifBlank { place.name },
                pickupConfirmed = true,
                pickupDialogOpen = false,
                pickupSearchQuery = "",
                pickupSearchResults = emptyList(),
                statusBanner = t("Точка подачи: ${place.name}", "Отургузуу чекити: ${place.name}")
            )
        }
        refreshLiveRoadRoute()
    }

    /** "My location" in the pickup dialog: GPS sets point A and the city. */
    fun usePickupMyLocation() {
        _uiState.update { it.copy(pickupDialogOpen = false) }
        // The passenger chose this point himself: it counts as confirmed.
        locateMyGps(confirm = true)
    }

    fun goToSavedAddress(label: String, address: String, home: Boolean) {
        if (address.isBlank()) {
            _uiState.update { it.copy(statusBanner = t("Укажите адрес «$label» в профиле", "Профилде «$label» дарегин көрсөтүңүз")) }
            return
        }
        if (_uiState.value.serviceType != ServiceType.TAXI) setServiceType(ServiceType.TAXI)
        selectSavedAddressQuick(label, address, home)
        _uiState.update { it.copy(passengerHome = false) }
    }

    /** Recent destination: keep the current pickup, set where to go. */
    fun goToRecentDestination(r: SharedRide) {
        if (_uiState.value.serviceType != ServiceType.TAXI) setServiceType(ServiceType.TAXI)
        _uiState.update {
            it.copy(
                passengerHome = false,
                dropoffAddress = r.dropoffAddress,
                dropoffPoint = GeoPoint(r.dropoffLat, r.dropoffLng)
            )
        }
        refreshLiveRoadRoute()
    }

    /** Puts the addresses of a past order back on the order screen. */
    fun repeatRide(r: SharedRide) {
        val city = if (cityFromGps) _uiState.value.selectedCity else KgGeoCatalog.cityByName(r.city)
        _uiState.update {
            it.copy(
                role = AppRole.PASSENGER,
                passengerHome = false,
                selectedCity = city,
                serviceType = when (r.serviceType) { "INTERCITY" -> ServiceType.INTERCITY; "FOOD" -> ServiceType.FOOD; else -> ServiceType.TAXI },
                pickupAddress = r.pickupAddress,
                pickupPoint = GeoPoint(r.pickupLat, r.pickupLng),
                dropoffAddress = r.dropoffAddress,
                dropoffPoint = GeoPoint(r.dropoffLat, r.dropoffLng),
                statusBanner = t("Маршрут повторён: ${r.pickupAddress} → ${r.dropoffAddress}", "Маршрут кайталанды: ${r.pickupAddress} → ${r.dropoffAddress}")
            )
        }
        refreshLiveRoadRoute()
    }

    /** The same trip the other way round: from where it ended back to where it started. */
    fun repeatRideReversed(r: SharedRide) = repeatRide(
        r.copy(
            pickupAddress = r.dropoffAddress, pickupLat = r.dropoffLat, pickupLng = r.dropoffLng,
            dropoffAddress = r.pickupAddress, dropoffLat = r.pickupLat, dropoffLng = r.pickupLng
        )
    )

    private val businessRepo by lazy { com.example.data.firebase.BusinessRequestRepository(appContext) }
    private var businessJob: kotlinx.coroutines.Job? = null

    fun watchBusinessRequest() {
        if (businessJob?.isActive == true) return
        businessJob = viewModelScope.launch {
            businessRepo.observeMine().collect { r -> _uiState.update { it.copy(businessRequest = r) } }
        }
    }

    fun submitBusinessRequest(company: String, inn: String, contact: String, phone: String) {
        viewModelScope.launch {
            val res = businessRepo.submit(company, inn, contact, phone)
            _uiState.update {
                it.copy(statusBanner = if (res.isSuccess) t("Заявка отправлена. Мы проверим её и ответим.", "Арыз жөнөтүлдү. Текшерип, жооп беребиз.") else t("Не удалось отправить. Проверьте поля и интернет.", "Жөнөтүлбөй калды. Талааларды жана интернетти текшериңиз."))
            }
        }
    }

    fun setTextScale(scale: Float) {
        appContext.keyValues("app_settings").edit().putFloat("text_scale", scale).apply()
        _uiState.update { it.copy(textScale = scale) }
    }

    fun loadTextScale() {
        val v = appContext.keyValues("app_settings").getFloat("text_scale", 1f)
        _uiState.update { it.copy(textScale = v) }
    }

    private var mySupportJob: kotlinx.coroutines.Job? = null
    private var threadJob: kotlinx.coroutines.Job? = null

    /** Starts following my own messages to support while the support page is open. */
    fun watchMySupport() {
        if (mySupportJob?.isActive == true) return
        mySupportJob = viewModelScope.launch {
            supportRepo.observeMine().collect { list -> _uiState.update { it.copy(mySupportTickets = list) } }
        }
    }

    fun openSupportThread(id: String?) {
        threadJob?.cancel()
        _uiState.update { it.copy(supportThread = emptyList()) }
        if (id == null) return
        threadJob = viewModelScope.launch {
            supportRepo.markSeen(id)
            supportRepo.observeThread(id).collect { lines -> _uiState.update { it.copy(supportThread = lines) } }
        }
    }

    fun sendSupportFollowUp(id: String, text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val res = supportRepo.sendFollowUp(id, text)
            if (res.isFailure) _uiState.update { it.copy(statusBanner = t("Не удалось отправить. Проверьте интернет.", "Жөнөтүлбөй калды. Интернетти текшериңиз.")) }
        }
    }

    fun sendSupportMessage(text: String, rideId: String?, topic: String? = null) {
        if (text.isBlank()) return
        _uiState.update { it.copy(supportSending = true) }
        viewModelScope.launch {
            val p = _uiState.value.profile
            val res = supportRepo.send(p.displayName, p.phone, text, rideId, topic)
            _uiState.update {
                it.copy(
                    supportSending = false,
                    statusBanner = if (res.isSuccess) t("Сообщение отправлено. Ответим в ближайшее время.", "Билдирүү жөнөтүлдү. Жакын арада жооп беребиз.") else t("Не удалось отправить. Проверьте интернет.", "Жөнөтүлбөй калды. Интернетти текшериңиз.")
                )
            }
        }
    }

    fun resolveSupportTicket(id: String) {
        viewModelScope.launch { supportRepo.resolve(id) }
    }

    fun deleteAccount() {
        if (_uiState.value.accountDeleting) return
        _uiState.update { it.copy(accountDeleting = true) }
        viewModelScope.launch {
            val res = deletionRepo.deleteEverything {
                if (_uiState.value.cardMask != null && payments.unbindCard().isFailure) {
                    t("Не получилось отвязать карту. Проверьте интернет и повторите.", "Картаны ажыратуу болбой калды. Интернетти текшерип, кайталаңыз.")
                } else null
            }
            if (res.isSuccess) {
                savedProfile.change { LocalProfileEntity() }
                docPrefs.edit().clear().apply()
                _uiState.update {
                    it.copy(
                        accountDeleting = false,
                        profile = LocalProfileEntity(),
                        osagoUntilMillis = null,
                        inspectionUntilMillis = null,
                        statusBanner = t("Аккаунт и данные удалены", "Аккаунт жана маалыматтар өчүрүлдү")
                    )
                }
                onUserSignedOut()
            } else {
                _uiState.update {
                    it.copy(accountDeleting = false, statusBanner = res.exceptionOrNull()?.message ?: t("Не удалось удалить аккаунт", "Аккаунт өчүрүлбөй калды"))
                }
            }
        }
    }

    // --- DRIVER DOCUMENTS: OSAGO / TECHNICAL INSPECTION ---

    fun loadDriverDocs() {
        val osago = docPrefs.getLong("osago", 0L).takeIf { it > 0 }
        val insp = docPrefs.getLong("inspection", 0L).takeIf { it > 0 }
        _uiState.update { it.copy(osagoUntilMillis = osago, inspectionUntilMillis = insp) }
        remindExpiringDocs()
    }

    fun setDriverDocDate(kind: String, millis: Long?) {
        docPrefs.edit().apply { if (millis == null) remove(kind) else putLong(kind, millis) }.apply()
        _uiState.update {
            if (kind == "osago") it.copy(osagoUntilMillis = millis) else it.copy(inspectionUntilMillis = millis)
        }
    }

    /** Notifies once a day when OSAGO or inspection ends within 14 days (or already ended). */
    private fun remindExpiringDocs() {
        val s = _uiState.value
        val now = nowMillis()
        val week = com.example.util.DocExpiry.WARN_DAYS * 24 * 60 * 60 * 1000L
        val today = now / (24 * 60 * 60 * 1000L)
        if (docPrefs.getLong("remindedDay", -1) == today) return
        val soon = listOfNotNull(
            s.osagoUntilMillis?.takeIf { it - now < week }?.let { "ОСАГО" },
            s.inspectionUntilMillis?.takeIf { it - now < week }?.let { "техосмотр" }
        )
        if (soon.isEmpty()) return
        docPrefs.edit().putLong("remindedDay", today).apply()
        val text = t("Скоро заканчивается: ${soon.joinToString(" и ")}. Продлите, чтобы работать без штрафов.", "Жакында бүтөт: ${soon.joinToString(" и ")}. Айып пулсуз иштөө үчүн узартыңыз.")
        _uiState.update { it.copy(statusBanner = text) }
        phoneJobs.postNotification(t("Документы водителя", "Айдоочунун документтери"), text, isHighPriority = false)
    }

    // --- APP UPDATES FROM THE WEBSITE ---

    fun checkForUpdate(manual: Boolean = false) {
        viewModelScope.launch {
            val info = phoneJobs.findUpdate()
            if (info != null) _uiState.update { it.copy(updateAvailable = info.copy(byHand = manual)) }
            else if (manual) _uiState.update { it.copy(statusBanner = t("У вас последняя версия.", "Сизде акыркы версия.")) }
        }
    }

    fun dismissUpdate() = _uiState.update { it.copy(updateAvailable = null, updateProgress = -1, updateError = null) }

    /** Downloads the new version and opens the installer (asks once for permission to install). */
    fun startUpdate() {
        val info = _uiState.value.updateAvailable ?: return
        if (!phoneJobs.canInstallUpdate()) {
            _uiState.update { it.copy(updateError = t("Разрешите ${AppKind.title} устанавливать обновления: включите переключатель и вернитесь назад.", "${AppKind.title} тиркемесине жаңыртууларды орнотууга уруксат бериңиз: которгучту күйгүзүп, артка кайтыңыз.")) }
            phoneJobs.askToInstallUpdates()
            return
        }
        if (phoneJobs.updateDownloaded()) {
            runCatching { phoneJobs.installUpdate() }
            return
        }
        _uiState.update { it.copy(updateProgress = 0, updateError = null) }
        viewModelScope.launch {
            val downloaded = phoneJobs.downloadUpdate(info) { p ->
                _uiState.update { it.copy(updateProgress = p) }
            }
            if (!downloaded) {
                _uiState.update { it.copy(updateProgress = -1, updateError = t("Не удалось скачать. Проверьте интернет и нажмите «Обновить» ещё раз.", "Жүктөлгөн жок. Интернетти текшерип, «Жаңыртуу» дагы бир жолу басыңыз.")) }
                return@launch
            }
            _uiState.update { it.copy(updateProgress = 100) }
            runCatching { phoneJobs.installUpdate() }
                .onFailure { _uiState.update { it.copy(updateError = t("Не удалось открыть установщик. Скачайте с сайта: mramantur-site.vercel.app/download.html", "Орнотуучу ачылган жок. Сайттан жүктөңүз: mramantur-site.vercel.app/download.html")) } }
        }
    }

    fun openDriverApplication() {
        if (FeatureFlags.REAL_RIDES) {
            openRegistration(asDriver = true)
            return
        }
        _uiState.update { it.copy(driverApplicationOpen = true) }
        viewModelScope.launch {
            val status = firestoreSync.fetchDriverApplicationStatus()
            _uiState.update { it.copy(driverApplicationStatus = status) }
        }
    }

    fun closeDriverApplication() = _uiState.update { it.copy(driverApplicationOpen = false) }

    fun submitDriverApplication(app: FirestoreSyncRepository.DriverApplication) {
        _uiState.update { it.copy(driverApplicationSending = true) }
        viewModelScope.launch {
            val res = firestoreSync.submitDriverApplication(app)
            if (res.isSuccess) loadAccountNumber()
            _uiState.update {
                it.copy(
                    driverApplicationSending = false,
                    driverApplicationStatus = if (res.isSuccess) "pending" else it.driverApplicationStatus,
                    driverApplicationOpen = res.isFailure,
                    statusBanner = if (res.isSuccess) t("Заявка отправлена. После проверки войдите в приложение «KG Driver».", "Арыз жөнөтүлдү. Текшерилгенден кийин «KG Driver» тиркемесине кириңиз.")
                    else t("Не удалось отправить заявку: проверьте поля и интернет.", "Арыз жөнөтүлбөй калды: талааларды жана интернетти текшериңиз.")
                )
            }
        }
    }

    // --- HEADER & GLOBAL SETTINGS ---

    /** Says why there are no orders yet; a sent application goes straight to its status. */
    fun offerDriverRegistration() {
        if (rolesLoaded && _uiState.value.registration?.driverStatus !in listOf("pending", "approved", "rejected")) {
            com.example.util.RegistrationDraft.askToRegister = true
        } else setRole(AppRole.DRIVER)
    }

    fun setRole(role: AppRole) {
        if (role == AppRole.DRIVER && !AppKind.isDriver) {
            AppKind.openDriverApp(appContext)
            return
        }
        val s = _uiState.value
        if (role in s.allowedRoles) {
            _uiState.update { it.copy(role = role) }
            if (FeatureFlags.REAL_RIDES) {
                if (role == AppRole.DISPATCHER) startDispatcherFeed() else stopDispatcherFeed()
            }
            return
        }
        val message = when {
            !s.isSignedIn -> t("Войдите в аккаунт, чтобы открыть этот режим.", "Бул режимди ачуу үчүн аккаунтка кириңиз.")
            !rolesLoaded -> {
                pendingRole = role
                t("Проверяем ваш аккаунт…", "Аккаунтуңуз текшерилүүдө…")
            }
            role == AppRole.DRIVER -> {
                openDriverApplication()
                return
            }
            else -> "Панель диспетчера доступна только сотрудникам KG Taxi."
        }
        _uiState.update { it.copy(statusBanner = message) }
    }

    /** Spoken hints are silent while the speaker icon in the header is off. */
    private fun voiceOn(): Boolean = _uiState.value.let { it.driverVoiceAnnounce && it.soundEnabled }

    fun cycleLanguage() {
        val next = when (_uiState.value.language) {
            AppLanguage.RU -> AppLanguage.KG
            AppLanguage.KG -> AppLanguage.EN
            AppLanguage.EN -> AppLanguage.RU
        }
        updateProfile { it.copy(language = next.code) }
    }

    fun setLanguage(lang: AppLanguage) = updateProfile { it.copy(language = lang.code) }

    private fun themePrefs() = appContext.keyValues("app_settings")

    private fun saveThemeMode(mode: AppThemeMode) = themePrefs().edit().putString("theme_mode", mode.name).apply()

    fun toggleDarkTheme() {
        val cur = _uiState.value
        val currentlyDark = when (cur.themeMode) {
            AppThemeMode.DARK -> true
            AppThemeMode.LIGHT -> false
            AppThemeMode.SUN -> com.example.util.SunTheme.isNight(cur.pickupPoint.lat, cur.pickupPoint.lng)
            AppThemeMode.SYSTEM -> cur.darkTheme
        }
        val nextDark = !currentlyDark
        saveThemeMode(if (nextDark) AppThemeMode.DARK else AppThemeMode.LIGHT)
        _uiState.update {
            it.copy(
                darkTheme = nextDark,
                themeMode = if (nextDark) AppThemeMode.DARK else AppThemeMode.LIGHT,
            )
        }
        updateProfile { it.copy(darkTheme = nextDark) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        saveThemeMode(mode)
        _uiState.update {
            it.copy(
                themeMode = mode,
                statusBanner = t("Тема приложения: ${mode.label}", "Тиркеменин темасы: ${mode.label}")
            )
        }
        if (mode == AppThemeMode.DARK || mode == AppThemeMode.LIGHT) {
            updateProfile { it.copy(darkTheme = mode == AppThemeMode.DARK) }
        }
    }

    fun setMapLayerStyle(style: MapLayerStyle) {
        _uiState.update {
            it.copy(
                mapLayerStyle = style,
                statusBanner = t("Слой карты: ${style.label}", "Картанын катмары: ${style.label}")
            )
        }
    }

    fun cycleMapLayerStyle() {
        val all = MapLayerStyle.entries
        val next = all[(all.indexOf(_uiState.value.mapLayerStyle) + 1) % all.size]
        setMapLayerStyle(next)
    }

    val canChooseMelody: Boolean get() = phoneJobs.canChooseMelody
    fun chooseMelody(kind: SoundKind) = phoneJobs.chooseMelody(kind)

    fun toggleSound() {
        val on = !_uiState.value.soundEnabled
        phoneJobs.setSoundOn(on)
        // Switching the sound off answers with a buzz: from now on this is how the app calls.
        if (!on) phoneJobs.buzz()
        updateProfile { it.copy(soundEnabled = on) }
    }

    fun clearBanner() = _uiState.update { it.copy(statusBanner = null) }

    /** The city is set only by GPS; a manual choice is not allowed. */
    fun selectCity(city: KgCity) {
        if (city.name == _uiState.value.selectedCity.name) return
        _uiState.update { it.copy(statusBanner = t("Город определяется автоматически по геолокации: ${it.selectedCity.name}", "Шаар жайгашкан жер боюнча автоматтык аныкталат: ${it.selectedCity.name}")) }
    }

    private fun applyCity(city: KgCity) {
        viewModelScope.launch { delay(300); syncPushToken() }
        val firstLandmark = city.landmarks.firstOrNull()
        val secondLandmark = city.landmarks.getOrNull(1) ?: firstLandmark
        _uiState.update {
            it.copy(
                selectedCity = city,
                pickupPoint = firstLandmark?.point ?: city.center,
                pickupAddress = firstLandmark?.address ?: "${city.streets.first()}, 1, ${city.name}",
                dropoffPoint = secondLandmark?.point ?: GeoPoint(city.center.lat + 0.015, city.center.lng + 0.015),
                dropoffAddress = secondLandmark?.address ?: "${city.streets.last()}, 24, ${city.name}"
            )
        }
        updateProfile { it.copy(preferredCity = city.name) }
        generateNearbyDrivers(city)
        generateDriverIncomingOrders(city)
        refreshLiveRoadRoute()
        refreshCityWeatherAndPasses()
    }

    fun toggleSurgeHeatmap() = _uiState.update { it.copy(showSurgeHeatmap = !it.showSurgeHeatmap) }

    fun toggleTrafficOverlay() {
        _uiState.update {
            val next = !it.showTrafficOverlay
            it.copy(
                showTrafficOverlay = next,
                statusBanner = if (next) t("Слой пробок включён (${it.selectedCity.name})", "Тыгын катмары күйгүзүлдү (${it.selectedCity.name})") else null
            )
        }
    }

    fun toggleMapPickTarget() {
        _uiState.update {
            val nextIsDropoff = !it.mapPickModeIsDropoff
            it.copy(
                mapPickModeIsDropoff = nextIsDropoff,
                statusBanner = if (nextIsDropoff) t("Нажмите карту для выбора Точки Б (куда)", "Б чекитин (кайда) тандоо үчүн картаны басыңыз") else t("Нажмите карту для выбора Точки А (подача)", "А чекитин (отургузуу) тандоо үчүн картаны басыңыз")
            )
        }
    }

    /** What the last road was asked for. */
    private var roadEnds: List<Any>? = null

    fun refreshLiveRoadRoute() {
        routeFetchJob?.cancel()
        // Until the new road comes, the old one must not give its length and price to other points.
        val ends = _uiState.value.let { listOf(it.pickupPoint, it.dropoffPoint, it.waypoints.map { w -> w.point }) }
        if (ends != roadEnds) {
            roadEnds = ends
            _uiState.update { it.copy(routePolyline = emptyList(), liveRouteDistanceKm = null, liveRouteDurationMin = null) }
        }
        routeFetchJob = viewModelScope.launch {
            delay(180)
            val s = _uiState.value
            // No destination yet: no route and no price to a made-up point.
            if (s.serviceType == ServiceType.TAXI && s.dropoffAddress.isBlank()) {
                _uiState.update { it.copy(routePolyline = emptyList(), liveRouteDistanceKm = null, liveRouteDurationMin = null) }
                return@launch
            }
            val result = KyrgyzstanRoutingClient.fetchRoadRoute(
                pickup = s.pickupPoint,
                dropoff = s.dropoffPoint,
                offlineMode = s.offlineMode,
                waypoints = s.waypoints.map { it.point }
            )
            _uiState.update {
                it.copy(
                    routePolyline = result.polyline,
                    liveRouteDistanceKm = result.distanceKm,
                    liveRouteDurationMin = result.durationMin,
                    routeFromOsrm = result.fromLiveOsrm
                )
            }
        }
    }

    fun addWaypoint(place: KgPlace) {
        if (_uiState.value.waypoints.size >= 2) {
            _uiState.update { it.copy(statusBanner = t("Максимум 2 промежуточные остановки", "Эң көп 2 аралык аялдама")) }
            return
        }
        if (_uiState.value.waypoints.any { it.id == place.id }) return
        _uiState.update {
            it.copy(
                waypoints = it.waypoints + place,
                statusBanner = t("Добавлена остановка: ${place.name} (+45 сом)", "Аялдама кошулду: ${place.name} (+45 сом)")
            )
        }
        refreshLiveRoadRoute()
    }

    fun removeWaypoint(placeId: String) {
        _uiState.update { it.copy(waypoints = it.waypoints.filterNot { w -> w.id == placeId }) }
        refreshLiveRoadRoute()
    }

    fun selectPickupSpot(spot: String?) {
        _uiState.update {
            it.copy(
                selectedPickupSpot = if (it.selectedPickupSpot == spot) null else spot,
                statusBanner = if (spot != null && it.selectedPickupSpot != spot) t("Точка встречи: $spot", "Жолугуу чекити: $spot") else null
            )
        }
    }

    fun setBookingForOther(enabled: Boolean, name: String, phone: String) {
        _uiState.update {
            it.copy(
                bookingForOther = enabled,
                recipientName = name.trim(),
                recipientPhone = phone.trim(),
                statusBanner = if (enabled && name.isNotBlank()) t("Заказ для получателя: ${name.trim()}", "Алуучу үчүн буйрутма: ${name.trim()}") else null
            )
        }
    }

    fun onMapTapPickPoint(point: GeoPoint, isDropoff: Boolean = _uiState.value.mapPickModeIsDropoff) {
        viewModelScope.launch {
            // A running order is changed only by "change the route", where the driver learns of it too.
            if (_uiState.value.activeRide != null) return@launch
            val city = _uiState.value.selectedCity
            // On bad internet the address comes late: an order made meanwhile must not go to the old place.
            val late = LocationAndVoiceHelper.knownAddress(point) == null
            if (late) {
                val near = KgGeoCatalog.placeWithoutStreet(city, point)
                _uiState.update {
                    if (isDropoff) it.copy(dropoffPoint = point, dropoffAddress = near)
                    else it.copy(pickupPoint = point, pickupAddress = near, pickupConfirmed = true)
                }
                refreshLiveRoadRoute()
            }
            val resolved = LocationAndVoiceHelper.reverseGeocode(appContext, city, point)
            // Ordered or chosen anew while the address was looked for.
            if (_uiState.value.let { it.activeRide != null || late && (if (isDropoff) it.dropoffPoint else it.pickupPoint) != point }) return@launch
            _uiState.update {
                if (isDropoff) {
                    it.copy(dropoffPoint = point, dropoffAddress = resolved, statusBanner = t("Точка Б: $resolved", "Б чекити: $resolved"))
                } else {
                    it.copy(pickupPoint = point, pickupAddress = resolved, pickupConfirmed = true, pickupDialogOpen = false, statusBanner = t("Подача (А): $resolved", "Отургузуу (А): $resolved"))
                }
            }
            refreshLiveRoadRoute()
        }
    }

    /** True once the city came from the phone's GPS: then nobody can change it by hand. */
    private var cityFromGps = false

    /** Detects the settlement by GPS (on start, when a driver goes on the line, on "Моё местоположение"). */
    fun detectCityByGps() {
        viewModelScope.launch {
            val res = LocationAndVoiceHelper.fetchCurrentLocation(appContext, _uiState.value.selectedCity, withAddress = false)
            if (!res.fromRealGps) return@launch
            cityFromGps = true
            val city = KgGeoCatalog.cityByName(res.matchedCityName)
            if (city.name != _uiState.value.selectedCity.name) applyCity(city)
        }
    }

    fun locateMyGps(confirm: Boolean = false) {
        viewModelScope.launch {
            val res = LocationAndVoiceHelper.fetchCurrentLocation(appContext, _uiState.value.selectedCity)
            // The driver goes to the place in the order: where the phone is now must not move it.
            if (!com.example.util.AppKind.isDriver && _uiState.value.activeRide != null) return@launch
            if (!res.fromRealGps && (confirm || _uiState.value.pickupConfirmed)) {
                // Without a signal there is only the middle of the city: it must not become the place where the driver comes.
                _uiState.update { it.copy(statusBanner = t("Не нашли, где вы. Включите геолокацию в телефоне.", "Сиз кайдасыз — таба алган жокпуз. Телефондо геолокацияны иштетиңиз.")) }
                return@launch
            }
            if (res.fromRealGps) cityFromGps = true
            val matchedCity = KgGeoCatalog.cityByName(res.matchedCityName)
            _uiState.update {
                it.copy(
                    selectedCity = matchedCity,
                    pickupPoint = res.point,
                    pickupAddress = res.address,
                    pickupConfirmed = res.fromRealGps,
                    // An old destination left in another city: clear it ("Куда едем?").
                    dropoffAddress = if (it.serviceType == ServiceType.TAXI && KgGeoCatalog.haversineKm(res.point, it.dropoffPoint) > 40.0) "" else it.dropoffAddress,
                    dropoffPoint = if (it.serviceType == ServiceType.TAXI && KgGeoCatalog.haversineKm(res.point, it.dropoffPoint) > 40.0) res.point else it.dropoffPoint,
                    // The pickup place is the passenger's. Over the driver's map the message only hid the turn.
                    statusBanner = if (com.example.util.AppKind.isDriver) it.statusBanner else if (res.fromRealGps) t("GPS определён: ${res.address}", "GPS аныкталды: ${res.address}") else t("Точка подачи (${matchedCity.name}): ${res.address}", "Отургузуу чекити (${matchedCity.name}): ${res.address}")
                )
            }
            refreshLiveRoadRoute()
        }
    }

    // --- SEARCH, FILTERS & SERVICES ---

    fun setSearchQuery(q: String) {
        _uiState.update { it.copy(searchQuery = q) }
        addressSearchJob?.cancel()
        if (q.trim().length < 2 || _uiState.value.offlineMode) {
            _uiState.update { it.copy(liveSearchResults = emptyList()) }
            return
        }
        addressSearchJob = viewModelScope.launch {
            delay(380)
            val live = KyrgyzstanRoutingClient.searchKyrgyzstanAddresses(
                query = q,
                cityName = _uiState.value.selectedCity.name,
                offlineMode = _uiState.value.offlineMode,
                cityCenter = _uiState.value.selectedCity.center
            )
            _uiState.update { it.copy(liveSearchResults = live) }
        }
    }

    /** Where exactly the driver should come (entrance, side of the street). Goes into the order. */
    /** What passengers see on the driver's intercity trips. */
    data class TripDriver(val name: String, val car: String, val plate: String, val phone: String)

    fun driverTripIdentity(): TripDriver {
        val s = _uiState.value
        return TripDriver(s.profile.displayName, s.driverCar, s.driverPlate, verifiedDriverPayPhone.ifBlank { s.profile.phone })
    }

    fun markPassengerChatSeen() = _uiState.update { it.copy(passengerChatSeen = it.driverChatMessages.size) }

    fun markDriverChatSeen() = _uiState.update { it.copy(driverChatSeen = it.driverActiveOrderMessages.size) }

    fun setPassengerComment(text: String) = _uiState.update { it.copy(passengerComment = text.take(80)) }

    fun setPickupNote(text: String) = _uiState.update { it.copy(selectedPickupSpot = text.take(80).ifBlank { null }) }

    fun setDestinationFromMap(point: GeoPoint) {
        viewModelScope.launch {
            // On bad internet the address comes late: an order made meanwhile must not go to the old place.
            if (LocationAndVoiceHelper.knownAddress(point) == null) {
                _uiState.update { it.copy(dropoffPoint = point, dropoffAddress = KgGeoCatalog.placeWithoutStreet(it.selectedCity, point)) }
                refreshLiveRoadRoute()
            }
            val address = LocationAndVoiceHelper.reverseGeocode(appContext, _uiState.value.selectedCity, point)
            if (_uiState.value.activeRide != null) return@launch
            _uiState.update { it.copy(dropoffPoint = point, dropoffAddress = address, searchQuery = "", liveSearchResults = emptyList()) }
            refreshLiveRoadRoute()
        }
    }

    /** Home or work marked on the map. */
    fun saveAddressFromMap(home: Boolean, point: GeoPoint) {
        viewModelScope.launch {
            val address = LocationAndVoiceHelper.reverseGeocode(appContext, _uiState.value.selectedCity, point)
            com.example.util.MyData.keepPlace(appContext, home, address, point)
            updateProfile { if (home) it.copy(homeAddress = address) else it.copy(workAddress = address) }
        }
    }

    /** Home or work typed by hand: the words are saved at once, their place on the map is looked up. */
    fun saveTypedAddress(home: Boolean, address: String) {
        updateProfile { if (home) it.copy(homeAddress = address) else it.copy(workAddress = address) }
        if (address.isBlank() || com.example.util.MyData.placeOf(appContext, home, address) != null) return
        viewModelScope.launch {
            val point = findAddress(address)
            if (point != null) com.example.util.MyData.keepPlace(appContext, home, address, point)
            else _uiState.update { it.copy(statusBanner = t("Адрес сохранён, но на карте его не нашли. Лучше укажите это место на карте.", "Дарек сакталды, бирок картадан табылган жок. Бул жерди картадан көрсөткөнүңүз жакшы.")) }
        }
    }

    /** Where this address is; null when the map does not know exactly it. A place is never guessed: the driver goes there. */
    private suspend fun findAddress(address: String): GeoPoint? {
        // "Дом: улица Токтогула, 259" and "Избранное • улица…" from earlier orders.
        val text = address.substringAfter(" • ").replace(Regex("^[^:,]{1,20}: "), "").trim()
        val s = _uiState.value
        s.selectedCity.landmarks.firstOrNull { text.startsWith(it.name, ignoreCase = true) }?.let { return it.point }
        val found = KyrgyzstanRoutingClient.searchKyrgyzstanAddresses(text, s.selectedCity.name, s.offlineMode, s.selectedCity.center)
        return KyrgyzstanRoutingClient.exactPlace(text, found)?.point
    }

    private var goToJob: kotlinx.coroutines.Job? = null

    /** Makes [address] the destination, shown as [shown]; while its place is unknown there is no destination. [home]: it is "Home" (true) or "Work" (false). */
    private fun goToAddress(address: String, shown: String, home: Boolean? = null) {
        goToJob?.cancel()
        home?.let { com.example.util.MyData.placeOf(appContext, it, address) }?.let { point ->
            _uiState.update { it.copy(dropoffAddress = shown, dropoffPoint = point) }
            refreshLiveRoadRoute()
            return
        }
        _uiState.update { it.copy(dropoffAddress = "", statusBanner = t("Ищем адрес…", "Дарек изделүүдө…")) }
        goToJob = viewModelScope.launch {
            val point = findAddress(address)
            // Another destination was chosen meanwhile.
            if (_uiState.value.dropoffAddress.isNotBlank()) return@launch
            if (point == null) {
                _uiState.update { it.copy(statusBanner = t("Не нашли на карте: $address. Выберите это место через поиск или на карте.", "Картадан табылган жок: $address. Бул жерди издөөдөн же картадан тандаңыз.")) }
                return@launch
            }
            if (home != null) com.example.util.MyData.keepPlace(appContext, home, address, point)
            _uiState.update { it.copy(dropoffAddress = shown, dropoffPoint = point, statusBanner = null) }
            refreshLiveRoadRoute()
        }
    }

    fun setRatingFilter(minRating: Double) = _uiState.update { it.copy(filterMinRating = minRating) }
    fun setPriceLevelFilter(maxLevel: Int) = _uiState.update { it.copy(filterMaxPriceLevel = maxLevel) }

    /** A street found by search repeats its name at the start of the address: say it once. */
    private fun placeLabel(name: String, address: String): String =
        if (address.startsWith(name, ignoreCase = true)) address else "$name • $address"

    fun selectDestinationPlace(place: KgPlace) {
        _uiState.update {
            it.copy(
                dropoffPoint = place.point,
                dropoffAddress = placeLabel(place.name, place.address),
                searchQuery = "",
                liveSearchResults = emptyList()
            )
        }
        refreshLiveRoadRoute()
    }

    fun selectSavedAddressQuick(label: String, address: String, home: Boolean) = goToAddress(address, "$label: $address", home)

    fun saveCurrentRouteOffline() {
        val s = _uiState.value
        val label = "Маршрут: ${s.pickupAddress.substringBefore(",")} → ${s.dropoffAddress.substringBefore(",")}"
        val entity = LocalSavedPlaceEntity(
            id = "offline_route_${nowMillis()}",
            label = label.take(44),
            address = s.dropoffAddress,
            city = s.selectedCity.name,
            lat = s.dropoffPoint.lat,
            lng = s.dropoffPoint.lng,
            category = "OFFLINE_ROUTE",
            rating = 5.0
        )
        viewModelScope.launch {
            dao.upsertSavedPlace(entity)
            if (s.isSignedIn) firestoreSync.syncSavedPlace(entity)
            _uiState.update { it.copy(statusBanner = t("Маршрут сохранён для офлайн-доступа", "Маршрут офлайн колдонуу үчүн сакталды")) }
        }
    }

    fun loadSavedPlaceToRoute(place: LocalSavedPlaceEntity) {
        val city = if (cityFromGps) _uiState.value.selectedCity else KgGeoCatalog.cityByName(place.city)
        val targetPoint = GeoPoint(place.lat, place.lng)
        _uiState.update {
            it.copy(
                selectedCity = city,
                dropoffPoint = targetPoint,
                dropoffAddress = "${place.label} • ${place.address}",
                statusBanner = t("Маршрут загружен: ${place.label}", "Маршрут жүктөлдү: ${place.label}")
            )
        }
        generateNearbyDrivers(city)
        refreshLiveRoadRoute()
    }

    fun setServiceType(type: ServiceType) {
        if (!FeatureFlags.isServiceEnabled(type)) {
            showComingSoon("Эта услуга")
            return
        }
        val before = _uiState.value
        _uiState.update { it.copy(serviceType = type, biddingActive = false) }
        if (type == ServiceType.INTERCITY) syncIntercityDestination()
        else if (before.serviceType == ServiceType.INTERCITY && before.dropoffAddress == before.selectedIntercityRoute.toCity) {
            // Back to a city ride: the far city is not a city address.
            _uiState.update { it.copy(dropoffAddress = "") }
            refreshLiveRoadRoute()
        }
    }

    /** Intercity: point B is the middle of the destination city, so the map and the route go there, not to an old city address. */
    private fun syncIntercityDestination() {
        val s = _uiState.value
        if (s.serviceType != ServiceType.INTERCITY) return
        val to = KgGeoCatalog.cityByName(s.selectedIntercityRoute.toCity).center
        if (s.dropoffPoint == to && s.dropoffAddress == s.selectedIntercityRoute.toCity) return
        _uiState.update { it.copy(dropoffPoint = to, dropoffAddress = s.selectedIntercityRoute.toCity) }
        refreshLiveRoadRoute()
    }

    /** Banner for features that are switched off in [FeatureFlags]. */
    /** A short message at the top of the screen. */
    fun say(message: String) = _uiState.update { it.copy(statusBanner = message) }

    fun showComingSoon(featureName: String) {
        _uiState.update { it.copy(statusBanner = t("$featureName скоро появится в KG Taxi.", "$featureName жакында KG Taxi'де чыгат.")) }
    }

    fun selectTariff(tariffId: String) {
        if (tariffId !in FeatureFlags.ENABLED_TARIFF_IDS) {
            showComingSoon("Этот тариф")
            return
        }
        _uiState.update { it.copy(selectedTariffId = tariffId) }
        // Adaptive UI learning: remember frequently used tariff
        val profile = _uiState.value.profile
        val counts = profile.tariffUsageCounts.split(",")
            .mapNotNull { entry ->
                val parts = entry.split(":")
                if (parts.size == 2) parts[0] to (parts[1].toIntOrNull() ?: 0) else null
            }.toMap().toMutableMap()
        counts[tariffId] = (counts[tariffId] ?: 0) + 1
        val top = counts.maxByOrNull { it.value }?.key ?: tariffId
        val serialized = counts.entries.joinToString(",") { "${it.key}:${it.value}" }
        updateProfile { it.copy(preferredTariffId = top, tariffUsageCounts = serialized) }
    }

    fun setPickupSpeed(speed: PickupSpeed) {
        _uiState.update { it.copy(pickupSpeed = speed) }
    }

    fun updatePreferences(transform: (RidePreferences) -> RidePreferences) {
        _uiState.update { it.copy(preferences = transform(it.preferences)) }
        com.example.util.MyData.savePreferences(appContext, _uiState.value.preferences)
    }

    fun setPromoInput(code: String) = _uiState.update { it.copy(promoCodeInput = code) }

    fun applyPromoCode() {
        val s0 = _uiState.value
        val code = s0.promoCodeInput.trim().uppercase()
        val cfg = s0.appConfig
        val firstRide = s0.passengerRides.none { it.status == RideStatus.COMPLETED }
        // A friend's invite code (KG…): checked online, works only for the first ride.
        val ownPromo = cfg.promoActive && cfg.promoCode.isNotBlank() && code == cfg.promoCode.uppercase()
        if (!ownPromo && code.startsWith("KG") && code.length in 6..12) {
            viewModelScope.launch {
                val owner = referralRepo.ownerOf(code)
                val me = _uiState.value.signedInUid
                val p = when {
                    owner == null -> -1
                    owner == me -> -3
                    !firstRide -> -2
                    else -> cfg.referralPercent
                }
                if (p > 0) rememberPromo(code)
                _uiState.update {
                    it.copy(
                        appliedPromoPercent = p.coerceAtLeast(0),
                        appliedPromoCode = if (p > 0) code else "",
                        statusBanner = when (p) {
                            -1 -> t("Такого кода нет", "Мындай код жок")
                            -2 -> t("Код друга действует только на первую поездку", "Досунун коду биринчи сапарга гана жарайт")
                            -3 -> t("Это ваш код — отправьте его друзьям", "Бул сиздин код — аны досторуңузга жөнөтүңүз")
                            else -> t("Код друга применён: −$p%", "Досунун коду колдонулду: −$p%")
                        }
                    )
                }
            }
            return
        }
        val pct = when {
            code.isBlank() -> 0
            !ownPromo -> -1
            !firstRide -> -2
            else -> cfg.promoPercent
        }
        if (pct > 0) rememberPromo(code)
        _uiState.update {
            it.copy(
                appliedPromoPercent = pct.coerceAtLeast(0),
                appliedPromoCode = if (pct > 0) code else "",
                statusBanner = when (pct) {
                    -1 -> t("Такого промокода нет", "Мындай промокод жок")
                    -2 -> t("Промокод действует только на первую поездку", "Промокод биринчи сапарга гана жарайт")
                    0 -> t("Введите промокод", "Промокод киргизиңиз")
                    else -> t("Промокод $code применён: −$pct%", "$code промокоду колдонулду: −$pct%")
                }
            )
        }
    }

    private fun promoPrefs() = appContext.keyValues("app_settings")

    /** Keeps the last codes that worked, newest first: "CODE|date". */
    private fun rememberPromo(code: String) {
        val date = formatDate(nowMillis(), "d MMM", english = false)
        val list = (listOf("$code|$date") + loadPromoHistoryRaw().filterNot { it.startsWith("$code|") }).take(5)
        promoPrefs().edit().putString("promo_history", list.joinToString(";")).apply()
        _uiState.update { it.copy(promoHistory = list) }
    }

    private fun loadPromoHistoryRaw(): List<String> =
        promoPrefs().getString("promo_history", "").orEmpty().split(";").filter { it.contains("|") }

    fun loadPromoHistory() = _uiState.update { it.copy(promoHistory = loadPromoHistoryRaw()) }

    fun toggleUseBonusPoints() = _uiState.update { it.copy(useBonusPoints = !it.useBonusPoints) }
    fun setSplitCount(count: Int) = _uiState.update { it.copy(splitCount = count.coerceIn(1, 4)) }
    fun setReserveSchedule(timeLabel: String?, flight: FlightInfo?) {
        _uiState.update {
            val drop = when (flight?.airport) {
                "FRU" -> "Аэропорт Манас (FRU) • Рейс ${flight.code}"
                "OSS" -> "Аэропорт Ош (OSS) • Рейс ${flight.code}"
                else -> it.dropoffAddress
            }
            it.copy(
                reserveTimeLabel = timeLabel,
                selectedFlight = flight,
                dropoffAddress = drop,
                statusBanner = if (timeLabel != null) t("Reserve: подача запланирована на $timeLabel", "Reserve: берүү $timeLabel убактысына пландалды") else null
            )
        }
    }

    // --- BIDDING ("ПРЕДЛОЖИТЬ СВОЮ ЦЕНУ") ---

    fun startBidding(offerSom: Int) {
        if (FeatureFlags.REAL_RIDES) {
            // "Offer your price": the order goes to drivers with the passenger's price; no made-up bids.
            val base = _uiState.value.priceBreakdown.finalTotalSom
            requestRealRide(offerSom.coerceIn(max(60, (base * 0.6).roundToInt()), minOf(base * 10, 100_000)))
            return
        }
        val base = _uiState.value.priceBreakdown.finalTotalSom
        val safeOffer = offerSom.coerceIn(max(60, (base * 0.6).roundToInt()), base * 2)
        val offers = listOf(
            DriverBidOffer("bid1", "Эрмек С.", "Hyundai Sonata (белый)", "01KG 412 ABC", 4.95, 4, safeOffer),
            DriverBidOffer("bid2", "Азамат Ж.", "Toyota Camry 55 (чёрный)", "01KG 889 KGA", 4.91, 3, safeOffer + 25),
            DriverBidOffer("bid3", "Айгуль М.", "BYD Qin Plus EV", "01KG 305 EV", 4.98, 5, safeOffer + 15)
        )
        _uiState.update { it.copy(biddingActive = true, userBidSom = safeOffer, bidOffers = offers) }
    }

    fun closeBidding() = _uiState.update { it.copy(biddingActive = false, bidOffers = emptyList()) }

    fun acceptBidOffer(offer: DriverBidOffer) {
        _uiState.update { it.copy(biddingActive = false, bidOffers = emptyList()) }
        requestOrder(customPriceSom = offer.offeredPriceSom, forcedDriver = offer.driverName to "${offer.carModel} • ${offer.plateNumber}")
    }

    // --- HOURLY / COURIER / CARGO / INTERCITY / FOOD ---

    fun setHourlyHours(hours: Int) = _uiState.update { it.copy(hourlyHours = hours.coerceIn(1, 12), selectedExcursion = null) }
    fun selectExcursion(preset: ExcursionPreset) {
        _uiState.update {
            it.copy(selectedExcursion = preset, hourlyHours = preset.hours, dropoffPoint = preset.destination, dropoffAddress = preset.title)
        }
        refreshLiveRoadRoute()
    }

    fun setCourierDetails(recipient: String, comment: String) =
        _uiState.update { it.copy(courierRecipient = recipient, courierComment = comment) }

    fun setCargoOptions(vehicle: String, loaders: Int) =
        _uiState.update { it.copy(cargoVehicle = vehicle, cargoLoaders = loaders.coerceIn(0, 4)) }

    fun selectIntercityRoute(route: IntercityRoute) {
        if (com.example.data.model.pickupTown(_uiState.value.pickupPoint) != route.fromCity) {
            val start = com.example.data.model.KgSettlements.byName(route.fromCity)?.point ?: KgGeoCatalog.cityByName(route.fromCity).center
            _uiState.update { it.copy(pickupPoint = start, pickupAddress = route.fromCity, pickupConfirmed = false) }
        }
        _uiState.update {
            it.copy(
                selectedIntercityRoute = route,
                occupiedIntercitySeats = emptySet(),
                selectedIntercitySeats = it.selectedIntercitySeats.ifEmpty { setOf(2) },
                intercityOptions = it.intercityOptions.copy(ownPriceSom = null)
            )
        }
        syncIntercityDestination()
    }

    fun selectIntercityScheduledTrip(trip: IntercityScheduledTrip) {
        val firstFree = (1..7).firstOrNull { it !in trip.occupiedSeats } ?: 2
        _uiState.update {
            it.copy(
                occupiedIntercitySeats = trip.occupiedSeats,
                selectedIntercitySeats = setOf(firstFree),
                statusBanner = t("Выбран рейс ${trip.departureTime} • ${trip.driverName} (${trip.carModel})", "Рейс тандалды ${trip.departureTime} • ${trip.driverName} (${trip.carModel})")
            )
        }
    }

    /** Car, seats or whole cabin, own price and wishes: keeps the seats and the price consistent with each other. */
    fun updateIntercityOptions(change: (com.example.data.model.IntercityOptions) -> com.example.data.model.IntercityOptions) {
        _uiState.update { st ->
            var o = change(st.intercityOptions)
            if (o.wholeCabin && st.occupiedIntercitySeats.isNotEmpty()) o = o.copy(wholeCabin = false)
            o = o.copy(people = o.people.coerceIn(1, o.capacity), luggage = o.luggage.coerceIn(0, 9))
            val old = st.intercityOptions
            val seats = when {
                o.wholeCabin -> o.allSeats()
                old.wholeCabin -> setOf(2)
                else -> st.selectedIntercitySeats.filter { it <= o.capacity }.toSet().ifEmpty { setOf(2) }
            }
            // A price for another car or mode would be wrong: back to the recommended one.
            if (o.wholeCabin != old.wholeCabin || o.car7 != old.car7) o = o.copy(ownPriceSom = null)
            st.copy(intercityOptions = o, selectedIntercitySeats = seats)
        }
    }

    /** The "- 2 +" counter: seats and people are the same number when seats are booked one by one. */
    fun setIntercitySeatCount(count: Int) {
        _uiState.update { st ->
            val o = st.intercityOptions
            if (o.wholeCabin) return@update st
            val order = (2..o.capacity).toList() + 1
            val chosen = st.selectedIntercitySeats.toMutableList()
            val target = count.coerceIn(1, o.capacity - st.occupiedIntercitySeats.size)
            while (chosen.size > target) chosen.remove(chosen.maxOrNull()!!)
            for (seat in order) { if (chosen.size >= target) break; if (seat !in chosen && seat !in st.occupiedIntercitySeats) chosen.add(seat) }
            st.copy(selectedIntercitySeats = chosen.toSet())
        }
    }

    fun toggleIntercitySeat(seatNumber: Int) {
        if (seatNumber in _uiState.value.occupiedIntercitySeats || _uiState.value.intercityOptions.wholeCabin) return
        _uiState.update { state ->
            val next = state.selectedIntercitySeats.toMutableSet()
            if (seatNumber in next && next.size > 1) next.remove(seatNumber) else next.add(seatNumber)
            state.copy(selectedIntercitySeats = next)
        }
    }

    fun selectFoodVenue(venueId: String) = _uiState.update { it.copy(selectedVenueId = venueId) }

    fun addFoodToCart(venue: FoodVenue, item: FoodMenuItem) {
        _uiState.update { state ->
            val current = state.foodCart.toMutableList()
            val idx = current.indexOfFirst { it.item.id == item.id }
            if (idx >= 0) {
                current[idx] = current[idx].copy(quantity = current[idx].quantity + 1)
            } else {
                current += FoodCartEntry(venue.id, venue.name, item, 1)
            }
            state.copy(foodCart = current)
        }
    }

    fun removeFoodFromCart(itemId: String) {
        _uiState.update { state ->
            val current = state.foodCart.mapNotNull { entry ->
                if (entry.item.id != itemId) entry
                else if (entry.quantity > 1) entry.copy(quantity = entry.quantity - 1) else null
            }
            state.copy(foodCart = current)
        }
    }

    // --- ORDER LIFECYCLE, IN-TRIP EDIT, RIDECHECK & POST-TRIP ---

    fun requestOrder(customPriceSom: Int? = null, forcedDriver: Pair<String, String>? = null) {
        if (FeatureFlags.REAL_RIDES) {
            requestRealRide(customPriceSom)
            return
        }
        val s = _uiState.value
        val price = customPriceSom ?: s.priceBreakdown.finalTotalSom
        val tripId = "trip_${nowMillis()}"
        val pin = (1000 + Random.nextInt(9000)).toString()
        val isLady = s.serviceType == ServiceType.TAXI && s.selectedTariff.ladyOnly
        val isSober = s.serviceType == ServiceType.TAXI && s.selectedTariff.soberDriver
        val preferredFav = s.favoriteDrivers.firstOrNull { it !in s.blockedDrivers }
        val (driverName, driverCar) = forcedDriver ?: if (isLady) {
            "Айпери К." to "Kia K5 (белый) • 01KG 521 LDK"
        } else if (isSober) {
            "Руслан А. (Перегон)" to "Ваш автомобиль • Стаж 12 лет"
        } else if (s.serviceType == ServiceType.TAXI && s.selectedTariff.ecoGreen) {
            "Тимур Б." to "BYD Song Plus EV • 01KG 901 EV"
        } else if (preferredFav != null) {
            preferredFav to "Toyota Camry 70 (Избранный ★) • 01KG 707 VIP"
        } else {
            val fallbackName = if ("Нурлан Т." in s.blockedDrivers) "Эрмек С." else "Нурлан Т."
            fallbackName to "Toyota Camry 70 • 01KG 777 KGT"
        }

        val tariffLabel = when (s.serviceType) {
            ServiceType.TAXI -> s.selectedTariff.nameRu
            ServiceType.HOURLY -> s.selectedExcursion?.title ?: "Почасовая (${s.hourlyHours} ч)"
            ServiceType.COURIER -> "Курьер от двери до двери"
            ServiceType.CARGO -> s.cargoVehicle
            ServiceType.INTERCITY -> "${s.selectedIntercityRoute.fromCity} → ${s.selectedIntercityRoute.toCity} (места ${s.selectedIntercitySeats.sorted().joinToString()})"
            ServiceType.FOOD -> s.foodCart.firstOrNull()?.venueName ?: "Доставка еды KG"
        }

        val dropLabel = when (s.serviceType) {
            ServiceType.INTERCITY -> s.selectedIntercityRoute.toCity
            ServiceType.FOOD -> s.pickupAddress
            else -> s.dropoffAddress
        }

        val ride = ActiveRideState(
            tripId = tripId,
            serviceType = s.serviceType,
            tariffName = tariffLabel,
            city = s.selectedCity.name,
            pickupAddress = s.pickupAddress,
            dropoffAddress = dropLabel,
            pickupPoint = s.pickupPoint,
            dropoffPoint = s.dropoffPoint,
            distanceKm = s.routeDistanceKm,
            durationMin = s.routeDurationMin,
            totalPriceSom = price,
            paymentMethod = if (FeatureFlags.ONLINE_PAYMENTS) PaymentMethod.fromCode(s.profile.paymentMethod) else PaymentMethod.CASH,
            status = TripStatus.SEARCHING,
            driverName = driverName,
            driverCar = driverCar,
            driverRating = 4.96,
            driverEtaMin = 4,
            safetyPin = pin,
            progress = 0f,
            businessTrip = s.profile.businessProfileActive,
            splitCount = s.splitCount,
            scheduledLabel = s.reserveTimeLabel,
            pickupSpotNote = s.selectedPickupSpot,
            recipientName = if (s.bookingForOther) s.recipientName.ifBlank { "Гость" } else null,
            recipientPhone = if (s.bookingForOther) s.recipientPhone else null,
            waypoints = s.waypoints,
            waitingSeconds = 0,
            meetAndGreetSignText = if (s.meetAndGreetEnabled) s.meetAndGreetSignText.ifBlank { s.profile.displayName } else null,
            courierParcelPhotoUri = if (s.serviceType == ServiceType.COURIER) s.courierParcelPhotoUri else null
        )

        val welcomeDriverMsg = DriverChatMessage(
            id = "chat_init_$tripId",
            fromPassenger = false,
            originalText = if (s.selectedPickupSpot != null) {
                "Салам! Выезжаю к точке «${s.selectedPickupSpot}». Буду через ~4 мин."
            } else {
                "Салам! Заказ принял, уже еду к точке подачи."
            }
        )

        _uiState.update {
            it.copy(
                activeRide = ride,
                driverChatMessages = listOf(welcomeDriverMsg),
                foodCart = if (s.serviceType == ServiceType.FOOD) emptyList() else it.foodCart
            )
        }
        runRideSimulation(ride)
    }

    private fun runRideSimulation(initialRide: ActiveRideState) {
        rideSimulationJob?.cancel()
        rideSimulationJob = viewModelScope.launch {
            delay(1800)
            // Assigned
            phoneJobs.playCue(SoundCue.DRIVER_ASSIGNED, _uiState.value.soundEnabled)
            phoneJobs.postNotification(
                t("Водитель назначен — ${initialRide.driverName}", "Айдоочу дайындалды — ${initialRide.driverName}"),
                "${initialRide.driverCar} • PIN: ${initialRide.safetyPin}"
            )
            _uiState.update { state ->
                state.activeRide?.let { r ->
                    state.copy(activeRide = r.copy(status = TripStatus.ASSIGNED, progress = 0.12f, driverEtaMin = 3))
                } ?: state
            }

            delay(2800)
            // Arrived
            phoneJobs.playCue(SoundCue.DRIVER_ARRIVED, _uiState.value.soundEnabled)
            phoneJobs.postNotification(
                t("Автомобиль подан!", "Унаа келди!"),
                t("Назовите водителю PIN ${initialRide.safetyPin}", "Айдоочуга PIN ${initialRide.safetyPin} айтыңыз")
            )
            _uiState.update { state ->
                state.activeRide?.let { r ->
                    state.copy(activeRide = r.copy(status = TripStatus.ARRIVED, progress = 0.25f, driverEtaMin = 0, waitingSeconds = 1))
                } ?: state
            }

            // Live free-waiting countdown ticks while driver waits at pickup
            repeat(5) { tick ->
                delay(1000)
                _uiState.update { state ->
                    state.activeRide?.let { r ->
                        if (r.status == TripStatus.ARRIVED) {
                            state.copy(activeRide = r.copy(waitingSeconds = tick + 2))
                        } else state
                    } ?: state
                }
            }
            // In progress
            _uiState.update { state ->
                state.activeRide?.let { r ->
                    state.copy(activeRide = r.copy(status = TripStatus.IN_PROGRESS, progress = 0.45f))
                } ?: state
            }

            // Animate progress smoothly + trigger RideCheck safety prompt midway
            val steps = listOf(0.60f, 0.72f, 0.88f, 1.0f)
            steps.forEachIndexed { idx, p ->
                delay(2400)
                if (idx == 1) {
                    phoneJobs.playCue(SoundCue.RIDE_CHECK_ALERT, _uiState.value.soundEnabled)
                }
                _uiState.update { state ->
                    state.activeRide?.let { r ->
                        state.copy(activeRide = r.copy(progress = p, rideCheckAlert = idx == 1 || r.rideCheckAlert))
                    } ?: state
                }
            }
            completeActiveRide()
        }
    }

    fun dismissRideCheck() {
        _uiState.update { state ->
            state.activeRide?.let { r -> state.copy(activeRide = r.copy(rideCheckAlert = false)) } ?: state
        }
    }

    fun editDestinationInTrip(newAddress: String) {
        viewModelScope.launch {
            val point = findAddress(newAddress)
            if (point != null) editDestinationInTrip(newAddress, point)
            else _uiState.update { it.copy(statusBanner = t("Не нашли на карте: $newAddress. Выберите это место через поиск или на карте.", "Картадан табылган жок: $newAddress. Бул жерди издөөдөн же картадан тандаңыз.")) }
        }
    }

    fun editDestinationInTrip(newAddress: String, pt: GeoPoint) {
        _uiState.update { state ->
            val r = state.activeRide ?: return@update state
            val newDist = KgGeoCatalog.haversineKm(r.pickupPoint, pt)
            val newDur = KgGeoCatalog.estimateDurationMin(newDist)
            val updatedPrice = max(r.totalPriceSom, (newDist * 26 + 110).roundToInt())
            phoneJobs.postNotification(
                t("Маршрут обновлён в поездке", "Сапардагы маршрут жаңыртылды"),
                t("Новый адрес: $newAddress ($updatedPrice сом)", "Жаңы дарек: $newAddress ($updatedPrice сом)")
            )
            state.copy(
                dropoffAddress = newAddress,
                dropoffPoint = pt,
                activeRide = r.copy(
                    dropoffAddress = newAddress,
                    dropoffPoint = pt,
                    distanceKm = newDist,
                    durationMin = newDur,
                    totalPriceSom = updatedPrice
                ),
                statusBanner = t("Адрес назначения обновлён: $newAddress", "Бара турган дарек жаңыртылды: $newAddress")
            )
        }
        refreshLiveRoadRoute()
    }

    /** No driver for a while: offer a higher price to drivers (same order, new price). */
    fun raiseSearchingPrice(newPrice: Int) {
        val ride = _uiState.value.activeRide ?: return
        val id = passengerRideId ?: return
        if (ride.status != TripStatus.SEARCHING || newPrice <= ride.totalPriceSom) return
        viewModelScope.launch {
            rides.raisePrice(id, newPrice).fold(
                {
                    _uiState.update { st ->
                        st.copy(
                            activeRide = st.activeRide?.copy(totalPriceSom = newPrice),
                            statusBanner = t("Новая цена $newPrice сом отправлена водителям", "Жаңы баа $newPrice сом айдоочуларга жөнөтүлдү")
                        )
                    }
                },
                { e -> _uiState.update { it.copy(statusBanner = t("Не удалось поднять цену: ${e.message ?: t("нет интернета", "интернет жок")}", "Бааны көтөрүү мүмкүн болгон жок: ${e.message ?: t("нет интернета", "интернет жок")}")) } }
            )
        }
    }

    /** Cash or transfer to the driver. Once the trip has started it can only be switched to a transfer. */
    fun setActiveRidePayment(transfer: Boolean) {
        val ride = _uiState.value.activeRide ?: return
        if (!transfer && ride.status == TripStatus.IN_PROGRESS) {
            _uiState.update { it.copy(statusBanner = t("Поездка уже идёт: сменить карту на наличные нельзя.", "Сапар башталды: которууну накталайга алмаштырууга болбойт.")) }
            return
        }
        val method = if (transfer) PaymentMethod.MBANK else PaymentMethod.CASH
        val realId = passengerRideId
        if (realId == null) {
            _uiState.update { st -> st.activeRide?.let { st.copy(activeRide = it.copy(paymentMethod = method)) } ?: st }
            return
        }
        viewModelScope.launch {
            if (rides.setPaymentAsPassenger(realId, if (transfer) "TRANSFER" else "CASH").isFailure) {
                _uiState.update { it.copy(statusBanner = t("Не получилось сменить оплату: проверьте интернет.", "Төлөм алмашкан жок: интернетти текшериңиз.")) }
            }
        }
    }

    fun cancelActiveRide(reason: String? = null) {
        if (_uiState.value.activeRide?.status == TripStatus.IN_PROGRESS && passengerRideId != null) {
            _uiState.update { it.copy(statusBanner = t("Поездка уже идёт, отменить нельзя.", "Сапар башталды, жокко чыгарууга болбойт.")) }
            return
        }
        rideSimulationJob?.cancel()
        val wasFood = _uiState.value.activeRide?.serviceType == ServiceType.FOOD
        // An order still on its way is cancelled as well: the database would send it later by itself.
        val onItsWay = sendingRideId
        sendingRideId = null
        val realId = passengerRideId ?: onItsWay
        if (realId != null) {
            stopPassengerRideObserver()
            viewModelScope.launch {
                val res = rides.cancelAsPassenger(realId, reason)
                if (onItsWay != null) return@launch
                if (res.isSuccess && wasFood) shopRepo.cancelOrder(realId, foodExtraShops)
                if (res.isFailure) {
                    _uiState.update { it.copy(statusBanner = t("Не удалось отменить заказ: проверьте интернет", "Буйрутма жокко чыгарылбай калды: интернетти текшериңиз")) }
                }
            }
        }
        _uiState.update { it.copy(activeRide = null, statusBanner = t("Заказ отменён", "Буйрутма жокко чыгарылды")) }
    }

    fun completeActiveRideNow() {
        // A real ride is finished by the driver, not by the passenger.
        if (passengerRideId != null) {
            _uiState.update { it.copy(statusBanner = t("Поездку завершает водитель после прибытия.", "Сапарды айдоочу жеткенден кийин аяктайт.")) }
            return
        }
        rideSimulationJob?.cancel()
        completeActiveRide()
    }

    // --- REAL RIDES (Firestore) — passenger side ---

    /** An order started before signing in: it is sent by itself right after the sign-in. */
    private var pendingRide = false
    private var pendingRidePrice: Int? = null

    private var pendingFood: (() -> Unit)? = null

    fun hasPendingRide(): Boolean = pendingRide || pendingFood != null

    fun clearSignInRequest() { _uiState.update { it.copy(signInRequested = false) } }

    /** Called when the person closes the sign-in window without signing in: the saved order is dropped. */
    fun cancelPendingRide() { pendingRide = false; pendingFood = null }

    /** Orders only for registered accounts: an old hidden guest (anonymous) account does not count. */
    private fun isRegisteredUser(): Boolean =
        _uiState.value.isSignedIn && (!Cloud.accounts.isAnonymous || com.example.ui.components.normalizeKgPhone(_uiState.value.profile.phone) != null)

    /**
     * Sends an order of this phone. Without a connection the database keeps it and sends it later by itself, so an order
     * that waited too long is taken back: no driver comes to a person who has already gone another way.
     */
    private suspend fun sendOrder(id: String, send: suspend () -> Result<String>): Result<String> =
        withTimeoutOrNull(ORDER_ON_ITS_WAY_MS) { send() } ?: run {
            if (sendingRideId == id) viewModelScope.launch { rides.cancelAsPassenger(id, "Нет связи") }
            Result.failure(IllegalStateException(t("нет интернета", "интернет жок")))
        }

    private fun requestRealRide(customPriceSom: Int?) {
        val s = _uiState.value
        if (!isRegisteredUser()) {
            pendingRide = true
            pendingRidePrice = customPriceSom
            _uiState.update { it.copy(signInRequested = true, statusBanner = t("Войдите, и заказ отправится сам.", "Кириңиз, буйрутма өзү жөнөтүлөт.")) }
            return
        }
        if (s.serviceType == ServiceType.TAXI && s.dropoffAddress.isBlank()) {
            _uiState.update { it.copy(statusBanner = t("Укажите, куда едем", "Кайда барарыбызды көрсөтүңүз")) }
            return
        }
        if (!FeatureFlags.isServiceEnabled(s.serviceType)) {
            showComingSoon("Эта услуга")
            return
        }
        if (s.activeRide != null) {
            if (!s.bookingForOther) _uiState.update { it.copy(statusBanner = t("У вас уже есть заказ. Второй можно заказать только для другого человека.", "Сизде буйрутма бар. Экинчисин башка адамга гана буйрутма кылсаңыз болот.")) }
            return
        }
        if (!s.pickupConfirmed) {
            _uiState.update {
                it.copy(pickupDialogOpen = true, statusBanner = t("Укажите точку подачи — где вас будет ждать водитель", "Отургузуу чекитин көрсөтүңүз — айдоочу кайда күтөт"))
            }
            return
        }

        val price = customPriceSom ?: s.priceBreakdown.finalTotalSom
        val isIntercity = s.serviceType == ServiceType.INTERCITY
        val dropLabel = if (isIntercity) s.selectedIntercityRoute.toCity else s.dropoffAddress
        val tariffLabel = if (isIntercity) {
            "${s.selectedIntercityRoute.fromCity} → ${s.selectedIntercityRoute.toCity}"
        } else s.selectedTariff.nameRu
        val pin = (1000 + Random.nextInt(9000)).toString()
        val commentBody = listOfNotNull(
            s.passengerComment.trim().takeIf { it.isNotBlank() }?.let { "Комментарий: $it" },
            s.intercityOptions.takeIf { isIntercity }?.notes(s.selectedIntercitySeats.size)?.joinToString(", ", prefix = "Машина: "),
            "Цена пассажира".takeIf { isIntercity && s.intercityOptions.ownPriceSom != null },
            if (s.meetAndGreetEnabled) "Табличка: " + s.meetAndGreetSignText.ifBlank { s.profile.displayName }.take(40) else null,
            s.profile.companyName.trim().takeIf { s.profile.businessProfileActive && it.isNotBlank() }?.let { "Работа: ${it.take(40)}" },
            s.selectedPickupSpot?.let { "Подъезд/место: $it" },
            if (s.bookingForOther) "Для: ${s.recipientName} ${s.recipientPhone}".trim() else null,
            listOfNotNull(
                "тихая поездка".takeIf { s.preferences.quietRide },
                "без кондиционера".takeIf { !s.preferences.climateAc },
                "помочь с багажом".takeIf { s.preferences.luggageHelp },
                "с животным".takeIf { s.preferences.petFriendly },
                "не курить в машине".takeIf { s.preferences.noSmoking },
                "нужно детское кресло".takeIf { s.preferences.childSeat },
                "не звонить, писать".takeIf { s.preferences.noCall },
                "женщина-водитель, если можно".takeIf { s.preferences.femaleDriver },
                "нужно место для коляски".takeIf { s.preferences.stroller },
                s.preferences.secondPhone.takeIf { it.isNotBlank() }?.let { "второй номер $it" }
            ).takeIf { it.isNotEmpty() }?.joinToString(", ", prefix = "Пожелания: "),
            com.example.util.ACCESSIBILITY_OPTIONS.filter { it.first in s.passengerAccessibility }.map { it.second.lowercase() }
                .takeIf { it.isNotEmpty() }?.joinToString(", ", prefix = "Нужна помощь: "),
            s.waypoints.takeIf { it.isNotEmpty() && !isIntercity }?.joinToString("; ", prefix = "Остановки: ") { it.name.take(60) },
            PRIORITY_MARK.takeIf { !isIntercity && s.pickupSpeed == PickupSpeed.PRIORITY },
            WAIT_SAVE_MARK.takeIf { !isIntercity && s.pickupSpeed == PickupSpeed.WAIT_AND_SAVE }
        ).joinToString(" • ")
        // The database keeps 400 characters: shorten the text, never the PIN.
        val comment = listOfNotNull(commentBody.take(380).takeIf { it.isNotBlank() }, "PIN $pin").joinToString(" • ")

        val departure = if (isIntercity) s.intercityDepartureMillis else s.taxiScheduledMillis
        // An intercity car order is never a "now" ride: it waits on the drivers' «Межгород» page, they offer a price, the passenger picks.
        if (isIntercity || (departure != null && departure > nowMillis() + 30 * 60_000L)) {
            // One passenger holds a few cars at most, so drivers are not flooded with orders.
            // A car for myself: one at a time. A car for another person may be ordered on top.
            val ownOrders = s.passengerPreorders.count { !it.isExpired && it.comment?.contains("Для: ") != true }
            if (if (s.bookingForOther) s.passengerPreorders.count { !it.isExpired } >= MAX_OTHER_PREORDERS else ownOrders >= MAX_OPEN_PREORDERS) {
                val text = if (s.bookingForOther) t("Слишком много заказов. Отмените лишний.", "Буйрутма өтө көп. Ашыкчасын жокко чыгарыңыз.") else t("У вас уже есть заказ машины. Второй можно заказать только для другого человека.", "Сизде унаа буйрутмасы бар. Экинчисин башка адамга гана буйрутма кылсаңыз болот.")
                appContext.say(text)
                _uiState.update { it.copy(statusBanner = text) }
                return
            }
            // The database wants a time in the future, so "as soon as possible" is five minutes from now.
            val leaveAt = departure ?: (nowMillis() + 5 * 60_000L)
            _uiState.update { it.copy(statusBanner = t("Отправляем предзаказ водителям…", "Алдын ала буйрутма айдоочуларга жөнөтүлүүдө…")) }
            viewModelScope.launch {
                val created = rides.createRide(
                    blockedDrivers = com.example.data.model.DriverMarks.ids(s.blockedDrivers),
                    favoriteDrivers = com.example.data.model.DriverMarks.ids(s.favoriteDrivers),
                    passengerName = s.profile.displayName,
                    serviceType = s.serviceType.name,
                    city = if (isIntercity) s.selectedIntercityRoute.fromCity else s.selectedCity.name,
                    pickupAddress = s.pickupAddress,
                    dropoffAddress = dropLabel,
                    pickupLat = s.pickupPoint.lat,
                    pickupLng = s.pickupPoint.lng,
                    dropoffLat = s.dropoffPoint.lat,
                    dropoffLng = s.dropoffPoint.lng,
                    priceSom = price,
                    comment = comment,
                    passengerPhone = s.profile.phone,
                    scheduledAtMillis = leaveAt,
                    seats = if (isIntercity) s.selectedIntercitySeats.size.coerceIn(1, 7) else null,
                    tariffId = if (isIntercity) null else s.selectedTariff.id,
                    tariffName = if (isIntercity) "Межгород" else s.selectedTariff.nameRu,
                    paymentMethod = if (s.ridePayment == "CARD") "CASH" else s.ridePayment,
                    passengerRatingAvg = s.passengerRides.mapNotNull { it.passengerRating }.takeIf { it.isNotEmpty() }?.average(),
                    passengerTrips = s.passengerRides.count { it.status == RideStatus.COMPLETED }
                )
                if (s.ridePayment == "CARD") created.onSuccess { chargeLinkedCard(it) }
                _uiState.update {
                    created.fold(
                        { _ -> it.copy(intercityDepartureMillis = null, taxiScheduledMillis = null, statusBanner = if (departure == null) t("Заказ создан. Водители увидят его в разделе «Межгород» и предложат цену.", "Буйрутма түзүлдү. Айдоочулар аны «Шаар аралык» бөлүмүндө көрүп, баа сунуштайт.") else t("Заказ на ${formatDeparture(departure)} создан. Сообщим, когда водитель его возьмёт.", "${formatDeparture(departure)} убактысына буйрутма түзүлдү. Айдоочу алганда кабарлайбыз.")) },
                        { e -> it.copy(statusBanner = t("Не удалось создать предзаказ: ${e.message ?: t("нет интернета", "интернет жок")}", "Алдын ала буйрутма түзүлбөй калды: ${e.message ?: t("нет интернета", "интернет жок")}")) }
                    )
                }
            }
            return
        }

        val pending = ActiveRideState(
            tripId = com.example.data.model.ON_ITS_WAY + nowMillis(),
            serviceType = s.serviceType,
            tariffName = tariffLabel,
            city = s.selectedCity.name,
            pickupAddress = s.pickupAddress,
            dropoffAddress = dropLabel,
            pickupPoint = s.pickupPoint,
            dropoffPoint = s.dropoffPoint,
            distanceKm = s.routeDistanceKm,
            durationMin = s.routeDurationMin,
            totalPriceSom = price,
            paymentMethod = PaymentMethod.CASH,
            status = TripStatus.SEARCHING,
            driverName = "Ищем водителя…",
            driverCar = "",
            driverRating = 0.0,
            driverEtaMin = 0,
            safetyPin = pin,
            progress = 0f,
            pickupSpotNote = s.selectedPickupSpot,
            searchStartedAt = nowMillis()
        )
        _uiState.update { it.copy(activeRide = pending, driverChatMessages = emptyList(), statusBanner = t("Отправляем заказ водителям…", "Буйрутма айдоочуларга жөнөтүлүүдө…")) }

        val orderId = rides.newRideId()
        sendingRideId = orderId
        viewModelScope.launch {
            val created = sendOrder(orderId) { rides.createRide(
                rideId = orderId,
                blockedDrivers = com.example.data.model.DriverMarks.ids(s.blockedDrivers),
                favoriteDrivers = com.example.data.model.DriverMarks.ids(s.favoriteDrivers),
                passengerName = s.profile.displayName,
                serviceType = s.serviceType.name,
                city = s.selectedCity.name,
                pickupAddress = s.pickupAddress,
                dropoffAddress = dropLabel,
                pickupLat = s.pickupPoint.lat,
                pickupLng = s.pickupPoint.lng,
                dropoffLat = s.dropoffPoint.lat,
                dropoffLng = s.dropoffPoint.lng,
                priceSom = price,
                comment = comment,
                passengerPhone = s.profile.phone,
                seats = if (isIntercity) s.selectedIntercitySeats.size.coerceIn(1, 7) else null,
                tariffId = if (isIntercity) null else s.selectedTariff.id,
                tariffName = if (isIntercity) "Межгород" else s.selectedTariff.nameRu,
                paymentMethod = if (s.ridePayment == "CARD") "CASH" else s.ridePayment,
                passengerRatingAvg = s.passengerRides.mapNotNull { it.passengerRating }.takeIf { it.isNotEmpty() }?.average(),
                passengerTrips = s.passengerRides.count { it.status == RideStatus.COMPLETED }
            ) }
            // Cancelled while it was on its way.
            if (sendingRideId != orderId) return@launch
            sendingRideId = null
            created.onSuccess { id ->
                passengerRideId = id
                startPassengerChat(id)
                if (s.ridePayment == "CARD") chargeLinkedCard(id)
                _uiState.update { st ->
                    st.copy(
                        activeRide = st.activeRide?.copy(tripId = id),
                        statusBanner = t("Заказ отправлен. Ищем водителя рядом…", "Буйрутма жөнөтүлдү. Жакын жердеги айдоочу изделүүдө…")
                    )
                }
                observePassengerRide(id)
            }.onFailure { e ->
                _uiState.update {
                    it.copy(activeRide = null, statusBanner = t("Не удалось создать заказ: ${e.message ?: t("нет интернета", "интернет жок")}", "Буйрутма түзүлбөй калды: ${e.message ?: t("нет интернета", "интернет жок")}"))
                }
            }
        }
    }

    /**
     * Food and groceries: a courier (a driver who takes deliveries) buys what is listed and brings it.
     * The customer pays the courier for the goods and the delivery in cash or by QR.
     */
    /** Ids of the second and later venues of the delivery being ordered or followed; a cancel tells them too. */
    private var foodExtraShops: List<String> = emptyList()

    fun requestFoodOrder(kind: String, items: String, shop: String, goodsSom: Int, note: String, shopId: String? = null, shopPoint: GeoPoint? = null, more: List<FoodPart> = emptyList()) {
        val s = _uiState.value
        if (!isRegisteredUser()) {
            pendingFood = { requestFoodOrder(kind, items, shop, goodsSom, note, shopId, shopPoint, more) }
            _uiState.update { it.copy(signInRequested = true, statusBanner = t("Войдите, и заказ отправится сам.", "Кириңиз, буйрутма өзү жөнөтүлөт.")) }
            return
        }
        if (items.isBlank()) {
            _uiState.update { it.copy(statusBanner = t("Напишите, что купить", "Эмне сатып алуу керектигин жазыңыз")) }
            return
        }
        if (s.activeRide != null) {
            _uiState.update { it.copy(statusBanner = t("Сначала завершите текущий заказ", "Адегенде учурдагы буйрутманы бүтүрүңүз")) }
            return
        }
        val km = shopPoint?.let { com.example.data.model.Delivery.km(it, s.pickupPoint) }
        // Another venue on the way costs a little more: the farthest one sets the fee.
        val fee = (listOf(shopPoint) + more.map { it.point }).map { p -> p?.let { com.example.data.model.Delivery.feeSom(com.example.data.model.Delivery.km(it, s.pickupPoint)) } ?: FOOD_DELIVERY_FEE_SOM }.max() + EXTRA_VENUE_FEE_SOM * more.size
        val pin = (1000 + Random.nextInt(9000)).toString()
        val shopLabel = (listOf(shop.trim().ifBlank { "любой магазин рядом" }) + more.map { it.label }).joinToString(" + ").take(190)
        val moreNumbers = more.associate { it.shopId to (1000 + Random.nextInt(9000)).toString() }
        // A partner venue gets the order too; the courier names this number when collecting it.
        val number = shopId?.let { (1000 + Random.nextInt(9000)).toString() }
        val comment = listOfNotNull(
            number?.let { "$ORDER_MARK$it" },
            "Купить ($kind): " + items.trim().lines().filter { it.isNotBlank() }.joinToString(", ").take(com.example.data.model.ShopCart.MAX_ITEMS_TEXT),
            "Где купить: " + shopLabel.take(60),
            *more.map { "Ещё: ${it.label} (${ORDER_MARK.trim()} ${moreNumbers[it.shopId]}): " + it.items.trim().lines().filter { l -> l.isNotBlank() }.joinToString(", ").take(com.example.data.model.ShopCart.MAX_ITEMS_TEXT) }.toTypedArray(),
            if (more.isNotEmpty()) EXTRA_SHOPS_MARK + more.joinToString(",") { it.shopId } else null,
            if (goodsSom > 0) "Покупки ≈ $goodsSom сом" else null,
            note.trim().takeIf { it.isNotBlank() }?.take(60),
            "PIN $pin"
        ).joinToString(" • ")
        val pending = ActiveRideState(
            tripId = com.example.data.model.ON_ITS_WAY + nowMillis(),
            serviceType = ServiceType.FOOD,
            tariffName = "Доставка: $kind",
            city = s.selectedCity.name,
            pickupAddress = shopLabel,
            dropoffAddress = s.pickupAddress,
            // The courier drives to the venue first; without a mark on the map, to the customer's point.
            pickupPoint = shopPoint ?: s.pickupPoint,
            dropoffPoint = s.pickupPoint,
            distanceKm = km ?: 0.0,
            durationMin = km?.let { com.example.data.model.Delivery.minutes(it) } ?: 30,
            totalPriceSom = fee,
            paymentMethod = PaymentMethod.CASH,
            status = TripStatus.SEARCHING,
            driverName = "Ищем курьера…",
            driverCar = "",
            driverRating = 0.0,
            driverEtaMin = 0,
            safetyPin = pin,
            progress = 0f
        )
        _uiState.update { it.copy(activeRide = pending, driverChatMessages = emptyList(), statusBanner = t("Отправляем заказ курьерам…", "Буйрутма курьерлерге жөнөтүлүүдө…")) }
        val orderId = rides.newRideId()
        sendingRideId = orderId
        viewModelScope.launch {
            val created = sendOrder(orderId) { rides.createRide(
                rideId = orderId,
                blockedDrivers = com.example.data.model.DriverMarks.ids(s.blockedDrivers),
                favoriteDrivers = com.example.data.model.DriverMarks.ids(s.favoriteDrivers),
                passengerName = s.profile.displayName,
                serviceType = "FOOD",
                city = s.selectedCity.name,
                pickupAddress = shopLabel,
                dropoffAddress = s.pickupAddress,
                pickupLat = (shopPoint ?: s.pickupPoint).lat,
                pickupLng = (shopPoint ?: s.pickupPoint).lng,
                dropoffLat = s.pickupPoint.lat,
                dropoffLng = s.pickupPoint.lng,
                priceSom = fee,
                comment = comment,
                passengerPhone = s.profile.phone,
                tariffName = "Доставка",
                paymentMethod = "CASH",
                passengerRatingAvg = s.passengerRides.mapNotNull { it.passengerRating }.takeIf { it.isNotEmpty() }?.average(),
                passengerTrips = s.passengerRides.count { it.status == RideStatus.COMPLETED }
            ) }
            // Cancelled while it was on its way.
            if (sendingRideId != orderId) return@launch
            sendingRideId = null
            created.onSuccess { id ->
                passengerRideId = id
                foodExtraShops = more.map { it.shopId }
                if (shopId != null) shopRepo.placeOrder(shopId, id, rides.currentUid.orEmpty(), s.profile.displayName, number.orEmpty(), items.take(com.example.data.model.ShopCart.MAX_ITEMS_TEXT), goodsSom - more.sumOf { it.goodsSom })
                more.forEach { m -> shopRepo.placeOrder(m.shopId, id, rides.currentUid.orEmpty(), s.profile.displayName, moreNumbers[m.shopId].orEmpty(), m.items.take(com.example.data.model.ShopCart.MAX_ITEMS_TEXT), m.goodsSom, extraVenue = true) }
                startPassengerChat(id)
                _uiState.update { st -> st.copy(activeRide = st.activeRide?.copy(tripId = id), statusBanner = t("Заказ отправлен. Ищем курьера рядом…", "Буйрутма жөнөтүлдү. Жакын жердеги курьер изделүүдө…")) }
                observePassengerRide(id)
            }.onFailure { e ->
                _uiState.update { it.copy(activeRide = null, statusBanner = t("Не удалось создать заказ: ", "Буйрутма түзүлбөй калды:") + (e.message ?: t("нет интернета", "интернет жок"))) }
            }
        }
    }

    private val shopRepo by lazy { com.example.data.firebase.ShopRepository(appContext) }

    // --- Tracking link for loved ones (site track.html) ---
    private val shareRepo by lazy { com.example.data.firebase.RideShareRepository(appContext) }
    private var shareToken: String? = null
    private var shareTokenRide: String? = null
    private var lastShareWriteAt = 0L
    private var lastSharedRide: SharedRide? = null

    /** Link to the live page of the current ride; the page updates while the ride goes. */
    fun trackingLink(): String? {
        val id = passengerRideId ?: return null
        if (shareTokenRide != id || shareToken == null) {
            shareToken = com.example.data.firebase.RideShareRepository.newToken()
            shareTokenRide = id
            lastShareWriteAt = 0L
        }
        lastSharedRide?.takeIf { it.id == id }?.let { mirrorTracking(it, force = true) }
        return com.example.data.firebase.RideShareRepository.TRACK_URL + shareToken
    }

    private fun mirrorTracking(shared: SharedRide, force: Boolean) {
        val token = shareToken ?: return
        if (shareTokenRide != shared.id) return
        val now = nowMillis()
        if (!force && now - lastShareWriteAt < 15_000L) return
        lastShareWriteAt = now
        val eta = _uiState.value.activeRide?.driverEtaMin ?: 0
        // Own scope job: the ride observer may stop right after the last status.
        viewModelScope.launch { shareRepo.write(token, shared, eta) }
    }

    private var shopOrderJob: Job? = null

    /** Ride id to venue id, for the orders seen in this session: the receipt asks to rate the venue. */
    private val venueRides = com.example.util.concurrentMap<String, String>()
    private val refusedRides = mutableSetOf<String>()

    fun venueOfRide(rideId: String): String? = venueRides[rideId]

    fun rateVenue(rideId: String, city: String, stars: Int) {
        val shopId = venueRides[rideId] ?: return
        shopRepo.rate(rideId, shopId, city, stars.coerceIn(1, 5))
    }

    fun currentUid(): String = rides.currentUid.orEmpty()

    fun commentVenue(rideId: String, text: String) {
        if (text.isBlank() || venueRides[rideId] == null) return
        shopRepo.comment(rideId, text, _uiState.value.profile.displayName)
    }

    /** The venue refused: the order is cancelled at once, so no courier goes there for nothing. */
    private fun cancelRefused(rideId: String, reason: String) {
        if (!refusedRides.add(rideId) || passengerRideId != rideId) return
        stopPassengerRideObserver()
        viewModelScope.launch {
            val why = if (reason.isNotBlank()) " ($reason)" else ""
            if (rides.cancelAsPassenger(rideId, "Заведение отказало$why".take(100)).isSuccess) {
                _uiState.update { it.copy(activeRide = null, statusBanner = t("Заведение отклонило заказ, он отменён. Выберите другое.", "Жай буйрутмадан баш тартты, ал жокко чыгарылды. Башкасын тандаңыз.") + why) }
            } else {
                passengerRideId = rideId
                observePassengerRide(rideId)
                _uiState.update { it.copy(statusBanner = t("Заведение отклонило заказ. Отмените его и выберите другое.", "Жай буйрутмадан баш тартты. Жокко чыгарып, башкасын тандаңыз.") + why) }
            }
        }
    }

    /** Tells the customer what the cafe does with the order; silent for orders without a cafe. */
    private fun watchShopOrder(rideId: String) {
        shopOrderJob?.cancel()
        shopOrderJob = viewModelScope.launch {
            shopRepo.observeOrder(rideId).collect { (status, minutes, reason, shopId) ->
                venueRides[rideId] = shopId
                if (status == "rejected") cancelRefused(rideId, reason)
                val text = when (status) {
                    "accepted" -> t("Заведение приняло заказ", "Жай буйрутманы кабыл алды")
                    "cooking" -> t("Заказ готовится, примерно $minutes мин", "Буйрутма даярдалып жатат, болжол менен $minutes мүн")
                    "ready" -> t("Заказ готов, ждёт курьера", "Буйрутма даяр, курьерди күтүүдө")
                    "onway" -> t("Заказ в пути", "Буйрутма жолдо")
                    else -> null
                }
                if (text != null) _uiState.update { it.copy(statusBanner = text) }
            }
        }
    }

    private fun observePassengerRide(rideId: String) {
        passengerRideJob?.cancel()
        if (_uiState.value.activeRide?.serviceType == ServiceType.FOOD) watchShopOrder(rideId)
        var lastStatus = RideStatus.SEARCHING
        passengerRideJob = viewModelScope.launch {
            rides.observeRide(rideId).collect { shared ->
                if (shared == null) return@collect
                val statusChanged = shared.status != lastStatus
                lastStatus = shared.status
                lastSharedRide = shared
                mirrorTracking(shared, force = statusChanged)
                when (shared.status) {
                    RideStatus.CANCELLED -> {
                        stopPassengerRideObserver()
                        _uiState.update { it.copy(activeRide = null, statusBanner = t("Водитель отменил заказ. Попробуйте заказать снова.", "Айдоочу буйрутманы жокко чыгарды. Кайра буйрутма берип көрүңүз.")) }
                    }
                    RideStatus.COMPLETED -> {
                        applySharedRideToPassenger(shared)
                        _uiState.update { it.copy(receiptDriverId = shared.driverId) }
                        stopPassengerRideObserver()
                        completeActiveRide()
                    }
                    else -> {
                        applySharedRideToPassenger(shared)
                        if (statusChanged) notifyPassengerStatus(shared)
                    }
                }
            }
        }
    }

    private var avatarLoadedFor: String? = null

    private fun loadDriverPhoto(driverId: String) {
        if (avatarLoadedFor == driverId) return
        avatarLoadedFor = driverId
        viewModelScope.launch {
            val photo = rides.fetchDriverAvatar(driverId) ?: return@launch
            _uiState.update { st -> st.activeRide?.let { st.copy(activeRide = it.copy(driverPhoto = photo)) } ?: st }
        }
    }

    private var passengerWaitJob: Job? = null

    /** Counts the passenger's waiting time while the driver stands at the pickup. */
    private fun startPassengerWaitingClock() {
        if (passengerWaitJob?.isActive == true) return
        passengerWaitJob = viewModelScope.launch {
            while (_uiState.value.activeRide?.status == TripStatus.ARRIVED) {
                delay(1000)
                _uiState.update { st ->
                    val r = st.activeRide?.takeIf { it.status == TripStatus.ARRIVED } ?: return@update st
                    st.copy(activeRide = r.copy(waitingSeconds = r.waitingSeconds + 1))
                }
            }
        }
    }

    private fun applySharedRideToPassenger(shared: SharedRide) {
        shared.driverId?.let { loadDriverPhoto(it) }
        val status = when (shared.status) {
            RideStatus.ASSIGNED -> TripStatus.ASSIGNED
            RideStatus.ARRIVED -> TripStatus.ARRIVED
            RideStatus.IN_PROGRESS -> TripStatus.IN_PROGRESS
            RideStatus.COMPLETED -> TripStatus.COMPLETED
            else -> TripStatus.SEARCHING
        }
        val progress = when (status) {
            TripStatus.ASSIGNED -> 0.12f
            TripStatus.ARRIVED -> 0.25f
            TripStatus.IN_PROGRESS -> KgGeoCatalog.shareOfWay(
                if (shared.driverLat != null && shared.driverLng != null) GeoPoint(shared.driverLat, shared.driverLng) else null,
                GeoPoint(shared.pickupLat, shared.pickupLng), GeoPoint(shared.dropoffLat, shared.dropoffLng)
            )
            TripStatus.COMPLETED -> 1f
            else -> 0f
        }
        val rq = shared.routeRequest
        if (rq != null && rq.status != "pending" && _uiState.value.passengerRouteRequestStatus == "pending") {
            _uiState.update {
                it.copy(statusBanner = if (rq.status == "accepted") t("Водитель согласился: новый маршрут, цена ${rq.priceSom} сом", "Айдоочу макул болду: жаңы маршрут, баасы ${rq.priceSom} сом") else t("Водитель не может изменить маршрут", "Айдоочу маршрутту өзгөртө албайт"))
            }
        }
        _uiState.update { it.copy(passengerRouteRequestStatus = rq?.status) }
        val wasGoingTo = _uiState.value.activeRide?.dropoffPoint
        _uiState.update { st ->
            val r = st.activeRide ?: return@update st
            st.copy(
                activeRide = r.copy(
                    dropoffAddress = if (rq?.status == "accepted") shared.dropoffAddress else r.dropoffAddress,
                    dropoffPoint = if (rq?.status == "accepted") GeoPoint(shared.dropoffLat, shared.dropoffLng) else r.dropoffPoint,
                    totalPriceSom = if (rq?.status == "accepted" || shared.waitingFeeSom > 0) shared.priceSom else r.totalPriceSom,
                    status = status,
                    progress = progress,
                    paymentMethod = when (shared.paymentMethod) {
                        "TRANSFER" -> PaymentMethod.MBANK
                        "CARD" -> PaymentMethod.CARD
                        else -> PaymentMethod.CASH
                    },
                    driverName = shared.driverName ?: r.driverName,
                    driverRating = shared.driverRatingAvg?.takeIf { it > 0 } ?: r.driverRating,
                    driverTrips = shared.driverTrips ?: r.driverTrips,
                    driverDeaf = shared.driverDeaf,
                    driverPayPhone = shared.driverPayPhone?.takeIf { it.isNotBlank() } ?: r.driverPayPhone,
                    driverId = shared.driverId ?: r.driverId,
                    driverPoint = shared.driverLat?.let { lat -> shared.driverLng?.let { lng -> GeoPoint(lat, lng) } } ?: r.driverPoint,
                    driverEtaMin = pickupEtaMinutes(shared, status, r.pickupPoint) ?: r.driverEtaMin,
                    driverCar = listOfNotNull(shared.driverCar, shared.driverPlate)
                        .filter { it.isNotBlank() }.joinToString(" • ").ifBlank { r.driverCar }
                )
            )
        }
        // The driver agreed to another destination: the map shows the new way too.
        _uiState.value.activeRide?.let { if (it.dropoffPoint != wasGoingTo) showWayOf(it) }
        if (status == TripStatus.ARRIVED) startPassengerWaitingClock()
    }

    /**
     * Real pickup time from the driver position (shared every ~10 s): straight distance × 1.35
     * for city roads at ~25 km/h. Null when the driver position is not known yet.
     */
    private fun pickupEtaMinutes(shared: SharedRide, status: TripStatus, pickup: GeoPoint): Int? {
        if (status == TripStatus.ARRIVED || status == TripStatus.IN_PROGRESS) return 0
        if (status != TripStatus.ASSIGNED) return null
        val lat = shared.driverLat ?: return null
        val lng = shared.driverLng ?: return null
        val roadKm = KgGeoCatalog.straightKm(GeoPoint(lat, lng), pickup) * 1.35
        return max(1, kotlin.math.ceil(roadKm / 25.0 * 60.0).toInt())
    }

    private fun notifyPassengerStatus(shared: SharedRide) {
        val sound = _uiState.value.soundEnabled
        val pin = _uiState.value.activeRide?.safetyPin.orEmpty()
        when (shared.status) {
            RideStatus.ASSIGNED -> {
                phoneJobs.playCue(SoundCue.DRIVER_ASSIGNED, sound)
                phoneJobs.postNotification(
                    t("Водитель едет — ${shared.driverName ?: t("водитель", "айдоочу")}", "Айдоочу келе жатат — ${shared.driverName ?: t("водитель", "айдоочу")}"),
                    listOfNotNull(shared.driverCar, shared.driverPlate).joinToString(" • ") + " • PIN: $pin"
                )
            }
            RideStatus.ARRIVED -> {
                phoneJobs.playCue(SoundCue.DRIVER_ARRIVED, sound)
                phoneJobs.postNotification(t("Машина подъехала!", "Унаа келди!"), t("Ваш PIN-код $pin поможет вам и водителю убедиться, что вы нашли друг друга", "PIN-кодуңуз $pin сизге жана айдоочуга бири-бириңизди туура табууга жардам берет"))
            }
            RideStatus.IN_PROGRESS -> _uiState.update { it.copy(statusBanner = t("Поездка началась. Хорошей дороги!", "Сапар башталды. Жолуңуз шыдыр болсун!")) }
        }
    }

    private fun RideRepository.ChatMessage.isMine(passengerSide: Boolean): Boolean =
        if (role != null) role == (if (passengerSide) "passenger" else "driver") else senderId == rides.currentUid

    private fun RideRepository.ChatMessage.toUi(passengerSide: Boolean): DriverChatMessage {
        // The role written with the message wins: one account can be both the passenger and the driver.
        val mine = if (role != null) role == (if (passengerSide) "passenger" else "driver") else senderId == rides.currentUid
        return DriverChatMessage(
            id = id,
            fromPassenger = if (passengerSide) mine else !mine,
            originalText = text,
            timeLabel = formatDate(createdAtMillis, "HH:mm")
        )
    }

    private fun startPassengerChat(rideId: String) {
        passengerChatJob?.cancel()
        _uiState.update { it.copy(passengerChatSeen = 0) }
        var seen = -1
        passengerChatJob = viewModelScope.launch {
            rides.observeMessages(rideId).collect { list ->
                val ui = list.map { it.toUi(passengerSide = true) }
                if (seen >= 0 && list.size > seen && !list.last().isMine(passengerSide = true)) {
                    phoneJobs.postNotification(t("Сообщение от водителя", "Айдоочудан билдирүү"), list.last().text, message = true)
                }
                seen = list.size
                _uiState.update { it.copy(driverChatMessages = ui) }
            }
        }
    }

    private fun startDriverChat(rideId: String) {
        driverChatJob?.cancel()
        _uiState.update { it.copy(driverChatSeen = 0) }
        var seen = -1
        driverChatJob = viewModelScope.launch {
            rides.observeMessages(rideId).collect { list ->
                val ui = list.map { it.toUi(passengerSide = false) }
                if (seen >= 0 && list.size > seen && !list.last().isMine(passengerSide = false)) {
                    phoneJobs.postNotification(t("Сообщение от пассажира", "Жүргүнчүдөн билдирүү"), list.last().text, message = true)
                }
                seen = list.size
                _uiState.update { it.copy(driverActiveOrderMessages = ui) }
            }
        }
    }

    private fun stopPassengerRideObserver() {
        passengerChatJob?.cancel()
        passengerChatJob = null
        passengerRideJob?.cancel()
        passengerRideJob = null
        shopOrderJob?.cancel()
        shopOrderJob = null
        passengerRideId = null
    }

    private fun completeActiveRide() {
        val r = _uiState.value.activeRide ?: return
        phoneJobs.playCue(SoundCue.TRIP_COMPLETED, _uiState.value.soundEnabled)
        phoneJobs.postNotification(
            t("Поездка завершена • ${r.totalPriceSom} сом", "Сапар аяктады • ${r.totalPriceSom} сом"),
            t("Спасибо за поездку с KG Taxi! Оцените водителя ${r.driverName}.", "KG Taxi менен жүргөнүңүзгө рахмат! ${r.driverName} айдоочусун баалаңыз.")
        )
        val entity = LocalTripEntity(
            id = r.tripId,
            serviceType = r.serviceType.name,
            tariffName = r.tariffName,
            city = r.city,
            pickupAddress = r.pickupAddress,
            dropoffAddress = r.dropoffAddress,
            distanceKm = r.distanceKm,
            durationMin = r.durationMin,
            totalPriceSom = r.totalPriceSom,
            paymentMethod = r.paymentMethod.code,
            status = TripStatus.COMPLETED.name,
            driverName = r.driverName,
            driverCar = r.driverCar,
            safetyPin = r.safetyPin,
            rating = 0,
            tipSom = 0,
            businessTrip = r.businessTrip,
            lostItemNote = "",
            createdAtMillis = nowMillis()
        )
        _uiState.update { it.copy(activeRide = null, postTripReceipt = entity) }
        viewModelScope.launch {
            dao.upsertTrip(entity)
            // Award 10% cashback with KG Plus (KG One) or 5% standard
            val rate = if ((FeatureFlags.WALLET && _uiState.value.profile.kgOneActive)) 0.10 else 0.05
            val bonusGain = max(10, (r.totalPriceSom * rate).roundToInt())
            savedProfile.change { it.copy(bonusPoints = it.bonusPoints + bonusGain) }
            if (_uiState.value.isSignedIn) {
                firestoreSync.syncTripCreate(entity)
                sendProfile()
            }
        }
        recordOwnerCommissionSplit(
            orderId = r.tripId,
            sourceLabel = "${r.tariffName} (Пассажир)",
            city = r.city,
            grossSom = r.totalPriceSom
        )
    }

    /** Compliments chosen in the rating dialog, sent with the next review. */
    var pendingDriverTags: List<String> = emptyList()

    fun submitPostTripReview(trip: LocalTripEntity, rating: Int, tipSom: Int, lostItemNote: String) {
        val updated = trip.copy(rating = rating, tipSom = tipSom, lostItemNote = lostItemNote)
        _uiState.update {
            it.copy(
                postTripReceipt = null,
                statusBanner = if (lostItemNote.isNotBlank()) t("Заявка «Забытые вещи» отправлена водителю ${trip.driverName}", "«Унутулган буюмдар» арызы ${trip.driverName} айдоочусуна жөнөтүлдү") else t("Спасибо за оценку ($rating★)!", "Бааңыз үчүн рахмат ($rating★)!")
            )
        }
        viewModelScope.launch {
            dao.upsertTrip(updated)
            if (_uiState.value.isSignedIn) {
                firestoreSync.syncTripPostUpdate(updated.id, rating, tipSom, lostItemNote)
                if (FeatureFlags.REAL_RIDES && rating in 1..5) rides.rateDriver(updated.id, rating, tipSom, pendingDriverTags)
                pendingDriverTags = emptyList()
            }
        }
    }

    /** Rides rated from the home card in this session (the list updates a moment later). */
    private val quickRated = mutableSetOf<String>()

    /** One tap on the home card: rate the last trip the passenger skipped. */
    fun quickRateRide(rideId: String, stars: Int) {
        if (!quickRated.add(rideId)) return
        _uiState.update { it.copy(statusBanner = t("Спасибо за оценку ($stars★)!", "Бааңыз үчүн рахмат ($stars★)!")) }
        viewModelScope.launch {
            rides.rateDriver(rideId, stars.coerceIn(1, 5), 0).onFailure { quickRated.remove(rideId) }
        }
    }

    fun isQuickRated(rideId: String) = rideId in quickRated

    /** The driver rates the passenger from the trip history. */
    fun ratePassengerFromHistory(rideId: String, stars: Int) {
        _uiState.update { it.copy(statusBanner = t("Спасибо за оценку ($stars★)!", "Бааңыз үчүн рахмат ($stars★)!")) }
        viewModelScope.launch { rides.ratePassenger(rideId, stars.coerceIn(1, 5)) }
    }

    fun dismissPostTripReceipt() = _uiState.update { it.copy(postTripReceipt = null) }

    // --- PROFILE, WALLET, FAMILY, BUSINESS & SAVED PLACES ---

    fun updateProfile(transform: (LocalProfileEntity) -> LocalProfileEntity) {
        val updated = transform(_uiState.value.profile)
        _uiState.update {
            it.copy(
                profile = updated,
                language = AppLanguage.fromCode(updated.language),
                darkTheme = updated.darkTheme,
                soundEnabled = updated.soundEnabled
            )
        }
        viewModelScope.launch {
            savedProfile.change(transform)
            if (_uiState.value.isSignedIn) {
                sendProfile()
            }
        }
    }

    fun addSavedPlace(label: String, address: String, category: String = "FAVORITE") {
        if (address.isBlank() && _uiState.value.dropoffAddress.isBlank()) {
            _uiState.update { it.copy(statusBanner = t("Сначала выберите, куда ехать.", "Адегенде кайда барарыңызды тандаңыз.")) }
            return
        }
        val city = _uiState.value.selectedCity
        val entity = LocalSavedPlaceEntity(
            id = "place_${nowMillis()}",
            label = label.trim().ifBlank { "Избранное" },
            address = address.trim().ifBlank { _uiState.value.dropoffAddress },
            city = city.name,
            lat = _uiState.value.dropoffPoint.lat,
            lng = _uiState.value.dropoffPoint.lng,
            category = category,
            rating = 4.9
        )
        viewModelScope.launch {
            dao.upsertSavedPlace(entity)
            if (_uiState.value.isSignedIn) firestoreSync.syncSavedPlace(entity)
        }
    }

    fun deleteSavedPlace(id: String) {
        viewModelScope.launch {
            dao.deleteSavedPlace(id)
            if (_uiState.value.isSignedIn) firestoreSync.deleteSavedPlace(id)
        }
    }

    fun addFamilyMember(name: String, relation: String, phone: String, monthlyLimitSom: Int) {
        val member = LocalFamilyMemberEntity(
            id = "fam_${nowMillis()}",
            name = name.trim().ifBlank { "Член семьи" },
            relation = relation.trim().ifBlank { "Teen" },
            phone = phone.trim(),
            monthlyLimitSom = monthlyLimitSom.coerceIn(1000, 500000),
            teenControlEnabled = true
        )
        viewModelScope.launch {
            dao.upsertFamilyMember(member)
            if (_uiState.value.isSignedIn) firestoreSync.syncFamilyMember(member)
        }
    }

    fun removeFamilyMember(id: String) {
        viewModelScope.launch {
            dao.deleteFamilyMember(id)
            if (_uiState.value.isSignedIn) firestoreSync.deleteFamilyMember(id)
        }
    }

    // --- DRIVER CABIN, FUEL CALCULATOR & MAINTENANCE ---

    /** Why GO would refuse right now: the same checks, in the same words, as toggleDriverOnline. */
    fun driverLineBlocks(): List<DriverLineBlock> = buildList {
        DriverWorkPrefs.restUntil(appContext)?.let { rest ->
            val until = formatDate(rest, "HH:mm")
            add(DriverLineBlock("rest", t("Нужен отдых", "Эс алуу керек"), t("Вы были на линии 12 часов. Отдых до $until.", "Сиз 12 саат линияда болдуңуз. $until чейин эс алыңыз.")))
        }
        if (FeatureFlags.REAL_RIDES && photoCheckOverdue()) add(DriverLineBlock("photo", t("Фотоконтроль просрочен", "Фотоконтролдун мөөнөтү өттү"), t("Пройдите фотоконтроль заново.", "Фотоконтролдон кайра өтүңүз.")))
        if (!(prepaidOn() && !(driverPaidLoaded && driverHistoryLoaded))) {
            val balance = _uiState.value.driverBalance
            val limit = _uiState.value.appConfig.debtLimitSom
            if (accountEmpty()) add(DriverLineBlock("account", t("На счету нет денег", "Эсепте акча жок"), t("На счету ${balance.accountSom} сом. Пополните его во вкладке «Деньги».", "Эсепте ${balance.accountSom} сом. «Акча» бөлүмүнөн толуктаңыз.")))
            else if (FeatureFlags.REAL_RIDES && !prepaidOn() && limit > 0 && balance.debtSom > limit) add(DriverLineBlock("account", t("Долг сервису", "Кызматка карыз"), t("Долг ${balance.debtSom} сом. Оплатите его во вкладке «Деньги».", "Карыз ${balance.debtSom} сом. «Акча» бөлүмүнөн төлөңүз.")))
        }
    }

    /** The priority items this driver has, from what is known right now. */
    fun driverPriorityEarned(): Set<String> {
        val s = _uiState.value
        val checkPassed = !photoCheckOverdue() && com.example.data.firebase.RegPhoto.PHOTO_CHECK
            .filterNot { it in com.example.data.firebase.RegPhoto.PHOTO_CHECK_OPTIONAL }
            .all { it.id in s.driverDocPhotos }
        return com.example.util.DriverPriority.earned(
            s.driverDocPhotos, s.driverAcceptancePercent, s.driverHistory.mapNotNull { it.driverRating },
            checkPassed, s.driverHistory.count { it.status == com.example.data.firebase.RideStatus.COMPLETED }, s.driverCancelRatePercent,
            com.example.util.DriverPriority.carYear(s.driverCar), com.example.util.currentYear()
        )
    }

    fun toggleDriverOnline() {
        val goingOnline = !_uiState.value.driverOnline
        // Not approved yet: GO leads through the registration steps, or shows that the check is under way.
        if (goingOnline && AppKind.isDriver && FeatureFlags.REAL_RIDES && AppRole.DRIVER !in _uiState.value.allowedRoles) {
            offerDriverRegistration()
            return
        }
        if (goingOnline) detectCityByGps()
        // An intercity trip may have left since the last update: count its commission before the debt check.
        if (goingOnline) recomputeDriverBalance()
        if (goingOnline) {
            val rest = DriverWorkPrefs.restUntil(appContext)
            if (rest != null) {
                val t = formatDate(rest, "HH:mm")
                _uiState.update { it.copy(driverRestUntil = rest, statusBanner = t("Вы были на линии 12 часов. Отдых до $t.", "Сиз 12 саат линияда болдуңуз. $t чейин эс алыңыз.")) }
                return
            }
            if (FeatureFlags.REAL_RIDES && photoCheckOverdue()) {
                _uiState.update { it.copy(statusBanner = t("Пройдите фотоконтроль во вкладке «Авто» — раз в 30 дней, это 2 минуты.", "«Унаа» бөлүмүндө фотоконтролдон өтүңүз — 30 күндө бир жолу, 2 эле мүнөт.")) }
                return
            }
            if (prepaidOn() && !(driverPaidLoaded && driverHistoryLoaded)) {
                _uiState.update { it.copy(statusBanner = t("Проверяем ваш счёт. Нажмите GO ещё раз через несколько секунд.", "Эсебиңиз текшерилүүдө. Бир нече секунддан кийин GO кайра басыңыз.")) }
                return
            }
            if (accountEmpty()) {
                val account = _uiState.value.driverBalance.accountSom
                _uiState.update { it.copy(statusBanner = t("На счету $account сом. Пополните счёт, чтобы выйти на линию.", "Эсепте $account сом. Линияга чыгуу үчүн эсепти толуктаңыз.")) }
                return
            }
            val limit = _uiState.value.appConfig.debtLimitSom
            val debt = _uiState.value.driverBalance.debtSom
            if (FeatureFlags.REAL_RIDES && !prepaidOn() && limit > 0 && debt > limit) {
                _uiState.update { it.copy(statusBanner = t("Долг сервису $debt сом. Оплатите его, чтобы выйти на линию.", "Кызматка карыз $debt сом. Линияга чыгуу үчүн төлөңүз.")) }
                return
            }
            DriverWorkPrefs.startOnline(appContext)
        } else {
            DriverWorkPrefs.stopOnline(appContext)
            driverOnlineTickJob?.cancel()
            _uiState.update {
                it.copy(
                    driverOnlineMinutes24h = DriverWorkPrefs.onlineMinutes24h(appContext),
                    driverRestUntil = DriverWorkPrefs.restUntil(appContext),
                    driverHomeModeOn = false,
                    driverHomeLine = emptyList(),
                    driverLastOrder = false
                )
            }
        }
        _uiState.update {
            val next = !it.driverOnline
            it.copy(
                driverOnline = next,
                statusBanner = if (next) t("Вы на линии. Ждём заказы в городе ${it.selectedCity.name}.", "Сиз линиядасыз. ${it.selectedCity.name} шаарында буйрутма күтөбүз.") else t("Вы ушли с линии.", "Сиз линиядан чыктыңыз.")
            )
        }
        // Keep receiving orders with the screen off while on the line.
        if (_uiState.value.driverOnline) startDriverOnlineTicker()
        if (_uiState.value.driverOnline) phoneJobs.keepOnLine(true)
        else phoneJobs.keepOnLine(false)
        if (FeatureFlags.REAL_RIDES) {
            generateDriverIncomingOrders(_uiState.value.selectedCity)
            syncPushToken()
            return
        }
        if (_uiState.value.driverOnline) {
            generateDriverIncomingOrders(_uiState.value.selectedCity)
        }
    }

    /** Counts time on the line; after 12 hours (and no trip in progress) the driver leaves the line. */
    private fun startDriverOnlineTicker() {
        driverOnlineTickJob?.cancel()
        driverOnlineTickJob = viewModelScope.launch {
            while (_uiState.value.driverOnline) {
                DriverWorkPrefs.beat(appContext)
                val min = DriverWorkPrefs.onlineMinutes24h(appContext)
                _uiState.update { it.copy(driverOnlineMinutes24h = min) }
                if (min >= DriverWorkPrefs.MAX_ONLINE_MIN && _uiState.value.driverAcceptedOrder == null) {
                    toggleDriverOnline()
                    _uiState.update { it.copy(statusBanner = t("12 часов на линии. Отдохните 6 часов — это для вашей безопасности.", "Линияда 12 саат болду. 6 саат эс алыңыз — бул сиздин коопсуздугуңуз үчүн.")) }
                    phoneJobs.postNotification(t("Время отдохнуть", "Эс алуу убактысы"), t("Вы были на линии 12 часов. Выйти снова можно через 6 часов.", "Сиз 12 саат линияда болдуңуз. 6 сааттан кийин кайра чыга аласыз."))
                    break
                }
                if (min == DriverWorkPrefs.MAX_ONLINE_MIN - 30) {
                    phoneJobs.postNotification(t("Осталось 30 минут", "30 мүнөт калды"), t("Скоро 12 часов на линии. Потом нужен отдых 6 часов.", "Жакында линияда 12 саат болот. Андан кийин 6 саат эс алуу керек."))
                }
                delay(60_000)
            }
        }
    }

    // --- REAL RIDES (Firestore) — dispatcher board ---

    private fun startDispatcherFeed() {
        dispatcherFeedJob?.cancel()
        dispatcherFeedJob = viewModelScope.launch {
            rides.observeActiveRides().collect { active ->
                val myPoint = _uiState.value.pickupPoint
                val board = active.map { r ->
                    r.toDriverOrder(myPoint).copy(
                        assignedDriverName = r.driverName,
                        tariffName = when (r.status) {
                            RideStatus.SEARCHING -> r.scheduledAtMillis?.let { "Предзаказ ${formatDeparture(it)}" } ?: "Ищет водителя"
                            RideStatus.BOOKED -> "Предзаказ принят ${r.scheduledAtMillis?.let { formatDeparture(it) }.orEmpty()}"
                            RideStatus.ASSIGNED -> "Водитель едет"
                            RideStatus.ARRIVED -> "Водитель на месте"
                            else -> "В поездке"
                        }
                    )
                }
                _uiState.update { it.copy(dispatcherActiveOrders = board) }
            }
        }
    }

    private fun stopDispatcherFeed() {
        dispatcherFeedJob?.cancel()
        dispatcherFeedJob = null
    }

    // --- REAL RIDES (Firestore) — driver side ---

    private fun startDriverOrderFeed(city: KgCity) {
        driverOpenRidesJob?.cancel()
        var knownIds = emptySet<String>()
        // When this phone first saw each order: priority is counted from here, not from the server clock.
        val firstSeen = mutableMapOf<String, Long>()
        loadDriverDocPhotos()
        driverOpenRidesJob = viewModelScope.launch {
            rides.loadDriverMarks()?.let { (blocked, favorites) -> DriverWorkPrefs.mergeMarks(appContext, blocked, favorites) }
            startDriverPreorders(city.name)
            // Re-checks every 5 seconds, so orders held back for a while appear on time.
            kotlinx.coroutines.flow.combine(
                rides.observeOpenRides(city.name),
                kotlinx.coroutines.flow.flow { while (true) { emit(Unit); delay(5_000) } }
            ) { list, _ -> list }.collect { all ->
                val now = upTimeMillis()
                all.forEach { firstSeen.getOrPut(it.id) { now } }
                val trips = _uiState.value.driverHistory.filter { it.status == com.example.data.firebase.RideStatus.COMPLETED }
                    .map { com.example.util.DriverLevels.Trip(it.completedAtMillis ?: it.createdAtMillis, it.driverRating) }
                // Priority points set the wait; the month's level shortens it.
                val waitMs = (com.example.util.DriverPriority.delayMs(com.example.util.DriverPriority.points(driverPriorityEarned())) -
                    com.example.util.DriverLevels.headStartMs(com.example.util.DriverLevels.level(trips, nowMillis()))).coerceAtLeast(0L)
                val myTariffs = _uiState.value.driverEnabledTariffs
                val blockedPassengers = DriverWorkPrefs.blockedPassengers(appContext)
                val open = all.filterNot { it.isFuturePreorder || it.serviceType == "INTERCITY" }.filter { it.passengerId !in blockedPassengers }
                    .filter { r -> r.serviceType == "INTERCITY" || r.tariffId == null || r.tariffId in myTariffs }
                val offeredToMe = open.filter { rides.currentUid in it.offeredTo }.map { it.id }.toSet()
                val myPoint = driverFix ?: _uiState.value.pickupPoint
                val st = _uiState.value
                val home = st.driverHomePoint
                val area = st.driverArea
                val outsideArea = area != null && KgGeoCatalog.straightKm(myPoint, area.center) > area.km
                if (outsideArea != st.driverOutsideArea) _uiState.update { it.copy(driverOutsideArea = outsideArea) }
                val favoritePassengers = DriverWorkPrefs.favoritePassengers(appContext)
                val orders = open.map { it.toDriverOrder(myPoint) }
                    // A skipped order is the other drivers' turn: it does not come straight back to this one.
                    .filterNot { o -> com.example.util.OfferSkips.hidden(skippedOffers[o.id], now) }
                    .map { o -> if (o.passengerId in favoritePassengers) o.copy(favorite = true, passengerName = "★ ${o.passengerName}") else o }
                    .filter { o -> st.driverPickupRadiusKm <= 0 || o.serviceType == ServiceType.INTERCITY || o.pickupDistanceKm <= st.driverPickupRadiusKm }
                    .filter { o -> st.driverMinPassengerRating <= 0.0 || o.passengerTrips <= 0 || o.passengerRating <= 0.0 || o.passengerRating >= st.driverMinPassengerRating }
                    .filter { o -> st.driverMinTripKm <= 0 || o.serviceType == ServiceType.INTERCITY || o.serviceType == ServiceType.FOOD || o.distanceKm >= st.driverMinTripKm }
                    .filter { o -> o.serviceType != ServiceType.FOOD || st.isCourier || st.driverTakesDelivery }
                    .filter { o -> st.driverTakesPets || o.passengerWishes?.contains("с животным") != true }
                    // "Мой район": the driver and the passenger are both inside the circle.
                    .filter { o -> area == null || o.serviceType == ServiceType.INTERCITY || (!outsideArea && KgGeoCatalog.straightKm(o.pickupPoint, area.center) <= area.km) }
                    // A courier without a car (only the "Курьер" tariff) sees only deliveries.
                    .filter { o -> st.driverAllowedTariffs != setOf("courier") || o.serviceType == ServiceType.FOOD }
                    // Without the optional documents a new order shows up a few seconds later.
                    // An order the server offers to this driver shows at once: the offer lasts only seconds.
                    .filter { o -> o.id in offeredToMe || now - (firstSeen[o.id] ?: now) >= waitMs }
                    .filter { o -> queueAllows(o, open.firstOrNull { it.id == o.id }?.createdAtMillis ?: 0L) }
                    .filter { o ->
                        // "Подождать": cheaper order, shown to drivers 3 minutes later.
                        val r = open.firstOrNull { it.id == o.id }
                        r == null || r.comment?.contains(WAIT_SAVE_MARK) != true || r.createdAtMillis <= 0L ||
                            nowMillis() - r.createdAtMillis > 3 * 60_000L
                    }
                    .filter { o ->
                        val r = open.firstOrNull { it.id == o.id }
                        r == null || !com.example.data.model.DriverMarks.heldBack(r.favoriteDrivers, rides.currentUid, r.createdAtMillis, nowMillis())
                    }
                    .sortedByDescending { o -> open.firstOrNull { it.id == o.id }?.comment?.contains(PRIORITY_MARK) == true }
                    .sortedByDescending { it.favorite }
                    .filter { o ->
                        // "По пути": the passenger waits near the road home and rides towards home.
                        !st.driverHomeModeOn || home == null ||
                            (KgGeoCatalog.haversineKm(o.dropoffPoint, home) < KgGeoCatalog.haversineKm(myPoint, home) - 1.0 &&
                                com.example.util.RouteCorridor.distanceKm(o.pickupPoint, st.driverHomeLine.ifEmpty { listOf(myPoint, home) }) <= com.example.util.RouteCorridor.HOME_KM)
                    }
                val fresh = orders.map { it.id }.toSet() - knownIds
                knownIds = orders.map { it.id }.toSet()
                _uiState.update { it.copy(driverIncomingOrders = orders.filterNot { o -> o.id == queuedRideId }, driverRadarOrders = orders.filterNot { o -> o.id == queuedRideId }) }
                if (fresh.isNotEmpty() && _uiState.value.driverAcceptedOrder == null) {
                    val first = orders.firstOrNull { it.id in fresh }
                    phoneJobs.playCue(SoundCue.DRIVER_ASSIGNED, _uiState.value.soundEnabled)
                    first?.let { vibrateForOffer(it.id) }
                    if (voiceOn() && first != null) {
                        VoiceAnnouncer.speak(appContext, "Новый заказ. Подача ${first.pickupEtaMin} минут. ${first.grossFareSom} сом.")
                    }
                    phoneJobs.postNewOrder(
                        t("Новый заказ • ${first?.grossFareSom ?: 0} сом", "Жаңы буйрутма • ${first?.grossFareSom ?: 0} сом"),
                        first?.let { "${it.pickupAddress} → ${it.dropoffAddress}" } ?: ""
                    )
                }
                if (orders.isEmpty() || _uiState.value.driverAcceptedOrder != null) {
                    phoneJobs.clearNewOrder()
                }
            }
        }
    }

    private fun stopDriverOrderFeed() {
        driverOpenRidesJob?.cancel()
        driverOpenRidesJob = null
        phoneJobs.clearNewOrder()
    }


    /** Measures the accepted order on the real road: distance, time and the line to draw. */
    private fun refineAcceptedOrderOnRoad(orderId: String) {
        viewModelScope.launch {
            val o = _uiState.value.driverAcceptedOrder?.takeIf { it.id == orderId } ?: return@launch
            val r = com.example.util.TurnByTurnNavigator.fetchRoute(o.pickupPoint, o.dropoffPoint) ?: return@launch
            _uiState.update { st ->
                val cur = st.driverAcceptedOrder
                if (cur == null || cur.id != orderId) st
                else st.copy(
                    driverAcceptedOrder = cur.copy(
                        distanceKm = (r.distanceM / 100.0).roundToInt() / 10.0,
                        durationMin = max(1, (r.durationS / 60.0).roundToInt())
                    ),
                    driverTripLine = r.line,
                    driverTripLineOrderId = orderId
                )
            }
        }
    }

    private fun SharedRide.toDriverOrder(driverPoint: GeoPoint): DriverIncomingOrder {
        val pickup = GeoPoint(pickupLat, pickupLng)
        val dropoff = GeoPoint(dropoffLat, dropoffLng)
        // Straight-line distance times a typical road factor; the accepted order is then measured on the real road.
        val tripKm = KgGeoCatalog.haversineKm(pickup, dropoff)
        val toPickupKm = max(0.1, (KgGeoCatalog.straightKm(driverPoint, pickup) * 1.28 * 10).roundToInt() / 10.0)
        val split = OwnerPayoutGatewayClient.calculateOrderSplit(
            grossSom = priceSom,
            commissionPercent = _uiState.value.ownerBankConfig.commissionPercent
        )
        val pin = comment?.substringAfterLast("PIN ", "")?.take(4).orEmpty()
        return DriverIncomingOrder(
            id = id,
            passengerName = passengerName,
            passengerRating = passengerRatingAvg ?: 0.0,
            passengerTrips = passengerTrips ?: 0,
            serviceType = when (serviceType) { "INTERCITY" -> ServiceType.INTERCITY; "FOOD" -> ServiceType.FOOD; else -> ServiceType.TAXI },
            tariffName = tariffName ?: when (serviceType) { "INTERCITY" -> "Межгород"; "FOOD" -> "Доставка"; else -> "Такси" },
            pickupAddress = pickupAddress,
            dropoffAddress = dropoffAddress,
            distanceKm = (tripKm * 10).roundToInt() / 10.0,
            durationMin = max(3, (tripKm / 0.45).roundToInt()),
            grossFareSom = priceSom,
            upfrontNetEarningsSom = split.driverNetSom,
            city = city,
            pickupPoint = pickup,
            dropoffPoint = dropoff,
            pickupEtaMin = max(1, (toPickupKm / 0.4).roundToInt()),
            pickupDistanceKm = (toPickupKm * 10).roundToInt() / 10.0,
            paymentMethodLabel = when (paymentMethod) { "CARD" -> "Оплата по карте"; "TRANSFER" -> "Оплата по карте"; else -> "Наличные или QR" },
            paidToService = paidOnline,
            passengerPin = pin.ifBlank { "—" },
            // Ordered for someone else: the driver calls the one who waits for the car.
            passengerPhone = com.example.data.firebase.recipientPhone(comment) ?: passengerPhone,
            passengerId = passengerId,
            // Only a real airport meet-and-greet gives the long free waiting; other comments do not.
            meetAndGreetSign = comment?.split(" • ")?.firstOrNull { it.startsWith("Табличка: ") }?.removePrefix("Табличка: "),
            extraShops = comment?.split(" • ")?.firstOrNull { it.startsWith(EXTRA_SHOPS_MARK) }?.removePrefix(EXTRA_SHOPS_MARK)?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty(),
            passengerWishes = comment?.split(" • ")?.filter {
                it.startsWith("Комментарий:") || it.startsWith("Подъезд/место:") || it.startsWith("Для:") ||
                    it.startsWith("Пожелания:") || it.startsWith("Нужна помощь:") || it.startsWith("Остановки:") ||
                    it.startsWith(ORDER_MARK) || it.startsWith("Ещё:") || it.startsWith("Купить") || it.startsWith("Где купить:") || it.startsWith("Покупки") ||
                    it.startsWith(PRIORITY_MARK) || it.startsWith(WAIT_SAVE_MARK)
            }
                ?.joinToString("\n")?.takeIf { it.isNotBlank() }
        )
    }

    /** Sends the driver's GPS position to the ride every 10 seconds while the trip is active. */
    private fun startDriverLocationSharing(rideId: String) {
        driverLocationJob?.cancel()
        driverLocationJob = viewModelScope.launch {
            var sentPoint: GeoPoint? = null
            var sentAt = 0L
            while (driverRideId == rideId) {
                val gps = withTimeoutOrNull(8_000) {
                    runCatching { LocationAndVoiceHelper.fetchCurrentLocation(appContext, _uiState.value.selectedCity, withAddress = false) }.getOrNull()
                }
                val now = upTimeMillis()
                if (gps != null && gps.fromRealGps && com.example.util.PresencePolicy.shouldShareOnRide(sentPoint?.let { com.example.util.TurnByTurnNavigator.meters(it, gps.point) }, now - sentAt) &&
                    rides.updateDriverLocation(rideId, gps.point.lat, gps.point.lng).isSuccess
                ) {
                    sentPoint = gps.point
                    sentAt = now
                }
                delay(10_000)
            }
        }
    }

    /** Tells the driver when the passenger cancels the accepted order. */
    private fun watchDriverRide(rideId: String) {
        driverRideWatchJob?.cancel()
        driverRideWatchJob = viewModelScope.launch {
            rides.observeRide(rideId).collect { shared ->
                val req = shared?.routeRequest?.takeIf { it.status == "pending" }
                if (req != null && _uiState.value.driverRouteRequest != req) {
                    if (DriverWorkPrefs.orderVibration(appContext)) phoneJobs.vibrateNewOrder()
                    phoneJobs.postNotification(t("Пассажир хочет изменить маршрут", "Жүргүнчү маршрутту өзгөрткүсү келет"), t("${req.dropoffAddress} • ${req.priceSom} сом", "${req.dropoffAddress} • ${req.priceSom} сом"))
                    if (voiceOn()) VoiceAnnouncer.speak(appContext, "Пассажир хочет изменить маршрут")
                }
                _uiState.update { it.copy(driverRouteRequest = req) }
                // Before the trip starts the passenger may change the address without asking.
                val mine = _uiState.value.driverAcceptedOrder
                if (shared != null && mine != null && mine.id == rideId &&
                    (shared.status == RideStatus.ASSIGNED || shared.status == RideStatus.ARRIVED) &&
                    GeoPoint(shared.dropoffLat, shared.dropoffLng) != mine.dropoffPoint
                ) {
                    val address = shared.stopAddress?.takeIf { it.isNotBlank() }?.let { "$it → ${shared.dropoffAddress}" } ?: shared.dropoffAddress
                    val split = OwnerPayoutGatewayClient.calculateOrderSplit(shared.priceSom, _uiState.value.ownerBankConfig.commissionPercent)
                    val text = t("Пассажир изменил адрес. Новая цена ${shared.priceSom} сом", "Жүргүнчү даректи өзгөрттү. Жаңы баа ${shared.priceSom} сом")
                    if (DriverWorkPrefs.orderVibration(appContext)) phoneJobs.vibrateNewOrder()
                    phoneJobs.postNotification(text, address)
                    if (voiceOn()) VoiceAnnouncer.speak(appContext, "Пассажир изменил адрес")
                    _uiState.update {
                        it.copy(
                            driverAcceptedOrder = mine.copy(
                                dropoffAddress = address,
                                dropoffPoint = GeoPoint(shared.dropoffLat, shared.dropoffLng),
                                grossFareSom = shared.priceSom,
                                upfrontNetEarningsSom = split.driverNetSom
                            ),
                            statusBanner = text
                        )
                    }
                }
                // The passenger switched between cash and transfer: show it on the order.
                val order = _uiState.value.driverAcceptedOrder
                if (shared != null && order != null && order.id == rideId && shared.paidOnline && !order.paidToService) {
                    val text = t("Пассажир оплатил картой. Деньги с него не берите.", "Жүргүнчү карта менен төлөдү. Андан акча албаңыз.")
                    phoneJobs.postNotification(text, shared.pickupAddress)
                    _uiState.update { it.copy(driverAcceptedOrder = order.copy(paymentMethodLabel = "Оплата по карте", paidToService = true), statusBanner = text) }
                } else if (shared != null && order != null && order.id == rideId && shared.paymentMethod != "CARD") {
                    val label = if (shared.paymentMethod == "TRANSFER") "Оплата по карте" else "Наличные или QR"
                    val switched = order.paymentMethodLabel != label && (label == "Оплата по карте" || order.paymentMethodLabel == "Оплата по карте")
                    if (switched) {
                        val text = if (label == "Оплата по карте") t("Пассажир оплатит на вашу карту", "Жүргүнчү картаңызга төлөйт") else t("Пассажир оплатит наличными", "Жүргүнчү накталай төлөйт")
                        phoneJobs.postNotification(text, shared.pickupAddress)
                        _uiState.update { it.copy(driverAcceptedOrder = order.copy(paymentMethodLabel = label), statusBanner = text) }
                    }
                }
                // The driver's own cancel is seen here first: it is not the passenger's.
                if (shared?.status == RideStatus.CANCELLED && driverRideId == rideId && !driverSteps.waits(rideId, RideStatus.CANCELLED)) {
                    finishDriverRealRide()
                    applyDriverCancel()
                    phoneJobs.postNotification(t("Пассажир отменил заказ", "Жүргүнчү буйрутманы жокко чыгарды"), shared.pickupAddress)
                    _uiState.update { it.copy(statusBanner = t("Пассажир отменил заказ. Вы снова на линии.", "Жүргүнчү буйрутманы жокко чыгарды. Сиз кайра линиядасыз.")) }
                }
            }
        }
    }

    private fun finishDriverRealRide() {
        driverChatJob?.cancel()
        driverChatJob = null
        driverRideWatchJob?.cancel()
        driverRideWatchJob = null
        driverRideId = null
        driverLocationJob?.cancel()
        driverLocationJob = null
    }

    /** Sends a step of the driver's trip. The page moves ([done]) only when the server has it, even if that is much later. */
    private fun sendDriverStep(status: String, button: String, send: suspend () -> Result<Int>, done: (Int) -> Unit) {
        val id = driverRideId ?: return
        com.example.util.Busy.launch(viewModelScope, button) {
            val answered = driverSteps.send(id, status) {
                val res = send()
                if (driverRideId == id) res.fold(done) {
                    // Refused: the order may have changed meanwhile, so it is read afresh.
                    watchDriverRide(id)
                    _uiState.update { it.copy(statusBanner = t("Нет связи с сервером. Попробуйте ещё раз.", "Сервер менен байланыш жок. Кайра аракет кылыңыз.")) }
                }
            }
            if (!answered) _uiState.update { it.copy(statusBanner = t("Нет связи. Отправим сами, когда появится интернет.", "Байланыш жок. Интернет пайда болгондо өзүбүз жөнөтөбүз.")) }
        }
    }

    fun acceptDriverOrder(order: DriverIncomingOrder) {
        phoneJobs.stopOrderVibration()
        if (!FeatureFlags.REAL_RIDES) {
            applyAcceptedDriverOrder(order)
            return
        }
        if (driverRideId != null) return
        if (!canAfford(order)) return
        com.example.util.Busy.launch(viewModelScope, "accept") {
            val res = rides.acceptAsDriver(
                rideId = order.id,
                driverName = _uiState.value.profile.displayName,
                driverCar = verifiedDriverCar,
                driverPlate = verifiedDriverPlate,
                driverPayPhone = driverPhoneForOrders(),
                driverRatingAvg = _uiState.value.driverRatingAvg,
                driverTrips = _uiState.value.driverHistory.count { it.status == RideStatus.COMPLETED },
                driverDeaf = _uiState.value.driverDeafMode
            )
            res.onSuccess {
                DriverWorkPrefs.countOffer(appContext, accepted = true)
                _uiState.update { it.copy(driverAcceptancePercent = DriverWorkPrefs.acceptanceRate(appContext)) }
                // Already on the screen when the list of rides was faster than this answer.
                if (driverRideId != order.id) {
                    driverRideId = order.id
                    applyAcceptedDriverOrder(order)
                    startDriverLocationSharing(order.id)
                    watchDriverRide(order.id)
                    startDriverChat(order.id)
                }
            }.onFailure { e ->
                _uiState.update {
                    it.copy(
                        driverIncomingOrders = it.driverIncomingOrders.filterNot { o -> o.id == order.id },
                        // Our own messages are in Russian; a database error text would mean nothing to the driver.
                        statusBanner = e.message?.takeIf { m -> m.any { c -> c in 'А'..'я' } }
                            ?: t("Не удалось принять заказ", "Буйрутма кабыл алынбай калды")
                    )
                }
            }
        }
    }

    private fun applyAcceptedDriverOrder(order: DriverIncomingOrder) {
        phoneJobs.clearNewOrder()
        driverWaitingTimerJob?.cancel()
        phoneJobs.playCue(SoundCue.DRIVER_ASSIGNED, _uiState.value.soundEnabled)
        val effectiveOrder = if (_uiState.value.driverShiftPass != DriverShiftPass.NONE) {
            order.copy(upfrontNetEarningsSom = order.grossFareSom)
        } else order
        val initPassengerMsg = DriverChatMessage(
            id = "drv_chat_init_${order.id}",
            fromPassenger = true,
            originalText = "Здравствуйте! Жду вас у точки «${order.pickupAddress.substringBefore(",")}»."
        )
        _uiState.update {
            it.copy(
                driverCoffeeBreakActive = false,
                driverAcceptedOrder = effectiveOrder,
                driverOrderStage = DriverOrderStage.EN_ROUTE_TO_PICKUP,
                driverOrderWaitingSeconds = 0,
                driverBackToBackOffer = null,
                driverActiveOrderMessages = if (FeatureFlags.REAL_RIDES) emptyList() else listOf(initPassengerMsg),
                driverActivityScore = (it.driverActivityScore + 2).coerceAtMost(100),
                driverIncomingOrders = it.driverIncomingOrders.filterNot { o -> o.id == order.id },
                driverTripLine = emptyList(),
                driverTripLineOrderId = null,
                statusBanner = t("Заказ принят! До пассажира ${order.pickupEtaMin} мин", "Буйрутма кабыл алынды! Жүргүнчүгө чейин ${order.pickupEtaMin} мүн")
            )
        }
        refineAcceptedOrderOnRoad(order.id)
    }

    /** Orders this driver skipped or did not take in time, and when. */
    private val skippedOffers = mutableMapOf<String, Long>()

    /** A new order shakes the phone until it is taken, skipped, gone or the ten seconds end. */
    fun vibrateForOffer(orderId: String) {
        if (DriverWorkPrefs.orderVibration(appContext) || !_uiState.value.soundEnabled) phoneJobs.startOrderVibration(orderId)
    }

    fun skipDriverOrder(order: DriverIncomingOrder) {
        phoneJobs.stopOrderVibration()
        skippedOffers[order.id] = upTimeMillis()
        DriverWorkPrefs.countOffer(appContext, accepted = false)
        _uiState.update { it.copy(driverAcceptancePercent = DriverWorkPrefs.acceptanceRate(appContext)) }
        _uiState.update {
            val remaining = it.driverIncomingOrders.filterNot { o -> o.id == order.id }
            it.copy(
                driverActivityScore = (it.driverActivityScore - 4).coerceAtLeast(0),
                driverIncomingOrders = remaining,
                driverRadarOrders = it.driverRadarOrders.filterNot { o -> o.id == order.id },
                statusBanner = t("Заказ пропущен", "Буйрутма өткөрүлдү")
            )
        }
        if (_uiState.value.driverIncomingOrders.isEmpty()) {
            generateDriverIncomingOrders(_uiState.value.selectedCity)
        }
    }

    private val autoTrip = com.example.util.AutoTripStatus()

    /** Moves the trip to "На месте" or "Поехали" by the car's position, if the driver switched that on. */
    private fun autoAdvanceTrip(point: com.example.data.model.GeoPoint) {
        val order = _uiState.value.driverAcceptedOrder
        val stage = _uiState.value.driverOrderStage
        if (!FeatureFlags.REAL_RIDES || driverRideId == null || order == null || stage == DriverOrderStage.IN_TRIP) {
            autoTrip.reset()
            stopArriving()
            return
        }
        val step = autoTrip.onFix(
            KgGeoCatalog.straightKm(point, order.pickupPoint), stage == DriverOrderStage.WAITING_AT_PICKUP,
            DriverWorkPrefs.autoArrive(appContext), DriverWorkPrefs.autoStart(appContext)
        )
        when {
            step == com.example.util.AutoTripStatus.Step.ARRIVE -> startArriving(order.id)
            step == com.example.util.AutoTripStatus.Step.START && "stage" !in com.example.util.Busy -> advanceDriverOrderStage()
            // Drove past: the slide goes back.
            KgGeoCatalog.straightKm(point, order.pickupPoint) > com.example.util.AutoTripStatus.NEAR_KM -> stopArriving()
        }
    }

    private var arrivingJob: kotlinx.coroutines.Job? = null
    private var arrivingOrderId: String? = null

    /** At the pickup point: "На месте" slides over, then the client is told. Runs with the app in the background too. */
    private fun startArriving(orderId: String) {
        if (arrivingJob?.isActive == true && arrivingOrderId == orderId) return
        arrivingJob?.cancel()
        arrivingOrderId = orderId
        com.example.util.DriverNav.arrivingSince = upTimeMillis()
        arrivingJob = viewModelScope.launch {
            delay(com.example.util.DriverNav.ARRIVE_SLIDE_MS)
            com.example.util.DriverNav.arrivingSince = null
            val st = _uiState.value
            // Not if the driver has slid it already, or the order is gone.
            if (st.driverAcceptedOrder?.id == orderId && st.driverOrderStage == DriverOrderStage.EN_ROUTE_TO_PICKUP && "stage" !in com.example.util.Busy) advanceDriverOrderStage()
        }
    }

    private fun stopArriving() {
        arrivingJob?.cancel()
        arrivingJob = null
        com.example.util.DriverNav.arrivingSince = null
    }

    fun advanceDriverOrderStage() {
        _uiState.value.driverAcceptedOrder ?: return
        val stage = _uiState.value.driverOrderStage
        if (driverRideId == null || stage == DriverOrderStage.IN_TRIP) {
            applyDriverStageAdvance()
            return
        }
        val id = driverRideId ?: return
        val arrives = stage == DriverOrderStage.EN_ROUTE_TO_PICKUP
        sendDriverStep(if (arrives) RideStatus.ARRIVED else RideStatus.IN_PROGRESS, "stage", { if (arrives) rides.setArrived(id).map { 0 } else rides.startTripWithWaiting(id, paidWaitingFeeSom()) }) { added ->
            if (_uiState.value.driverOrderStage == stage) {
                if (!arrives && _uiState.value.driverAcceptedOrder?.serviceType == ServiceType.FOOD) shopRepo.onTheWay(id, _uiState.value.driverAcceptedOrder?.extraShops.orEmpty())
                applyDriverStageAdvance()
                if (added > 0) addWaitingFee(added)
            }
        }
    }

    /** 4 minutes free (45 for an airport meet-and-greet), then 8 som a minute, at most 400. */
    private fun paidWaitingFeeSom(): Int {
        val st = _uiState.value
        val order = st.driverAcceptedOrder ?: return 0
        val free = if (!order.meetAndGreetSign.isNullOrBlank()) 45 * 60 else com.example.data.model.FREE_WAIT_SECONDS
        val minutes = ((st.driverOrderWaitingSeconds - free).coerceAtLeast(0) + 59) / 60
        return (minutes * 8).coerceAtMost(400)
    }

    private fun addWaitingFee(feeSom: Int) {
        _uiState.update { st ->
            val order = st.driverAcceptedOrder ?: return@update st
            val gross = order.grossFareSom + feeSom
            st.copy(
                driverAcceptedOrder = order.copy(
                    grossFareSom = gross,
                    upfrontNetEarningsSom = OwnerPayoutGatewayClient.calculateOrderSplit(gross, st.ownerBankConfig.commissionPercent).driverNetSom
                ),
                statusBanner = t("Платное ожидание +$feeSom сом добавлено. Цена поездки: $gross сом", "Акы төлөнүүчү күтүү +$feeSom сом кошулду. Сапардын баасы: $gross сом")
            )
        }
    }

    private fun applyDriverStageAdvance() {
        val currentOrder = _uiState.value.driverAcceptedOrder ?: return
        when (_uiState.value.driverOrderStage) {
            DriverOrderStage.EN_ROUTE_TO_PICKUP -> {
                phoneJobs.playCue(SoundCue.DRIVER_ARRIVED, _uiState.value.soundEnabled)
                _uiState.update {
                    it.copy(
                        driverOrderStage = DriverOrderStage.WAITING_AT_PICKUP,
                        driverOrderWaitingSeconds = 0,
                        statusBanner = t("Вы на месте! Бесплатное ожидание 4:00 запущено", "Сиз жеттиңиз! 4:00 акысыз күтүү башталды")
                    )
                }
                startDriverWaitingTimer()
            }
            DriverOrderStage.WAITING_AT_PICKUP -> {
                driverWaitingTimerJob?.cancel()
                val city = _uiState.value.selectedCity
                // Propose a realistic Back-to-Back ("По цепочке") next order near dropoff!
                val chainedNext = DriverIncomingOrder(
                    id = "chain_${nowMillis()}",
                    passengerName = "Нурбек К.",
                    passengerRating = 4.95,
                    serviceType = ServiceType.TAXI,
                    tariffName = "Комфорт",
                    pickupAddress = "Рядом с ${currentOrder.dropoffAddress.substringBefore(",")}",
                    dropoffAddress = city.landmarks.lastOrNull()?.name ?: "Аэропорт Манас (FRU)",
                    distanceKm = 7.6,
                    durationMin = 15,
                    grossFareSom = 360,
                    upfrontNetEarningsSom = OwnerPayoutGatewayClient.calculateOrderSplit(
                        grossSom = 360,
                        commissionPercent = _uiState.value.ownerBankConfig.commissionPercent,
                        commissionFreeShiftActive = _uiState.value.driverShiftPass != DriverShiftPass.NONE
                    ).driverNetSom,
                    surgeLabel = "x1.3",
                    city = city.name,
                    pickupPoint = currentOrder.dropoffPoint,
                    dropoffPoint = city.landmarks.lastOrNull()?.point ?: city.center,
                    pickupEtaMin = 2,
                    pickupDistanceKm = 0.6,
                    paymentMethodLabel = "MBank",
                    passengerPin = "6194"
                )
                _uiState.update {
                    it.copy(
                        driverOrderStage = DriverOrderStage.IN_TRIP,
                        // Chained orders are made up, so they are offered only in demo mode.
                        driverBackToBackOffer = if (!FeatureFlags.REAL_RIDES && it.driverQueuedNextOrder == null) chainedNext else null,
                        statusBanner = if (FeatureFlags.REAL_RIDES) t("Поездка началась. Хорошей дороги!", "Сапар башталды. Жолуңуз шыдыр болсун!")
                        else t("Поездка началась! Доступен заказ по цепочке рядом с высадкой", "Сапар башталды! Түшүрүү жерине жакын кезектеги буйрутма жеткиликтүү")
                    )
                }
            }
            DriverOrderStage.IN_TRIP -> {
                completeDriverOrder()
            }
        }
    }

    private fun startDriverWaitingTimer() {
        driverWaitingTimerJob?.cancel()
        driverWaitingTimerJob = viewModelScope.launch {
            while (_uiState.value.driverOrderStage == DriverOrderStage.WAITING_AT_PICKUP &&
                _uiState.value.driverAcceptedOrder != null
            ) {
                delay(1000)
                _uiState.update { it.copy(driverOrderWaitingSeconds = it.driverOrderWaitingSeconds + 1) }
            }
        }
    }

    fun cancelDriverAcceptedOrder() = cancelDriverAcceptedOrderWithReason(null)

    fun cancelDriverAcceptedOrderWithReason(reason: String?) {
        if (driverRideId != null) {
            val id = driverRideId ?: return
            sendDriverStep(RideStatus.CANCELLED, "cancel", { rides.setStatusAsDriver(id, RideStatus.CANCELLED, reason).map { 0 } }) {
                finishDriverRealRide()
                applyDriverCancel()
            }
            return
        }
        applyDriverCancel()
    }

    private fun applyDriverCancel() {
        driverWaitingTimerJob?.cancel()
        val queued = _uiState.value.driverQueuedNextOrder
        _uiState.update {
            it.copy(
                driverAcceptedOrder = queued,
                driverQueuedNextOrder = null,
                driverBackToBackOffer = null,
                driverOrderStage = DriverOrderStage.EN_ROUTE_TO_PICKUP,
                driverOrderWaitingSeconds = 0,
                driverActivityScore = (it.driverActivityScore - 8).coerceAtLeast(0),
                statusBanner = if (queued != null) t("Заказ отменён. Едем к следующему пассажиру.", "Буйрутма жокко чыгарылды. Кийинки жүргүнчүгө барабыз.") else t("Заказ отменён", "Буйрутма жокко чыгарылды")
            )
        }
        if (queued != null) promoteQueuedRide()
        generateDriverIncomingOrders(_uiState.value.selectedCity)
    }

    /** The courier photographed the handed-over delivery; the photo is kept with the ride. */
    fun saveDeliveryPhoto(uri: com.example.data.firebase.PhotoRef, onSaved: () -> Unit) {
        val id = driverRideId ?: return onSaved()
        viewModelScope.launch {
            val photo = com.example.data.firebase.encodePhoto(appContext, uri)
            if (photo == null) {
                _uiState.update { it.copy(statusBanner = t("Фото не получилось, снимите ещё раз", "Сүрөт чыкпай калды, кайра тартыңыз")) }
                return@launch
            }
            shopRepo.delivered(id, rides.currentUid.orEmpty(), photo, _uiState.value.driverAcceptedOrder?.extraShops.orEmpty())
            onSaved()
        }
    }

    fun completeDriverOrder() {
        if (driverRideId != null) {
            val id = driverRideId ?: return
            sendDriverStep(RideStatus.COMPLETED, "stage", { rides.setStatusAsDriver(id, RideStatus.COMPLETED).map { 0 } }) {
                finishDriverRealRide()
                applyDriverComplete()
                promoteQueuedRide()
            }
            return
        }
        applyDriverComplete()
    }

    private fun applyDriverComplete() {
        val order = _uiState.value.driverAcceptedOrder ?: return
        val queuedNext = _uiState.value.driverQueuedNextOrder
        driverWaitingTimerJob?.cancel()
        phoneJobs.playCue(SoundCue.TRIP_COMPLETED, _uiState.value.soundEnabled)
        val extraWaitMin = ((_uiState.value.driverOrderWaitingSeconds - com.example.data.model.FREE_WAIT_SECONDS).coerceAtLeast(0) + 59) / 60
        // In real rides the waiting fee is already inside the fare.
        val waitBonus = if (FeatureFlags.REAL_RIDES) 0 else extraWaitMin * 8
        val newDone = _uiState.value.driverQuestTripsDone + 1
        // The made-up quest is for the demo; the real daily goal is set by the owner and counted in the balance.
        val questBonus = if (!FeatureFlags.REAL_RIDES && newDone == 12) 800 else 0
        val config = _uiState.value.appConfig
        val goalBonus = if (FeatureFlags.REAL_RIDES && newDone == config.goalTrips) config.goalBonusSom else 0
        val shiftFree = _uiState.value.driverShiftPass != DriverShiftPass.NONE
        val split = OwnerPayoutGatewayClient.calculateOrderSplit(
            grossSom = order.grossFareSom,
            commissionPercent = _uiState.value.ownerBankConfig.commissionPercent,
            commissionFreeShiftActive = shiftFree
        )
        val baseNet = split.driverNetSom
        val earned = baseNet + waitBonus + questBonus
        _uiState.update {
            val updatedWeek = it.driverWeeklyEarnings.mapIndexed { idx, pair ->
                if (idx == it.driverWeeklyEarnings.lastIndex) pair.first to (pair.second + earned) else pair
            }
            it.copy(
                driverAcceptedOrder = queuedNext,
                driverQueuedNextOrder = null,
                driverBackToBackOffer = null,
                driverOrderStage = DriverOrderStage.EN_ROUTE_TO_PICKUP,
                driverOrderWaitingSeconds = 0,
                // The window after the trip shows both: the whole sum and what stays.
                driverPendingPassengerRating = order.copy(grossFareSom = order.grossFareSom + waitBonus + questBonus, upfrontNetEarningsSom = earned),
                driverTodayEarningsSom = it.driverTodayEarningsSom + earned,
                driverWeeklyEarnings = updatedWeek,
                driverQuestTripsDone = newDone,
                statusBanner = when {
                    queuedNext != null -> t("Поездка завершена (+$earned с)! Переход к заказу по цепочке", "Сапар аяктады (+$earned с)! Кезектеги буйрутмага өтүү")
                    questBonus > 0 -> t("Квест выполнен! +$earned сом!", "Тапшырма аткарылды! +$earned сом!")
                    goalBonus > 0 -> t("Цель дня выполнена! Бонус $goalBonus сом.", "Күндүк максат аткарылды! Бонус $goalBonus сом.")
                    else -> t("Поездка завершена! Ваш заработок $earned сом", "Сапар аяктады! Кирешеңиз $earned сом")
                }
            )
        }
        recordOwnerCommissionSplit(
            orderId = order.id,
            sourceLabel = "${order.tariffName} (Водитель)",
            city = order.city,
            grossSom = order.grossFareSom,
            commissionFreeShift = shiftFree
        )
        if (queuedNext == null) {
            generateDriverIncomingOrders(_uiState.value.selectedCity)
        }
        if (_uiState.value.driverLastOrder && _uiState.value.driverOnline && queuedNext == null) {
            toggleDriverOnline()
            _uiState.update { it.copy(statusBanner = t("Последний заказ выполнен. Вы ушли с линии.", "Акыркы буйрутма аткарылды. Сиз линиядан чыктыңыз.")) }
        }
    }

    fun acceptBackToBackOrder() {
        val offer = _uiState.value.driverBackToBackOffer ?: return
        _uiState.update {
            it.copy(
                driverQueuedNextOrder = offer,
                driverBackToBackOffer = null,
                driverActivityScore = (it.driverActivityScore + 2).coerceAtMost(100),
                statusBanner = t("Заказ по цепочке (+${offer.shownSom} с) принят! Начнётся после высадки", "Кезектеги буйрутма (+${offer.shownSom} с) кабыл алынды! Түшүргөндөн кийин башталат")
            )
        }
    }

    fun declineBackToBackOrder() {
        _uiState.update {
            it.copy(
                driverBackToBackOffer = null,
                statusBanner = t("Заказ по цепочке пропущен", "Кезектеги буйрутма өткөрүлдү")
            )
        }
    }

    fun purchaseDriverShiftPass(pass: DriverShiftPass) {
        if (!FeatureFlags.DRIVER_SHIFT_PASSES) {
            showComingSoon("Абонементы для водителей")
            return
        }
        val prevPass = _uiState.value.driverShiftPass
        if (pass == prevPass) return
        val pct = _uiState.value.ownerBankConfig.commissionPercent
        _uiState.update { state ->
            val cost = if (pass != DriverShiftPass.NONE) pass.costSom else 0
            val nextBalance = (state.driverTodayEarningsSom - cost).coerceAtLeast(0)
            state.copy(
                driverShiftPass = pass,
                driverTodayEarningsSom = nextBalance,
                statusBanner = if (pass == DriverShiftPass.NONE) {
                    t("Возвращена стандартная комиссия $pct% с заказа", "Буйрутмадан кадимки $pct% комиссия кайтарылды")
                } else {
                    t("Куплена ${pass.title} (-${pass.costSom} с) • Комиссия сервиса 0%!", "${pass.title} сатып алынды (-${pass.costSom} с) • Кызмат комиссиясы 0%!")
                }
            )
        }
        if (pass != DriverShiftPass.NONE && pass.costSom > 0) {
            recordOwnerCommissionSplit(
                orderId = "shift_${nowMillis()}",
                sourceLabel = "Смена: ${pass.title} (100% владельцу)",
                city = _uiState.value.selectedCity.name,
                grossSom = pass.costSom,
                forceFullOwnerShare = true
            )
        }
    }

    fun toggleDriverCoffeeBreak() {
        if (!FeatureFlags.DEMO_EXTRAS) return
        _uiState.update {
            val next = !it.driverCoffeeBreakActive
            it.copy(
                driverCoffeeBreakActive = next,
                statusBanner = if (next) t("Пауза «Кофе-брейк»: заказы приостановлены, линия сохранена", "«Кофе тыныгуу»: буйрутмалар токтотулду, линия сакталды") else t("Пауза завершена — вы снова принимаете заказы!", "Тыныгуу бүттү — сиз кайра буйрутма аласыз!")
            )
        }
    }

    fun sendDriverSideChatMessage(text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        val realId = driverRideId
        if (FeatureFlags.REAL_RIDES && realId != null) {
            viewModelScope.launch {
                if (rides.sendMessage(realId, clean, "driver").isFailure) {
                    _uiState.update { it.copy(statusBanner = t("Сообщение не отправлено: нет связи.", "Билдирүү жөнөтүлгөн жок: байланыш жок.")) }
                }
            }
            return
        }
        val drvMsg = DriverChatMessage(
            id = "dc_drv_${nowMillis()}",
            fromPassenger = false,
            originalText = clean
        )
        _uiState.update { it.copy(driverActiveOrderMessages = it.driverActiveOrderMessages + drvMsg) }
        viewModelScope.launch {
            delay(1000)
            val reply = when {
                clean.contains("шлагбаум", true) -> "Спасибо, уже иду к шлагбауму!"
                clean.contains("на месте", true) || clean.contains("күтүп", true) -> "Выхожу через 1 минуту."
                else -> "Хорошо, понял вас, спасибо!"
            }
            val passMsg = DriverChatMessage(
                id = "dc_pas_${nowMillis()}",
                fromPassenger = true,
                originalText = reply
            )
            _uiState.update { it.copy(driverActiveOrderMessages = it.driverActiveOrderMessages + passMsg) }
        }
    }

    /** One chat text into RU / KG / EN (null if it did not work). */
    suspend fun translateChatText(text: String, lang: String): String? =
        aiAssistant.translateChatMessageOrNull(text, lang, _uiState.value.offlineMode)

    fun translateDriverSideChat() {
        val target = _uiState.value.chatTranslateTargetLang
        val offline = _uiState.value.offlineMode
        val msgs = _uiState.value.driverActiveOrderMessages
        if (msgs.isEmpty() || _uiState.value.chatTranslating) return
        _uiState.update { it.copy(chatTranslating = true) }
        viewModelScope.launch {
            val translated = msgs.map { m ->
                m.copy(translatedText = aiAssistant.translateChatMessageOrNull(m.originalText, target, offline))
            }
            val failed = translated.any { it.translatedText == null }
            _uiState.update {
                it.copy(
                    driverActiveOrderMessages = translated,
                    chatTranslating = false,
                    statusBanner = if (failed) t("Перевод не получился. Проверьте интернет.", "Которуу болгон жок. Интернетти текшериңиз.") else t("Чат переведён на $target", "Чат $target тилине которулду")
                )
            }
        }
    }

    fun toggleCarpoolMode() {
        if (!FeatureFlags.DEMO_EXTRAS) return
        _uiState.update {
            val next = !it.carpoolModeEnabled
            it.copy(
                carpoolModeEnabled = next,
                statusBanner = if (next) t("Попутчик «Вместе» включён: экономия -30% по пути!", "«Бирге» жолдошу күйгүзүлдү: жолдо -30% үнөм!") else t("Режим «Вместе» выключен", "«Бирге» режими өчүрүлдү")
            )
        }
    }

    fun requestAiTourGuide(topic: String) {
        if (!FeatureFlags.AI_TOUR_GUIDE) {
            showComingSoon("ИИ-гид")
            return
        }
        _uiState.update { it.copy(tourGuideTopic = topic, tourGuideLoading = true) }
        viewModelScope.launch {
            val story = aiAssistant.generateTourGuideStory(
                topic = topic,
                languageCode = _uiState.value.language.code,
                offlineMode = _uiState.value.offlineMode
            )
            _uiState.update { it.copy(tourGuideText = story, tourGuideLoading = false) }
        }
    }

    fun trackFamilyMember(member: LocalFamilyMemberEntity) {
        _uiState.update {
            it.copy(
                statusBanner = t("Чтобы видеть поездку ${member.name}, попросите нажать «Поделиться» во время поездки.", "${member.name} сапарын көрүү үчүн сапар учурунда «Бөлүшүү» басуусун сураныңыз.")
            )
        }
    }

    fun submitDriverPassengerRating(stars: Int, reasons: List<String> = emptyList(), blockPassenger: Boolean = false, favoritePassenger: Boolean = false) {
        val rated = _uiState.value.driverPendingPassengerRating
        if (FeatureFlags.REAL_RIDES && rated != null && stars in 1..5) {
            viewModelScope.launch { rides.ratePassenger(rated.id, stars, reasons) }
            if ((blockPassenger || favoritePassenger) && rated.passengerId.isNotBlank()) {
                if (blockPassenger) DriverWorkPrefs.blockPassenger(appContext, rated.passengerId)
                else DriverWorkPrefs.favoritePassenger(appContext, rated.passengerId)
                viewModelScope.launch { rides.saveDriverMarks(DriverWorkPrefs.blockedPassengers(appContext), DriverWorkPrefs.favoritePassengers(appContext)) }
            }
        }
        _uiState.update {
            it.copy(
                driverPendingPassengerRating = null,
                statusBanner = if (rated != null) t("Оценка $stars★ учтена в рейтинге: ${rated.passengerName}", "$stars★ баа рейтингге эсепке алынды: ${rated.passengerName}") else null
            )
        }
    }

    fun toggleDriverAutoAccept() {
        if (!FeatureFlags.DEMO_EXTRAS) return
        _uiState.update {
            val next = !it.driverAutoAccept
            it.copy(
                driverAutoAccept = next,
                statusBanner = if (next) t("Автоприём заказов включён (+2 к приоритету)", "Буйрутмаларды авто кабыл алуу күйгүзүлдү (артыкчылыкка +2)") else t("Автоприём заказов выключен", "Буйрутмаларды авто кабыл алуу өчүрүлдү")
            )
        }
    }

    fun toggleDriverTariff(tariffId: String) {
        _uiState.update { state ->
            // Only tariffs the owner approved for this car can be switched on.
            // Hourly work is the driver's own choice.
            if (tariffId != "hourly" && state.driverAllowedTariffs.isNotEmpty() && tariffId !in state.driverAllowedTariffs) {
                return@update state.copy(statusBanner = t("Ваше авто не подходит для этого тарифа", "Унааңыз бул тарифке туура келбейт"))
            }
            val current = state.driverEnabledTariffs
            val next = if (tariffId in current && current.size > 1) current - tariffId else current + tariffId
            DriverWorkPrefs.saveTariffChoice(appContext, tariffId, tariffId in next)
            state.copy(driverEnabledTariffs = next)
        }
    }

    fun passDriverPhotoControl() {
        _uiState.update {
            it.copy(
                statusBanner = t("Фотоконтроль авто пройден • +2 к приоритету Яндекс/KG Pro", "Унаанын фотоконтролу өттү • артыкчылыкка +2")
            )
        }
    }

    fun addMaintenanceLog(vehicle: String, service: String, dueKm: Int, currentKm: Int, liters: Double) {
        val item = LocalMaintenanceEntity(
            id = "maint_${nowMillis()}",
            vehicleName = vehicle.ifBlank { "Моё авто" },
            serviceTitle = service.ifBlank { "Плановое ТО" },
            dueMileageKm = dueKm.coerceAtLeast(1000),
            currentMileageKm = currentKm.coerceAtLeast(0),
            fuelLitersPer100Km = liters.coerceIn(2.0, 35.0),
            completed = false
        )
        if (dueKm - currentKm <= 1500) {
            phoneJobs.postNotification(
                t("Напоминание ТО: ${item.vehicleName}", "ТТ эскертүүсү: ${item.vehicleName}"),
                t("${item.serviceTitle} через ${max(0, dueKm - currentKm)} км!", "${item.serviceTitle} ${max(0, dueKm - currentKm)} км кийин!"),
                isHighPriority = false
            )
        }
        viewModelScope.launch {
            dao.upsertMaintenance(item)
            if (_uiState.value.isSignedIn) firestoreSync.syncMaintenance(item)
        }
    }

    fun toggleMaintenanceComplete(item: LocalMaintenanceEntity) {
        val updated = item.copy(completed = !item.completed)
        viewModelScope.launch {
            dao.upsertMaintenance(updated)
            if (_uiState.value.isSignedIn) firestoreSync.syncMaintenance(updated)
        }
    }

    // --- VOICE COMMANDS ---

    fun handleVoiceCommand(spokenText: String) {
        val clean = spokenText.trim()
        if (clean.isBlank()) return
        val lower = clean.lowercase()
        if (_uiState.value.role == AppRole.DRIVER) {
            when {
                lower.contains("принять") || lower.contains("accept") -> {
                    _uiState.value.driverIncomingOrders.firstOrNull()?.let { acceptDriverOrder(it) }
                }
                lower.contains("заверш") || lower.contains("complete") -> completeDriverOrder()
                lower.contains("лини") || lower.contains("online") -> toggleDriverOnline()
                else -> _uiState.update { it.copy(statusBanner = t("Голосовая команда: «$clean»", "Үн буйругу: «$clean»")) }
            }
            return
        }
        // Passenger Voice-to-Ride AI Intent Parser (Gemini 3.8 Flash + offline fallback)
        _uiState.update { it.copy(voiceOrderParsing = true) }
        viewModelScope.launch {
            val s = _uiState.value
            val intent = aiAssistant.parseVoiceOrderCommand(clean, s.selectedCity.name, s.offlineMode)
            val allLandmarks = KgGeoCatalog.cities.flatMap { it.landmarks }

            val matchedPickup = intent.pickupQuery?.let { q ->
                allLandmarks.firstOrNull {
                    it.name.contains(q, ignoreCase = true) || q.contains(it.name.substringBefore(" "), ignoreCase = true)
                }
            }
            val matchedDropoff = intent.dropoffQuery?.let { q ->
                allLandmarks.firstOrNull {
                    it.name.contains(q, ignoreCase = true) || q.contains(it.name.substringBefore(" "), ignoreCase = true)
                }
            }

            // The city stays the one detected by GPS.

            _uiState.update { cur ->
                val nextPrefs = cur.preferences.copy(
                    quietRide = intent.quietRide ?: cur.preferences.quietRide,
                    climateAc = intent.climateAc ?: cur.preferences.climateAc,
                    luggageHelp = intent.luggageHelp ?: cur.preferences.luggageHelp,
                    petFriendly = intent.petFriendly ?: cur.preferences.petFriendly
                )
                cur.copy(
                    voiceOrderParsing = false,
                    lastVoiceOrderSummary = intent.summary,
                    serviceType = ServiceType.TAXI,
                    selectedTariffId = intent.tariffId ?: cur.selectedTariffId,
                    pickupPoint = matchedPickup?.point ?: cur.pickupPoint,
                    pickupAddress = matchedPickup?.let { placeLabel(it.name, it.address) } ?: intent.pickupQuery ?: cur.pickupAddress,
                    dropoffPoint = matchedDropoff?.point ?: cur.dropoffPoint,
                    dropoffAddress = matchedDropoff?.let { placeLabel(it.name, it.address) } ?: intent.dropoffQuery ?: cur.dropoffAddress,
                    preferences = nextPrefs,
                    statusBanner = intent.summary
                )
            }
            if (intent.businessTrip == true) {
                updateProfile { it.copy(businessProfileActive = true) }
            }
            refreshLiveRoadRoute()
        }
    }

    // --- GEMINI AI ROUTE PLANNER CHAT ---

    fun sendAiMessage(prompt: String) {
        val trimmed = prompt.trim()
        if (trimmed.isBlank() || _uiState.value.aiLoading) return

        val userMsg = AiChatMessage("u_${nowMillis()}", true, trimmed)
        val botId = "a_${nowMillis() + 1}"
        val botPlaceholder = AiChatMessage(botId, false, "", isStreaming = true)

        _uiState.update {
            it.copy(
                aiMessages = it.aiMessages + userMsg + botPlaceholder,
                aiLoading = true
            )
        }

        viewModelScope.launch {
            val city = _uiState.value.selectedCity.name
            val lang = _uiState.value.language.code
            aiAssistant.streamRouteAdvice(trimmed, city, lang).collect { event ->
                when (event) {
                    is AiStreamEvent.Chunk -> {
                        _uiState.update { state ->
                            state.copy(
                                aiMessages = state.aiMessages.map { m ->
                                    if (m.id == botId) m.copy(text = event.accumulatedText, isStreaming = true) else m
                                }
                            )
                        }
                    }
                    is AiStreamEvent.Complete -> {
                        val suggested = KgGeoCatalog.cities.flatMap { it.landmarks }
                            .firstOrNull { event.fullText.contains(it.name, ignoreCase = true) }?.name
                        _uiState.update { state ->
                            state.copy(
                                aiLoading = false,
                                aiMessages = state.aiMessages.map { m ->
                                    if (m.id == botId) m.copy(
                                        text = event.fullText,
                                        suggestedDestination = suggested,
                                        isStreaming = false
                                    ) else m
                                }
                            )
                        }
                    }
                    is AiStreamEvent.Error -> {
                        _uiState.update { state ->
                            state.copy(
                                aiLoading = false,
                                aiMessages = state.aiMessages.map { m ->
                                    if (m.id == botId) m.copy(text = "⚠️ ${event.message}", isStreaming = false) else m
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Broadcasts to all drivers/passengers need a server (FCM via Cloud Functions).
    // Until then these buttons say so instead of pretending something was sent.
    fun triggerPromoNotification() {
        _uiState.update { it.copy(statusBanner = "Рассылка акций появится после подключения сервера уведомлений.") }
    }

    fun triggerTrafficAlertNotification() {
        _uiState.update { it.copy(statusBanner = "Оповещения водителям появятся после подключения сервера уведомлений.") }
    }

    fun dispatchOrderToDriver(orderId: String) {
        if (FeatureFlags.REAL_RIDES) {
            _uiState.update { it.copy(statusBanner = "Заказ видят все водители на линии в этом городе. Ручное назначение появится позже.") }
            return
        }
        val pool = listOf("Нурлан Т. (Camry 70)", "Бакыт К. (BYD Han EV)", "Айпери К. (Kia K5)", "Эрмек С. (Sonata)")
        val chosen = pool[kotlin.math.abs(orderId.hashCode()) % pool.size]
        phoneJobs.playCue(SoundCue.DRIVER_ASSIGNED, _uiState.value.soundEnabled)
        _uiState.update { state ->
            state.copy(
                dispatcherActiveOrders = state.dispatcherActiveOrders.map { o ->
                    if (o.id == orderId) o.copy(assignedDriverName = chosen) else o
                },
                statusBanner = "Диспетчер назначил водителя: $chosen"
            )
        }
    }

    private var nearbyCarsJob: Job? = null
    private var nearbyCarsCity: String? = null

    /** Free cars of the passenger's city from cars_nearby, plus the pickup time of the nearest one. */
    private fun watchNearbyCars(cityName: String) {
        if (AppKind.isDriver || !_uiState.value.isSignedIn) return
        if (nearbyCarsCity == cityName && nearbyCarsJob?.isActive == true) return
        nearbyCarsJob?.cancel()
        nearbyCarsCity = cityName
        val repo = com.example.data.firebase.DriverLocationRepository(appContext)
        nearbyCarsJob = viewModelScope.launch {
            var readAt = 0L
            var readFrom: GeoPoint? = null
            while (true) {
                val here = _uiState.value.pickupPoint
                val now = upTimeMillis()
                val moved = readFrom?.let { KgGeoCatalog.straightKm(it, here) > 0.5 } ?: true
                // Every 30 seconds, or at once when the pickup place moves; nothing while the app is not on screen.
                if ((moved || now - readAt >= 30_000) && onScreen()) {
                    repo.nearest(cityName, here.lat, here.lng).onSuccess { applyNearbyCars(it) }
                    readAt = now
                    readFrom = here
                }
                delay(3_000)
            }
        }
    }

    private fun onScreen(): Boolean = appContext.isOnScreen()

    private fun applyNearbyCars(cars: List<com.example.data.firebase.NearbyCar>) {
        val now = nowMillis()
        val free = cars.filter { !it.busy && now - it.updatedAtMillis < com.example.data.firebase.DriverLocationRepository.STALE_AFTER_MS }
        val markers = free.map { c ->
            NearbyDriverMarker(id = c.id, point = GeoPoint(c.lat, c.lng), headingDeg = (c.id.hashCode() and 0xff) * 360f / 256f, isEv = false)
        }
        _uiState.update { st ->
            val pickup = st.pickupPoint
            val nearestKm = free.minOfOrNull { KgGeoCatalog.straightKm(pickup, GeoPoint(it.lat, it.lng)) * 1.35 }
            // City traffic: about 25 km/h on the way, plus a minute to set off.
            val eta = nearestKm?.takeIf { it <= 15.0 }?.let { (it / 25.0 * 60.0).roundToInt() + 1 }
            st.copy(nearbyDrivers = markers, pickupEtaMin = eta)
        }
    }

    private fun generateNearbyDrivers(city: KgCity) {
        if (FeatureFlags.REAL_RIDES) {
            // Only real cars: the passenger app reads cars_nearby for this city.
            _uiState.update { it.copy(nearbyDrivers = emptyList(), pickupEtaMin = null) }
            watchNearbyCars(city.name)
            return
        }
        val offsets = listOf(
            Pair(0.005, 0.007) to false,
            Pair(-0.006, 0.004) to true,
            Pair(0.008, -0.006) to false,
            Pair(-0.004, -0.009) to true,
            Pair(0.002, 0.011) to false
        )
        val markers = offsets.mapIndexed { idx, (off, isEv) ->
            NearbyDriverMarker(
                id = "drv_${city.name}_$idx",
                point = GeoPoint(city.center.lat + off.first, city.center.lng + off.second),
                headingDeg = (idx * 72f) % 360f,
                isEv = isEv
            )
        }
        _uiState.update { it.copy(nearbyDrivers = markers) }
    }

    private fun generateDriverIncomingOrders(city: KgCity) {
        if (FeatureFlags.REAL_RIDES) {
            // Real orders come from Firestore; no made-up orders.
            if (_uiState.value.driverOnline && _uiState.value.allowedRoles.contains(AppRole.DRIVER)) {
                startDriverOrderFeed(city)
            } else {
                stopDriverOrderFeed()
                _uiState.update { it.copy(driverIncomingOrders = emptyList(), dispatcherActiveOrders = emptyList()) }
            }
            return
        }
        val lm = city.landmarks
        val p1 = lm.getOrNull(0)?.name ?: "${city.streets.first()}, 12"
        val p2 = lm.getOrNull(1)?.name ?: "${city.streets.last()}, 44"
        val p3 = lm.getOrNull(2)?.name ?: "${city.streets.first()}, 90"
        val pt2 = lm.getOrNull(1)?.point ?: GeoPoint(city.center.lat + 0.012, city.center.lng + 0.014)
        val pt1 = lm.getOrNull(0)?.point ?: city.center
        val pt3 = lm.getOrNull(2)?.point ?: GeoPoint(city.center.lat - 0.009, city.center.lng + 0.011)
        val commPct = _uiState.value.ownerBankConfig.commissionPercent
        val shiftFree = _uiState.value.driverShiftPass != DriverShiftPass.NONE
        val net1 = OwnerPayoutGatewayClient.calculateOrderSplit(380, commPct, shiftFree).driverNetSom
        val net2 = OwnerPayoutGatewayClient.calculateOrderSplit(240, commPct, shiftFree).driverNetSom
        val net3 = OwnerPayoutGatewayClient.calculateOrderSplit(1250, commPct, shiftFree).driverNetSom
        val net4 = OwnerPayoutGatewayClient.calculateOrderSplit(690, commPct, shiftFree).driverNetSom
        val orders = listOf(
            DriverIncomingOrder(
                id = "ord_${nowMillis()}_1",
                passengerName = "Алина М.",
                passengerRating = 4.94,
                serviceType = ServiceType.TAXI,
                tariffName = "Комфорт",
                pickupAddress = p1,
                dropoffAddress = p2,
                distanceKm = 8.4,
                durationMin = 17,
                grossFareSom = 380,
                upfrontNetEarningsSom = net1,
                surgeLabel = "x${city.surgeMultiplier}",
                city = city.name,
                pickupPoint = pt1,
                dropoffPoint = pt2,
                pickupEtaMin = 3,
                pickupDistanceKm = 1.1,
                paymentMethodLabel = "MBank",
                passengerPin = "4829"
            ),
            DriverIncomingOrder(
                id = "ord_${nowMillis()}_2",
                passengerName = "Дастан Б.",
                passengerRating = 4.88,
                serviceType = ServiceType.COURIER,
                tariffName = "Курьер Экспресс",
                pickupAddress = p3,
                dropoffAddress = "мкр. Джал / $p1",
                distanceKm = 4.1,
                durationMin = 11,
                grossFareSom = 240,
                upfrontNetEarningsSom = net2,
                surgeLabel = null,
                city = city.name,
                pickupPoint = pt3,
                dropoffPoint = pt1,
                pickupEtaMin = 4,
                pickupDistanceKm = 1.6,
                paymentMethodLabel = "Наличные",
                passengerPin = "7310"
            ),
            DriverIncomingOrder(
                id = "ord_${nowMillis()}_3",
                passengerName = "Dr. Michael Weber",
                passengerRating = 4.99,
                serviceType = ServiceType.TAXI,
                tariffName = "Бизнес • Meet & Greet",
                pickupAddress = "Аэропорт Манас (FRU) • Выход 1",
                dropoffAddress = "Центр / ЦУМ / Восток-5",
                distanceKm = 28.5,
                durationMin = 36,
                grossFareSom = 1250,
                upfrontNetEarningsSom = net3,
                surgeLabel = "VIP +x1.4",
                city = city.name,
                pickupPoint = GeoPoint(43.0613, 74.4776),
                dropoffPoint = pt2,
                meetAndGreetSign = "DR. MICHAEL WEBER • TK 344",
                pickupEtaMin = 6,
                pickupDistanceKm = 2.9,
                paymentMethodLabel = "Visa •••• 4821",
                passengerPin = "9041"
            )
        )
        val dispatcherList = orders + DriverIncomingOrder(
            id = "disp_${city.name}_3",
            passengerName = "Кайрат О. (B2B)",
            passengerRating = 4.97,
            serviceType = ServiceType.TAXI,
            tariffName = "Бизнес",
            pickupAddress = p2,
            dropoffAddress = p3,
            distanceKm = 11.2,
            durationMin = 21,
            grossFareSom = 690,
            upfrontNetEarningsSom = net4,
            surgeLabel = "x${city.surgeMultiplier}",
            city = city.name,
            dropoffPoint = pt2
        )
        _uiState.update { it.copy(driverIncomingOrders = orders, dispatcherActiveOrders = dispatcherList) }
    }

    // --- IN-TRIP CHAT + AI TRANSLATION, WALLET/QR, REFERRAL, DOCS, SOS, ONBOARDING, REPEAT ---

    fun setChatTranslateLang(langCode: String) {
        _uiState.update { it.copy(chatTranslateTargetLang = langCode) }
    }

    fun sendDriverChatMessage(text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        val realId = passengerRideId
        if (FeatureFlags.REAL_RIDES) {
            if (realId == null) {
                _uiState.update { it.copy(statusBanner = t("Чат откроется, когда водитель примет заказ.", "Чат айдоочу буйрутманы кабыл алганда ачылат.")) }
                return
            }
            viewModelScope.launch {
                if (rides.sendMessage(realId, clean, "passenger").isFailure) {
                    _uiState.update { it.copy(statusBanner = t("Сообщение не отправлено: нет связи.", "Билдирүү жөнөтүлгөн жок: байланыш жок.")) }
                }
            }
            return
        }
        val userMsg = DriverChatMessage(
            id = "cm_${nowMillis()}",
            fromPassenger = true,
            originalText = clean
        )
        _uiState.update { it.copy(driverChatMessages = it.driverChatMessages + userMsg) }

        viewModelScope.launch {
            delay(1100)
            val reply = when {
                clean.contains("вход", true) -> "Хорошо, подъезжаю прямо ко входу, включил аварийку."
                clean.contains("шлагбаум", true) -> "Понял вас, жду у шлагбаума!"
                clean.contains("2 мин", true) || clean.contains("выхожу", true) -> "Не торопитесь, я на месте и жду вас."
                else -> "Принял, всё хорошо! Скоро будем на месте."
            }
            val drvMsg = DriverChatMessage(
                id = "cm_drv_${nowMillis()}",
                fromPassenger = false,
                originalText = reply
            )
            _uiState.update { it.copy(driverChatMessages = it.driverChatMessages + drvMsg) }
        }
    }

    fun translateAllDriverChat() {
        val target = _uiState.value.chatTranslateTargetLang
        val offline = _uiState.value.offlineMode
        val msgs = _uiState.value.driverChatMessages
        if (msgs.isEmpty() || _uiState.value.chatTranslating) return

        _uiState.update { it.copy(chatTranslating = true) }
        viewModelScope.launch {
            val translated = msgs.map { m ->
                val tr = aiAssistant.translateChatMessageOrNull(m.originalText, target, offline)
                m.copy(translatedText = tr)
            }
            val failed = translated.any { it.translatedText == null }
            _uiState.update {
                it.copy(
                    driverChatMessages = translated,
                    chatTranslating = false,
                    statusBanner = if (failed) t("Перевод не получился. Проверьте интернет.", "Которуу болгон жок. Интернетти текшериңиз.") else t("Чат переведён на $target", "Чат $target тилине которулду")
                )
            }
        }
    }

    fun topUpWallet(amountSom: Int, method: String) {
        if (!FeatureFlags.WALLET) {
            _uiState.update { it.copy(statusBanner = t("Кошелёк скоро появится. Сейчас оплата — наличными водителю.", "Капчык жакында чыгат. Азыр төлөм — айдоочуга накталай.")) }
            return
        }
        val next = _uiState.value.walletBalanceSom + amountSom
        val tx = WalletTransaction("wt_${nowMillis()}", "Пополнение кошелька", method, amountSom, "Только что")
        _uiState.update {
            it.copy(
                walletBalanceSom = next,
                walletTransactions = listOf(tx) + it.walletTransactions,
                statusBanner = t("Кошелёк пополнен на +$amountSom сом ($method)", "Капчык +$amountSom сомго толтурулду ($method)")
            )
        }
        viewModelScope.launch { prefsStore.setWalletBalance(next) }
    }

    fun markElqrPaymentDone(amountSom: Int, title: String) {
        if (!FeatureFlags.ONLINE_PAYMENTS) {
            _uiState.update { it.copy(statusBanner = t("Оплата по QR пока недоступна. Оплата — наличными.", "QR менен төлөө азырынча жок. Төлөм — накталай.")) }
            return
        }
        val tx = WalletTransaction("qr_${nowMillis()}", title, "ELQR • MBank", -amountSom, "Только что")
        _uiState.update {
            it.copy(
                walletTransactions = listOf(tx) + it.walletTransactions,
                statusBanner = t("Оплата по ELQR ($amountSom сом) подтверждена!", "ELQR төлөмү ($amountSom сом) тастыкталды!")
            )
        }
    }

    fun claimReferralBonus() {
        if (_uiState.value.referralClaimed) return
        if (!FeatureFlags.WALLET) {
            _uiState.update { it.copy(statusBanner = t("Реферальная программа скоро появится.", "Досту чакыруу программасы жакында чыгат.")) }
            return
        }
        val nextWallet = _uiState.value.walletBalanceSom + 250
        val tx = WalletTransaction("ref_${nowMillis()}", "Бонус «Пригласи друга»", "Реферал", 250, "Только что")
        _uiState.update {
            it.copy(
                referralClaimed = true,
                walletBalanceSom = nextWallet,
                walletTransactions = listOf(tx) + it.walletTransactions,
                statusBanner = t("Начислено +250 сом и +250 бонусов по реферальной программе!", "Досту чакыруу программасы боюнча +250 сом жана +250 бонус кошулду!")
            )
        }
        updateProfile { it.copy(bonusPoints = it.bonusPoints + 250) }
        viewModelScope.launch {
            prefsStore.setReferralClaimed(true)
            prefsStore.setWalletBalance(nextWallet)
        }
    }

    fun renewDriverDocument(docId: String) {
        _uiState.update { state ->
            state.copy(
                driverDocuments = state.driverDocuments.map { d ->
                    if (d.id == docId) d.copy(validUntil = "01.12.2027", daysRemaining = 365) else d
                },
                statusBanner = "Документ продлён и проверен диспетчерской"
            )
        }
    }

    fun triggerEmergencySos(fromActiveRide: Boolean = true, openDialer: Boolean = true) {
        val s = _uiState.value
        val ride = s.activeRide
        val activeRide = if (fromActiveRide) ride else null
        val alertId = "sos_${nowMillis()}"
        phoneJobs.playCue(SoundCue.RIDE_CHECK_ALERT, s.soundEnabled)
        _uiState.update { it.copy(statusBanner = t("SOS: открываю набор ${EmergencyHelper.EMERGENCY_NUMBER}…", "SOS: ${EmergencyHelper.EMERGENCY_NUMBER} номери терилүүдө…")) }

        viewModelScope.launch {
            // 1. Where are we? Wait at most 3 s for GPS, otherwise use the last known point.
            val gps = withTimeoutOrNull(3_000) {
                runCatching { LocationAndVoiceHelper.fetchCurrentLocation(appContext, s.selectedCity, withAddress = false) }.getOrNull()
            }
            val place = EmergencyHelper.sosPlace(
                gps = gps,
                carWithPassenger = activeRide?.takeIf { it.status == TripStatus.IN_PROGRESS }?.driverPoint,
                lastSeen = appContext.lastKnownPlace(),
                pickup = activeRide?.pickupPoint ?: s.pickupPoint
            )
            val point = place.point
            // The street is good to have, but the call does not wait for it long.
            val address = if (place.exact) withTimeoutOrNull(2_000) { runCatching { LocationAndVoiceHelper.reverseGeocode(appContext, s.selectedCity, point) }.getOrNull() }
                ?: KgGeoCatalog.placeWithoutStreet(s.selectedCity, point)
            else t("${activeRide?.pickupAddress ?: s.pickupAddress} (место подачи, сигнала GPS нет)", "${activeRide?.pickupAddress ?: s.pickupAddress} (отургузуу жери, GPS белгиси жок)")
            val city = activeRide?.city ?: s.selectedCity.name

            // 2. First the taxi park (and the dispatcher): a shared alert with the place, the driver and the car.
            val cloud = firestoreSync.createSosAlert(
                alertId = alertId,
                lat = point.lat,
                lng = point.lng,
                address = address,
                city = city,
                tripId = activeRide?.tripId,
                driverName = activeRide?.driverName,
                carInfo = activeRide?.driverCar,
                driverId = activeRide?.driverId
            )

            // 3. Then the close ones: SMS with the place (the person only taps send).
            val contactPhones = (_uiState.value.familyMembers.map { it.phone } + com.example.util.MyData.text(appContext, "sos_phone")).filter { it.isNotBlank() }.distinct()
            val smsOpened = EmergencyHelper.openSmsToContacts(
                appContext,
                contactPhones,
                EmergencyHelper.buildSosMessage(
                    passengerName = s.profile.displayName,
                    point = point,
                    address = address,
                    carInfo = activeRide?.driverCar,
                    driverName = activeRide?.driverName
                )
            )

            // 4. The emergency dialer last (the passenger screen shows its own buttons instead).
            val dialerOpened = if (openDialer) EmergencyHelper.openDialer(appContext) else true

            val alert = EmergencySosAlert(
                id = alertId,
                passengerName = s.profile.displayName,
                driverName = activeRide?.driverName ?: "—",
                carInfo = activeRide?.driverCar ?: "—",
                city = city,
                locationAddress = address,
                timeLabel = "Только что"
            )
            val parts = buildList {
                add(if (cloud.isSuccess) "таксопарк и диспетчер уведомлены" else "таксопарк НЕ уведомлён (нет входа или интернета)")
                add(if (smsOpened) "SMS близким готово" else "нет близких в профиле")
                if (openDialer) add(if (dialerOpened) "набор ${EmergencyHelper.EMERGENCY_NUMBER} открыт" else "позвоните ${EmergencyHelper.EMERGENCY_NUMBER} вручную")
            }
            _uiState.update {
                it.copy(
                    sosAlerts = listOf(alert) + it.sosAlerts,
                    statusBanner = "SOS: " + parts.joinToString(" • ")
                )
            }
        }
    }

    fun resolveSosAlert(alertId: String) {
        _uiState.update { state ->
            state.copy(
                sosAlerts = state.sosAlerts.map { if (it.id == alertId) it.copy(resolved = true) else it },
                statusBanner = "SOS-инцидент обработан и закрыт"
            )
        }
    }

    fun completeOnboarding() {
        _uiState.update { it.copy(showOnboarding = false) }
        viewModelScope.launch { prefsStore.setOnboardingSeen(true) }
    }

    fun reopenOnboarding() {
        _uiState.update { it.copy(showOnboarding = true) }
    }

    fun repeatTripFromHistory(trip: LocalTripEntity) {
        val city = if (cityFromGps) _uiState.value.selectedCity else KgGeoCatalog.cityByName(trip.city)
        val matchedService = ServiceType.entries.firstOrNull { it.name == trip.serviceType } ?: ServiceType.TAXI
        val matchedTariff = KgGeoCatalog.taxiTariffs.firstOrNull {
            it.nameRu.equals(trip.tariffName, ignoreCase = true) || it.nameEn.equals(trip.tariffName, ignoreCase = true)
        }?.id ?: _uiState.value.selectedTariffId
        _uiState.update {
            it.copy(
                role = AppRole.PASSENGER,
                passengerHome = false,
                selectedCity = city,
                serviceType = matchedService,
                selectedTariffId = matchedTariff
            )
        }
        generateNearbyDrivers(city)
        // The history keeps only the words of the address: where it is, the map tells.
        goToAddress(trip.dropoffAddress, trip.dropoffAddress)
    }

    // --- WEATHER, CURRENCY, MEET & GREET, COURIER PHOTO, LOST & FOUND, FAVORITES, DRIVER PRO ---

    fun refreshCityWeatherAndPasses() {
        val s = _uiState.value
        viewModelScope.launch {
            val info = KgWeatherAndPassesClient.fetchCityWeatherAndAqi(
                cityName = s.selectedCity.name,
                point = s.selectedCity.center,
                offlineMode = s.offlineMode
            )
            val passes = KgWeatherAndPassesClient.buildMountainPasses(info)
            _uiState.update { it.copy(cityWeather = info, mountainPasses = passes) }
        }
    }

    fun setDisplayCurrency(currency: DisplayCurrency) {
        _uiState.update {
            it.copy(
                displayCurrency = currency,
                statusBanner = if (currency == DisplayCurrency.KGS) t("Валюта: кыргызский сом (KGS)", "Валюта: кыргыз сому (KGS)")
                else t("Пересчёт цен в ${currency.code} (${currency.symbol}) включён", "Бааларды ${currency.code} (${currency.symbol}) валютасына эсептөө күйгүзүлдү")
            )
        }
        viewModelScope.launch { prefsStore.setDisplayCurrencyCode(currency.code) }
    }

    fun setBusinessCompanyInn(inn: String) {
        val clean = inn.trim()
        _uiState.update { it.copy(businessCompanyInn = clean) }
        viewModelScope.launch { prefsStore.setBusinessCompanyInn(clean) }
    }

    fun setMeetAndGreet(enabled: Boolean, signText: String) {
        _uiState.update {
            it.copy(
                meetAndGreetEnabled = enabled,
                meetAndGreetSignText = signText,
                statusBanner = if (enabled) t("Встреча с табличкой включена (45 мин бесплатного ожидания)", "Тактайча менен тосуп алуу күйгүзүлдү (45 мүнөт акысыз күтүү)") else null
            )
        }
    }

    fun setCourierParcelPhotoUri(uri: String?) {
        _uiState.update {
            it.copy(
                courierParcelPhotoUri = uri,
                statusBanner = if (uri != null) t("Фото посылки прикреплено к заказу Курьера", "Посылканын сүрөтү курьер буйрутмасына тиркелди") else null
            )
        }
    }

    fun toggleFavoriteDriver(driverName: String) {
        val clean = driverName.trim()
        if (clean.isBlank()) return
        val name = com.example.data.model.DriverMarks.name(clean)
        val wasFav = clean in _uiState.value.favoriteDrivers
        _uiState.update {
            it.copy(
                statusBanner = if (wasFav) t("$name удалён из Избранных", "$name тандалгандардан өчүрүлдү") else t("★ $name в избранных: увидит ваш заказ первым", "★ $name тандалмаларда: буйрутмаңызды биринчи көрөт")
            )
        }
        viewModelScope.launch { prefsStore.toggleFavoriteDriver(clean) }
    }

    fun toggleBlockedDriver(driverName: String) {
        val clean = driverName.trim()
        if (clean.isBlank()) return
        val name = com.example.data.model.DriverMarks.name(clean)
        val wasBlocked = clean in _uiState.value.blockedDrivers
        _uiState.update {
            it.copy(
                statusBanner = if (wasBlocked) t("$name разблокирован", "$name бөгөттөн чыгарылды") else t("$name больше не будет назначаться на ваши заказы", "$name мындан ары буйрутмаларыңызга дайындалбайт")
            )
        }
        viewModelScope.launch { prefsStore.toggleBlockedDriver(clean) }
    }

    fun submitLostItemTicket(trip: LocalTripEntity, category: String, note: String) {
        val fullNote = "$category: $note"
        val ticket = LostItemTicket(
            id = "lf_${nowMillis()}",
            tripId = trip.id,
            driverName = trip.driverName,
            itemCategory = category,
            note = note,
            status = "Отправлено водителю",
            createdLabel = "Только что"
        )
        _uiState.update {
            it.copy(
                lostItemTickets = listOf(ticket) + it.lostItemTickets,
                statusBanner = t("Заявка Бюро находок ($category) отправлена водителю ${trip.driverName}", "Табылгалар арызы ($category) ${trip.driverName} айдоочусуна жөнөтүлдү")
            )
        }
        viewModelScope.launch {
            dao.upsertTrip(trip.copy(lostItemNote = fullNote))
            if (_uiState.value.isSignedIn) {
                firestoreSync.syncTripPostUpdate(trip.id, trip.rating, trip.tipSom, fullNote)
            }
        }
    }

    fun triggerManualRideCheck() {
        phoneJobs.playCue(SoundCue.RIDE_CHECK_ALERT, _uiState.value.soundEnabled)
        _uiState.update { state ->
            state.activeRide?.let { r ->
                state.copy(activeRide = r.copy(rideCheckAlert = true))
            } ?: state
        }
    }

    fun setDriverHomeFilter(enabled: Boolean, district: String) {
        if (!FeatureFlags.DEMO_EXTRAS) return
        _uiState.update {
            it.copy(
                driverHomeFilterEnabled = enabled,
                driverHomeTargetDistrict = district,
                statusBanner = if (enabled) t("Фильтр «По пути домой»: $district", "«Үй жолунда» чыпкасы: $district") else t("Фильтр «По пути домой» выключен", "«Үй жолунда» чыпкасы өчүрүлдү")
            )
        }
    }

    fun withdrawDriverEarnings(bankName: String, targetAccount: String, amountSom: Int) {
        if (!FeatureFlags.ONLINE_PAYMENTS) {
            _uiState.update { it.copy(statusBanner = "Пассажиры платят вам напрямую (наличными или на карту), выводить ничего не нужно.") }
            return
        }
        if (amountSom <= 0 || amountSom > _uiState.value.driverTodayEarningsSom) return
        val record = DriverPayoutRecord(
            id = "pay_${nowMillis()}",
            bankName = bankName,
            targetAccount = targetAccount,
            amountSom = amountSom,
            timeLabel = "Только что"
        )
        _uiState.update {
            it.copy(
                driverTodayEarningsSom = (it.driverTodayEarningsSom - amountSom).coerceAtLeast(0),
                driverPayouts = listOf(record) + it.driverPayouts,
                statusBanner = "Вывод $amountSom сом на $bankName ($targetAccount) выполнен!"
            )
        }
    }

    // --- OWNER BANK DETAILS & AUTOMATED COMMISSION SPLIT ENGINE ---

    fun saveOwnerBankConfig(config: OwnerBankConfig) {
        val error = OwnerPayoutGatewayClient.validateBankConfig(config)
        if (error != null) {
            _uiState.update { it.copy(statusBanner = error) }
            return
        }
        val clean = config.copy(
            accountOrCard = config.accountOrCard.trim(),
            beneficiaryName = config.beneficiaryName.trim(),
            inn = config.inn.filter(Char::isDigit).take(14),
            bik = config.bik.filter(Char::isDigit).take(6)
        )
        _uiState.update {
            it.copy(
                ownerBankConfig = clean,
                statusBanner = "Реквизиты сохранены (${clean.bankName} ${OwnerPayoutGatewayClient.maskAccount(clean.accountOrCard)}) • Комиссия ${clean.commissionPercent}%"
            )
        }
        viewModelScope.launch {
            prefsStore.saveOwnerBankConfig(clean)
        }
        // Recalculate incoming driver order upfront net fares with the new commission rate
        generateDriverIncomingOrders(_uiState.value.selectedCity)

        // If owner already had pending commissions and turned on Auto-Payout, settle them immediately
        val pending = _uiState.value.ownerPendingBalanceSom
        if (clean.autoPayoutEnabled && pending > 0 && (clean.instantPerOrderSplit || pending >= clean.autoPayoutThresholdSom)) {
            settleOwnerBalanceToBank(automatic = true, triggerOrderId = null)
        }
    }

    fun triggerOwnerManualPayout() {
        val state = _uiState.value
        if (!state.ownerBankConfig.isConfigured) {
            _uiState.update { it.copy(statusBanner = "Сначала заполните и сохраните банковские реквизиты владельца") }
            return
        }
        if (state.ownerPendingBalanceSom <= 0) {
            _uiState.update { it.copy(statusBanner = "Нет накопленной комиссии к выводу") }
            return
        }
        settleOwnerBalanceToBank(automatic = false, triggerOrderId = null)
    }

    fun runTestOwnerOrderSplit() {
        if (FeatureFlags.REAL_RIDES) {
            _uiState.update { it.copy(statusBanner = "Тестовые заказы отключены: журнал показывает только настоящие поездки.") }
            return
        }
        val city = _uiState.value.selectedCity.name
        val orderNum = 1000 + Random.nextInt(9000)
        recordOwnerCommissionSplit(
            orderId = "KG-TEST-$orderNum",
            sourceLabel = "Тестовый заказ Комфорт (450 с)",
            city = city,
            grossSom = 450
        )
    }

    private fun recordOwnerCommissionSplit(
        orderId: String,
        sourceLabel: String,
        city: String,
        grossSom: Int,
        forceFullOwnerShare: Boolean = false,
        commissionFreeShift: Boolean = false
    ) {
        // Demo bookkeeping only. With real rides the database counts commission, and neither
        // the passenger nor the driver should see the owner's numbers.
        if (FeatureFlags.REAL_RIDES || grossSom <= 0) return
        val state = _uiState.value
        val cfg = state.ownerBankConfig

        val ownerCut: Int
        val driverNet: Int
        val effectivePct: Int
        if (forceFullOwnerShare) {
            ownerCut = grossSom
            driverNet = 0
            effectivePct = 100
        } else {
            val split = OwnerPayoutGatewayClient.calculateOrderSplit(
                grossSom = grossSom,
                commissionPercent = cfg.commissionPercent,
                commissionFreeShiftActive = commissionFreeShift
            )
            ownerCut = split.ownerCommissionSom
            driverNet = split.driverNetSom
            effectivePct = split.commissionPercent
        }

        val maskedDest = if (cfg.isConfigured) {
            "${cfg.bankName} ${OwnerPayoutGatewayClient.maskAccount(cfg.accountOrCard)}"
        } else {
            "Внутренний счёт владельца"
        }

        val willAutoSettleNow = ownerCut > 0 &&
            cfg.isConfigured &&
            cfg.autoPayoutEnabled &&
            (cfg.instantPerOrderSplit || (state.ownerPendingBalanceSom + ownerCut) >= cfg.autoPayoutThresholdSom)

        val entry = OwnerCommissionEntry(
            id = "oc_${nowMillis()}_${Random.nextInt(999)}",
            orderId = orderId,
            sourceLabel = sourceLabel,
            city = city,
            grossAmountSom = grossSom,
            commissionPercent = effectivePct,
            ownerCommissionSom = ownerCut,
            driverNetSom = driverNet,
            settledAutomatically = willAutoSettleNow,
            destinationMasked = maskedDest,
            timeLabel = "Только что"
        )

        val nextPending = state.ownerPendingBalanceSom + ownerCut
        _uiState.update {
            it.copy(
                ownerPendingBalanceSom = nextPending,
                ownerCommissionLedger = (listOf(entry) + it.ownerCommissionLedger).take(40),
                statusBanner = if (ownerCut > 0 && !willAutoSettleNow) {
                    "Комиссия владельца +$ownerCut сом ($effectivePct%) зачислена на баланс"
                } else it.statusBanner
            )
        }
        viewModelScope.launch {
            prefsStore.saveOwnerBalances(nextPending, _uiState.value.ownerTotalSettledSom)
        }

        if (willAutoSettleNow) {
            settleOwnerBalanceToBank(automatic = true, triggerOrderId = orderId)
        }
    }

    private fun settleOwnerBalanceToBank(automatic: Boolean, triggerOrderId: String?) {
        val snapshot = _uiState.value
        val cfg = snapshot.ownerBankConfig
        val amount = snapshot.ownerPendingBalanceSom
        if (!cfg.isConfigured || amount <= 0 || snapshot.ownerPayoutBusy) return

        val refCode = "KGT-${if (automatic) "AUTO" else "MAN"}-${10000 + Random.nextInt(89999)}"
        _uiState.update { it.copy(ownerPayoutBusy = true) }

        viewModelScope.launch {
            val result = OwnerPayoutGatewayClient.executeOwnerSettlement(
                config = cfg,
                amountSom = amount,
                referenceCode = refCode,
                orderId = triggerOrderId,
                offlineMode = _uiState.value.offlineMode
            )
            val masked = OwnerPayoutGatewayClient.maskAccount(cfg.accountOrCard)
            val record = OwnerBankSettlementRecord(
                id = "os_${nowMillis()}",
                bankName = cfg.bankName,
                destinationMasked = masked,
                amountSom = amount,
                entriesCount = if (triggerOrderId != null && cfg.instantPerOrderSplit) 1 else max(1, _uiState.value.ownerCommissionLedger.count { !it.settledAutomatically }),
                automatic = automatic,
                liveGatewayDelivered = result.deliveredViaLiveGateway,
                referenceCode = result.referenceCode,
                timeLabel = "Только что"
            )
            val nextSettledTotal = _uiState.value.ownerTotalSettledSom + amount
            _uiState.update { cur ->
                cur.copy(
                    ownerPayoutBusy = false,
                    ownerPendingBalanceSom = 0,
                    ownerTotalSettledSom = nextSettledTotal,
                    ownerCommissionLedger = cur.ownerCommissionLedger.map { it.copy(settledAutomatically = true) },
                    ownerSettlements = (listOf(record) + cur.ownerSettlements).take(30),
                    statusBanner = "+$amount сом → ${cfg.bankName} $masked (${if (result.deliveredViaLiveGateway) "Банковский шлюз" else "Авто-реестр"})"
                )
            }
            prefsStore.saveOwnerBalances(0, nextSettledTotal)
            phoneJobs.postNotification(
                "Авто-выплата комиссии владельцу: +$amount сом",
                result.statusMessage,
                isHighPriority = false
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopWatchingNetwork()
        stopCloudObservers()
        rideSimulationJob?.cancel()
        driverWaitingTimerJob?.cancel()
        routeFetchJob?.cancel()
        addressSearchJob?.cancel()
    }
}
