package com.example.ui

import com.example.FeatureFlags
import com.example.data.firebase.RideStatus
import com.example.data.firebase.SharedRide
import com.example.data.local.LocalFamilyMemberEntity
import com.example.data.local.LocalMaintenanceEntity
import com.example.data.local.LocalProfileEntity
import com.example.data.local.LocalSavedPlaceEntity
import com.example.data.local.LocalTripEntity
import com.example.data.model.*
import com.example.i18n.AppLanguage
import com.example.i18n.t
import com.example.util.DriverWorkPrefs
import com.example.util.KgWeatherAndPassesClient
import com.example.util.nowMillis
import kotlin.math.max
import kotlin.math.roundToInt

/** One thing that keeps a driver off the line. */
data class DriverLineBlock(val id: String, val title: String, val text: String)

data class KgTaxiUiState(
    val role: AppRole = AppRole.PASSENGER,
    /** Roles this account may open. Comes from roles/{uid} in Firestore; everyone is a passenger. */
    val allowedRoles: Set<AppRole> = setOf(AppRole.PASSENGER),
    /** Driver application dialog is open. */
    val driverApplicationOpen: Boolean = false,
    /** "pending" / "approved" / "rejected" / null — the signed-in user's driver application. */
    val driverApplicationStatus: String? = null,
    val driverApplicationSending: Boolean = false,
    /** Verified car and plate of this driver (from roles/{uid}). */
    val driverCar: String = "",
    val driverPlate: String = "",
    /** Rides this driver took (newest first), from the database. */
    val driverHistory: List<SharedRide> = emptyList(),
    /** Average of passengers' stars for this driver; null until the first rating. */
    val driverRatingAvg: Double? = null,
    val profile: LocalProfileEntity = LocalProfileEntity(),
    val language: AppLanguage = AppLanguage.RU,
    val darkTheme: Boolean = false,
    val soundEnabled: Boolean = true,
    val offlineMode: Boolean = false,
    val isSignedIn: Boolean = false,
    val signedInUid: String? = null,
    val statusBanner: String? = null,
    // Map & Geo
    val selectedCity: KgCity = KgGeoCatalog.cities.first(),
    val pickupPoint: GeoPoint = GeoPoint(42.8764, 74.6037),
    val dropoffPoint: GeoPoint = GeoPoint(42.8559, 74.5855),
    val pickupAddress: String = "Площадь Ала-Тоо, Бишкек",
    val dropoffAddress: String = "",
    val waypoints: List<KgPlace> = emptyList(),
    val selectedPickupSpot: String? = null,
    val showSurgeHeatmap: Boolean = false,
    val showTrafficOverlay: Boolean = false,
    val mapPickModeIsDropoff: Boolean = true,
    val routePolyline: List<GeoPoint> = emptyList(),
    val liveRouteDistanceKm: Double? = null,
    val liveRouteDurationMin: Int? = null,
    val routeFromOsrm: Boolean = false,
    val nearbyDrivers: List<NearbyDriverMarker> = emptyList(),
    /** Minutes until the nearest free car could reach the pickup; null when no car is near. */
    val pickupEtaMin: Int? = null,
    // Search & Place Filters
    val searchQuery: String = "",
    val liveSearchResults: List<KgPlace> = emptyList(),
    val filterMinRating: Double = 0.0,
    val filterMaxPriceLevel: Int = 3,
    // Service & Booking Config
    val serviceType: ServiceType = ServiceType.TAXI,
    val selectedTariffId: String = "comfort",
    val pickupSpeed: PickupSpeed = PickupSpeed.STANDARD,
    val preferences: RidePreferences = RidePreferences(),
    val promoCodeInput: String = "",
    val appliedPromoPercent: Int = 0,
    val appliedPromoCode: String = "",
    val promoHistory: List<String> = emptyList(),
    val useBonusPoints: Boolean = false,
    val splitCount: Int = 1,
    val reserveTimeLabel: String? = null,
    val selectedFlight: FlightInfo? = null,
    // Order for Someone Else
    val bookingForOther: Boolean = false,
    val recipientName: String = "",
    val recipientPhone: String = "",
    // Bidding
    val biddingActive: Boolean = false,
    val userBidSom: Int = 0,
    val bidOffers: List<DriverBidOffer> = emptyList(),
    // Hourly / Courier / Cargo / Intercity / Food
    val hourlyHours: Int = 3,
    val selectedExcursion: ExcursionPreset? = null,
    val courierRecipient: String = "",
    val courierComment: String = "Документы / посылка до 5 кг",
    val cargoVehicle: String = "Портер (до 1.5 т)",
    val cargoLoaders: Int = 1,
    val selectedIntercityRoute: IntercityRoute = KgGeoCatalog.intercityRoutes.first(),
    val selectedIntercitySeats: Set<Int> = setOf(2),
    val occupiedIntercitySeats: Set<Int> = emptySet(),
    val intercityOptions: com.example.data.model.IntercityOptions = com.example.data.model.IntercityOptions(),
    /** Pickup point is known (GPS, map or chosen address). An order can't go without it. */
    val pickupConfirmed: Boolean = false,
    /** Payment for the order: "CASH" (cash or QR) or "CARD" (linked card, when payments are connected). */
    val ridePayment: String = "CASH",
    val pickupDialogOpen: Boolean = false,
    val pickupSearchQuery: String = "",
    val pickupSearchResults: List<KgPlace> = emptyList(),
    /** Passenger sees the home menu (search + tiles); false = the order screen with the map. */
    val passengerHome: Boolean = true,
    /** Owner settings: tariff prices, commission, promo (config/app). */
    val appConfig: com.example.data.firebase.AppConfig = com.example.data.firebase.AppConfig(),
    val taxPeriods: List<com.example.data.model.TaxPeriod> = emptyList(),
    val announcements: List<com.example.data.model.Announcement> = emptyList(),
    /** Time of the last announcement the user closed. */
    val announcementSeenMillis: Long = 0L,
    /** Passenger's real orders, newest first. */
    val passengerRides: List<SharedRide> = emptyList(),
    /** Orders a dispatcher made for people who called by phone. */
    val phoneOrders: List<SharedRide> = emptyList(),
    val supportSending: Boolean = false,
    val supportTickets: List<com.example.data.firebase.SupportTicket> = emptyList(),
    val mySupportTickets: List<com.example.data.firebase.MyTicket> = emptyList(),
    val businessRequest: com.example.data.firebase.BusinessRequestRepository.Request? = null,
    val textScale: Float = 1f,
    /** The screen should open the sign-in window (an order was started without an account). */
    val signInRequested: Boolean = false,
    val supportThread: List<com.example.data.firebase.SupportLine> = emptyList(),
    val accountDeleting: Boolean = false,
    /** Driver documents: OSAGO and technical inspection valid until (millis), saved on the phone. */
    val osagoUntilMillis: Long? = null,
    val inspectionUntilMillis: Long? = null,
    /** A newer version is on the website (for installs outside Google Play). */
    val updateAvailable: com.example.util.UpdateInfo? = null,
    /** Registration of this account; null until loaded after sign-in. */
    val registration: com.example.data.firebase.RegistrationInfo? = null,
    /** Registration screen is open (first sign-in, or "Стать водителем"). */
    val registrationOpen: Boolean = false,
    val registrationStartAsDriver: Boolean = false,
    val registrationSending: Boolean = false,
    /** Owner account (role "admin"): sees the owner panel. */
    val isAdmin: Boolean = false,
    /** Tariffs the owner approved for this driver's car (empty = not limited). */
    val driverAllowedTariffs: Set<String> = emptySet(),
    val ownerApplications: List<com.example.data.firebase.OwnerApplication> = emptyList(),
    val ownerDrivers: List<com.example.data.firebase.OwnerDriver> = emptyList(),
    val ownerBlockedDrivers: List<com.example.data.firebase.OwnerDriver> = emptyList(),
    val ownerStats: com.example.data.firebase.OwnerDayStats = com.example.data.firebase.OwnerDayStats(),
    /** Always today, for the summary at the top of the owner panel. */
    val ownerToday: com.example.data.firebase.OwnerDayStats = com.example.data.firebase.OwnerDayStats(),
    /** Owner stats period in days: 1 = today, 7 = week, 30 = month. */
    val ownerStatsDays: Int = 1,
    /** Photos of the application the owner opened: kind id -> base64 JPEG. */
    val ownerPhotos: Map<String, String> = emptyMap(),
    val ownerPhotosUid: String? = null,
    /** Departure of an intercity pre-order; null = "right now". */
    val intercityDepartureMillis: Long? = null,
    /** Passenger's intercity pre-orders that haven't started yet (searching or booked). */
    val passengerPreorders: List<SharedRide> = emptyList(),
    /** Driver: ОСАГО or техосмотр ends soon (set by the owner); null when all is fine. */
    val driverDocWarning: String? = null,
    /** Open intercity pre-orders in the driver's city. */
    val driverOpenPreorders: List<SharedRide> = emptyList(),
    /** Pre-orders this driver has booked. */
    val driverBookedPreorders: List<SharedRide> = emptyList(),
    /** Week days (Calendar.DAY_OF_WEEK) the driver wants pre-order alerts for. */
    val driverPreorderAlertDays: Set<Int> = emptySet(),
    /** Only orders within this distance to the pickup, km. 0 = any. */
    val driverPickupRadiusKm: Int = 0,
    val driverVoiceAnnounce: Boolean = true,
    /** Dark map from 20:00 to 6:00. */
    /** "Мой район": orders only inside this circle, and only while the driver is inside it. */
    val driverArea: DriverWorkPrefs.Area? = null,
    val driverOutsideArea: Boolean = false,
    /** Last real GPS position of the driver on the line. */
    val driverGpsPoint: GeoPoint? = null,
    /** Grows each time the driver taps "my location": the map moves to the car. */
    val driverLocateTick: Int = 0,
    val driverHomePoint: GeoPoint? = null,
    /** "Еду по делам": [driverHomePoint] is then the errand, not the saved home. */
    val driverErrandOn: Boolean = false,
    val driverHomeAddress: String = "",
    /** "Домой": only orders that bring the driver closer to home. */
    val driverHomeModeOn: Boolean = false,
    /** Road line from the driver to home while "Домой" is on. */
    val driverHomeLine: List<GeoPoint> = emptyList(),
    val driverHomeUsesLeft: Int = 2,
    /** Leave the line after the current trip. */
    val driverLastOrder: Boolean = false,
    val driverOnlineMinutes24h: Int = 0,
    /** Must rest until this time (12 h on the line rule). */
    val driverRestUntil: Long? = null,
    val driverBalance: com.example.data.model.DriverBalance = com.example.data.model.DriverBalance(),
    /** Tax and park percents that will be taken from the next order. */
    val driverFeePeriods: List<com.example.data.model.TaxPeriod> = emptyList(),
    /** Six-digit account number the driver names when sending money. */
    val driverAccountNo: String = "",
    /** The bank is connected: the account can be topped up by QR. */
    val qrTopupOn: Boolean = false,
    /** Payment link of the QR on screen, or null. */
    val qrTopupLink: String? = null,
    val qrTopupBusy: Boolean = false,
    /** The bank can send money out: card earnings may be withdrawn. */
    val payoutOn: Boolean = false,
    val payoutBusy: Boolean = false,
    val payoutKeepSom: Int = 200,
    /** Passenger: card payment is switched on, and the last digits of the linked card (null = none). */
    val cardPayOn: Boolean = false,
    val myCards: List<com.example.data.model.SavedCard> = emptyList(),
    /** Where passengers are waiting for a car right now (demand map). */
    val driverDemandPoints: List<GeoPoint> = emptyList(),
    val driverShowDemand: Boolean = false,
    /** Passenger asks to change the route; the driver answers yes or no. */
    val driverRouteRequest: com.example.data.model.RouteRequest? = null,
    /** Passenger side: "pending", "accepted", "rejected" or null. */
    val passengerRouteRequestStatus: String? = null,
    val driverPhotoCheckSending: Boolean = false,
    /** Ids of document photos this driver has already sent from the profile and car pages. */
    val driverDocPhotos: Set<String> = emptySet(),
    /** Id of the document photo being sent right now, or null. */
    val driverDocSending: String? = null,
    /** In-app update: -1 = not downloading, 0..100 = progress. */
    val updateProgress: Int = -1,
    val updateError: String? = null,
    /** All open orders that pass the driver's filters (to choose from a list). */
    val driverRadarOrders: List<DriverIncomingOrder> = emptyList(),
    val driverMinPassengerRating: Double = 0.0,
    val driverMinTripKm: Int = 0,
    /** The driver also takes food and grocery deliveries. */
    val driverTakesDelivery: Boolean = false,
    val driverTakesPets: Boolean = true,
    /** Turn-by-turn guidance for the accepted order: to the passenger, then to point B. */
    val driverNav: com.example.util.NavGuidance? = null,
    val driverNavLine: List<GeoPoint> = emptyList(),
    /** The road from pickup to drop-off of the accepted order (shown while waiting at pickup, before navigation starts). */
    val driverTripLine: List<GeoPoint> = emptyList(),
    val driverTripLineOrderId: String? = null,
    val driverPosition: GeoPoint? = null,
    /** Courier (approved "Курьер" tariff): always gets food and grocery orders; other drivers switch them on themselves. */
    val isCourier: Boolean = false,
    val driverDeafMode: Boolean = false,
    val driverAcceptancePercent: Int? = null,
    /** Taxi ordered for later (millis), null = now. */
    val taxiScheduledMillis: Long? = null,
    /** Share of accepted orders the driver cancelled (last 100), percent. */
    val driverCancelRatePercent: Int = 0,
    /** Special needs chosen for the next order (keys of ACCESSIBILITY_OPTIONS). */
    val passengerAccessibility: Set<String> = emptySet(),
    /** Family and trusted contacts. */
    val passengerPeople: List<com.example.util.ClosePerson> = emptyList(),
    /** Owner panel: each driver's balance, by uid. */
    val ownerDriverBalances: Map<String, com.example.data.model.DriverBalance> = emptyMap(),
    val selectedVenueId: String = KgGeoCatalog.foodVenues.first().id,
    val foodCart: List<FoodCartEntry> = emptyList(),
    // Active Trip, Driver Chat & Post-Trip
    val activeRide: ActiveRideState? = null,
    val driverChatMessages: List<DriverChatMessage> = emptyList(),
    val chatTranslateTargetLang: String = "EN",
    val chatTranslating: Boolean = false,
    val postTripReceipt: LocalTripEntity? = null,
    // Wallet, Referral & Onboarding
    val showOnboarding: Boolean = false,
    /** Saved settings are read: until then the app shows only the splash background (no flash of the home screen). */
    val prefsLoaded: Boolean = false,
    val walletBalanceSom: Int = 0,
    val referralClaimed: Boolean = false,
    val walletTransactions: List<WalletTransaction> = emptyList(),
    // Driver Mode, Docs & Analytics
    val driverOnline: Boolean = false,
    val driverTodayEarningsSom: Int = 0,
    val driverShiftHours: Double = 0.0,
    val driverWeeklyEarnings: List<Pair<String, Int>> = listOf(
        "Пн" to 0, "Вт" to 0, "Ср" to 0, "Чт" to 0, "Пт" to 0, "Сб" to 0, "Вс" to 0
    ),
    val driverDocuments: List<DriverDocumentItem> = emptyList(),
    val driverQuestTripsDone: Int = 0,
    val driverIncomingOrders: List<DriverIncomingOrder> = emptyList(),
    val driverAcceptedOrder: DriverIncomingOrder? = null,
    val dispatcherActiveOrders: List<DriverIncomingOrder> = emptyList(),
    val sosAlerts: List<EmergencySosAlert> = emptyList(),
    // Fuel Calculator
    val fuelDistanceKm: String = "120",
    val fuelConsumptionPer100: String = "8.5",
    val fuelPriceSom: String = "74",
    // Persisted Lists (Room + Firestore Sync)
    val trips: List<LocalTripEntity> = emptyList(),
    val savedPlaces: List<LocalSavedPlaceEntity> = emptyList(),
    val familyMembers: List<LocalFamilyMemberEntity> = emptyList(),
    val maintenanceLogs: List<LocalMaintenanceEntity> = emptyList(),
    // AI Route Chat
    val aiMessages: List<AiChatMessage> = listOf(
        AiChatMessage(
            id = "welcome",
            fromUser = false,
            text = "Салам! Я ИИ-маршрутизатор KG Taxi. Помогу спланировать маршрут по Бишкеку и всему Кыргызстану, рассчитать поездку на Иссык-Куль, Ала-Арчу или в аэропорт Манас."
        )
    ),
    val aiLoading: Boolean = false,
    // Tourist Currency, Business INN, Weather & Mountain Passes
    val displayCurrency: DisplayCurrency = DisplayCurrency.KGS,
    val businessCompanyInn: String = "",
    val cityWeather: CityWeatherInfo = KgWeatherAndPassesClient.offlineFallbackWeather("Бишкек"),
    val mountainPasses: List<KgMountainPass> = KgWeatherAndPassesClient.buildMountainPasses(
        KgWeatherAndPassesClient.offlineFallbackWeather("Бишкек")
    ),
    // Meet & Greet Airport Sign, Courier Parcel Photo, Voice-to-Ride AI
    val meetAndGreetEnabled: Boolean = false,
    val meetAndGreetSignText: String = "",
    /** Free text for the driver: luggage, child seat, where to drive in from. */
    val passengerComment: String = "",
    val courierParcelPhotoUri: String? = null,
    val voiceOrderParsing: Boolean = false,
    val lastVoiceOrderSummary: String? = null,
    // Favorite / Blocked Drivers & Lost & Found Tickets
    val favoriteDrivers: Set<String> = emptySet(),
    val blockedDrivers: Set<String> = emptySet(),
    /** Driver of the trip shown in the receipt, for "В избранные" / "Не назначать". */
    val receiptDriverId: String? = null,
    val lostItemTickets: List<LostItemTicket> = emptyList(),
    // Driver Pro: Destination Filter, Tips & Instant Payouts
    val driverHomeFilterEnabled: Boolean = false,
    val driverHomeTargetDistrict: String = "Джал",
    val driverOrderStage: DriverOrderStage = DriverOrderStage.EN_ROUTE_TO_PICKUP,
    val driverOrderWaitingSeconds: Int = 0,
    val driverActivityScore: Int = 100,
    val driverAutoAccept: Boolean = false,
    val driverEnabledTariffs: Set<String> = setOf("econom", "comfort", "comfort_plus", "business", "minivan"),
    val driverPendingPassengerRating: DriverIncomingOrder? = null,
    val driverPayouts: List<DriverPayoutRecord> = emptyList(),
    // 12-Feature Ecosystem Upgrade State
    val themeMode: AppThemeMode = AppThemeMode.SUN,
    val mapLayerStyle: MapLayerStyle = MapLayerStyle.STANDARD,
    val carpoolModeEnabled: Boolean = false,
    val driverBackToBackOffer: DriverIncomingOrder? = null,
    val driverQueuedNextOrder: DriverIncomingOrder? = null,
    /** Line at the airport or station: place (1 = next) and how many cars wait there. */
    val driverQueueSpotId: String? = null,
    val driverQueuePosition: Int = 0,
    val driverQueueSize: Int = 0,
    val driverShiftPass: DriverShiftPass = DriverShiftPass.NONE,
    val driverCoffeeBreakActive: Boolean = false,
    val driverActiveOrderMessages: List<DriverChatMessage> = emptyList(),
    /** How many messages of the ride chat were already seen, for the "new messages" badge. */
    val passengerChatSeen: Int = 0,
    val driverChatSeen: Int = 0,
    val tourGuideTopic: String? = null,
    val tourGuideText: String? = null,
    val tourGuideLoading: Boolean = false,
    // Owner Bank Details & Automated Commission Split
    val ownerBankConfig: OwnerBankConfig = OwnerBankConfig(),
    val ownerPendingBalanceSom: Int = 0,
    val ownerTotalSettledSom: Int = 0,
    val ownerCommissionLedger: List<OwnerCommissionEntry> = emptyList(),
    val ownerSettlements: List<OwnerBankSettlementRecord> = listOf(
        OwnerBankSettlementRecord(
            id = "os_seed_1",
            bankName = "MBank",
            destinationMasked = "•••• 9960",
            amountSom = 6840,
            entriesCount = 42,
            automatic = true,
            liveGatewayDelivered = false,
            referenceCode = "KGT-AUTO-88412",
            timeLabel = "Вчера, 23:55"
        )
    ),
    val ownerPayoutBusy: Boolean = false
) {
    /** Last digits of the card that pays, or null when none is linked. */
    val cardMask: String? get() = myCards.firstOrNull { it.active }?.mask

    val referralCode: String
        get() {
            val clean = profile.displayName.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(4).ifBlank { "KG" }
            return "KG-${clean}250"
        }
    val routeDistanceKm: Double
        get() = when (serviceType) {
            ServiceType.INTERCITY -> selectedIntercityRoute.distanceKm
            ServiceType.HOURLY -> selectedExcursion?.distanceKm ?: (hourlyHours * 18.0)
            // No destination yet: tariffs show their starting price, not a price to a made-up point.
            else -> if (serviceType == ServiceType.TAXI && dropoffAddress.isBlank()) 0.0
            else liveRouteDistanceKm ?: KgGeoCatalog.haversineKm(pickupPoint, dropoffPoint)
        }

    val routeDurationMin: Int
        get() = when (serviceType) {
            ServiceType.INTERCITY -> selectedIntercityRoute.durationMin
            ServiceType.HOURLY -> (selectedExcursion?.hours ?: hourlyHours) * 60
            else -> liveRouteDurationMin ?: KgGeoCatalog.estimateDurationMin(routeDistanceKm)
        }

    val selectedTariff: TaxiTariff
        get() = priced(
            KgGeoCatalog.taxiTariffs.firstOrNull { it.id == selectedTariffId } ?: KgGeoCatalog.taxiTariffs[1]
        )

    /** Intercity route with the owner's seat price, if set. */
    fun pricedRoute(r: IntercityRoute): IntercityRoute =
        appConfig.intercity[r.id]?.let { r.copy(seatPriceSom = it) } ?: r

    /** Tariff with the owner's current prices: the price of the passenger's city wins over the common one. */
    fun priced(t: TaxiTariff): TaxiTariff =
        (appConfig.cityTariffs[selectedCity.name]?.get(t.id) ?: appConfig.tariffs[t.id])
            ?.let { t.copy(baseSom = it.baseSom, perKmSom = it.perKmSom) } ?: t

    val priceBreakdown: PriceBreakdown
        get() {
            val base: Int
            val distCost: Int
            when (serviceType) {
                ServiceType.TAXI -> {
                    val t = selectedTariff
                    base = t.baseSom
                    distCost = (routeDistanceKm * t.perKmSom).roundToInt()
                }
                ServiceType.HOURLY -> {
                    base = selectedExcursion?.priceSom ?: (hourlyHours * 650)
                    distCost = 0
                }
                ServiceType.COURIER -> {
                    base = 120
                    distCost = (routeDistanceKm * 18).roundToInt()
                }
                ServiceType.CARGO -> {
                    val vehicleBase = when {
                        cargoVehicle.contains("Газель") -> 900
                        cargoVehicle.contains("Спринтер") -> 750
                        else -> 550
                    }
                    base = vehicleBase + cargoLoaders * 350
                    distCost = (routeDistanceKm * 38).roundToInt()
                }
                ServiceType.INTERCITY -> {
                    val seats = selectedIntercitySeats.ifEmpty { setOf(2) }
                    base = intercityOptions.total(pricedRoute(selectedIntercityRoute), seats)
                    distCost = 0
                }
                ServiceType.FOOD -> {
                    val foodSum = foodCart.sumOf { it.item.priceSom * it.quantity }
                    val delivery = if ((FeatureFlags.WALLET && profile.kgOneActive) || foodCart.isEmpty()) 0 else 110
                    base = foodSum
                    distCost = delivery
                }
            }

            val waypointsCost = if (serviceType == ServiceType.TAXI || serviceType == ServiceType.COURIER) {
                waypoints.size * 45
            } else 0
            val meetAndGreetCost = if (meetAndGreetEnabled && serviceType == ServiceType.TAXI) {
                if ((FeatureFlags.WALLET && profile.kgOneActive)) 0 else 150
            } else 0
            val timePercent = if (serviceType == ServiceType.TAXI || serviceType == ServiceType.COURIER) {
                appConfig.timeSurchargePercent(taxiScheduledMillis ?: nowMillis())
            } else 0
            val timeExtra = ((base + distCost) * timePercent / 100.0).roundToInt()
            val rawSubtotal = base + distCost + waypointsCost + meetAndGreetCost + timeExtra
            val surgeExtraRaw = if (serviceType == ServiceType.TAXI && selectedCity.effectiveSurge > 1.0) {
                ((rawSubtotal * (selectedCity.effectiveSurge - 1.0))).roundToInt()
            } else 0
            // KG Plus protects against 50% of surge during rush hour
            val surgeExtra = if ((FeatureFlags.WALLET && profile.kgOneActive)) (surgeExtraRaw * 0.5).roundToInt() else surgeExtraRaw
            val withSurge = rawSubtotal + surgeExtra
            val speedDelta = if (serviceType == ServiceType.TAXI) {
                val flatPriority = if (pickupSpeed == PickupSpeed.PRIORITY && (FeatureFlags.WALLET && profile.kgOneActive)) 0 else pickupSpeed.flatDeltaSom
                ((withSurge * (pickupSpeed.multiplier - 1.0)).roundToInt()) + flatPriority
            } else 0
            val afterSpeed = max(50, withSurge + speedDelta)
            val carpoolDisc = if (serviceType == ServiceType.TAXI && carpoolModeEnabled) {
                (afterSpeed * 0.30).roundToInt()
            } else 0
            val afterCarpool = max(45, afterSpeed - carpoolDisc)
            val kgOneDisc = if (FeatureFlags.WALLET && profile.kgOneActive && serviceType != ServiceType.FOOD) {
                (afterCarpool * 0.07).roundToInt()
            } else 0
            val promoDisc = if (appliedPromoPercent > 0) {
                (afterCarpool * appliedPromoPercent / 100.0).roundToInt()
            } else 0
            val afterDisc = max(40, afterCarpool - kgOneDisc - promoDisc)
            val bonusUsed = if (useBonusPoints) minOf(profile.bonusPoints, afterDisc / 2) else 0
            // The price the passenger offered for an intercity trip is final: no discounts on top of it.
            val total = if (serviceType == ServiceType.INTERCITY && intercityOptions.ownPriceSom != null) base else max(40, afterDisc - bonusUsed)
            val cashback = if ((FeatureFlags.WALLET && profile.kgOneActive)) max(10, (total * 0.10).roundToInt()) else max(5, (total * 0.05).roundToInt())

            return PriceBreakdown(
                baseSom = base,
                distanceSom = distCost,
                surgeSom = surgeExtra,
                speedDeltaSom = speedDelta,
                kgOneDiscountSom = kgOneDisc,
                promoDiscountSom = promoDisc,
                bonusUsedSom = bonusUsed,
                finalTotalSom = total,
                splitCount = splitCount,
                waypointsSom = waypointsCost,
                meetAndGreetSom = meetAndGreetCost,
                carpoolDiscountSom = carpoolDisc,
                kgPlusCashbackSom = cashback,
                timeSurchargeSom = timeExtra,
                timeSurchargePercent = timePercent
            )
        }
}
/** Delivery of food or groceries by a courier, the goods are paid separately. */
const val FOOD_DELIVERY_FEE_SOM = 150

/** Order marks in the ride comment (the driver sees them). */
/** Starts the order number the courier names at the venue. */
const val ORDER_MARK = "Заказ № "
/** Each extra venue on the same trip adds this to the delivery fee. */
const val EXTRA_VENUE_FEE_SOM = 50
/** Hidden part of a delivery comment: ids of the second and later venues of one trip. */
const val EXTRA_SHOPS_MARK = "Заведения: "

/** One venue of a delivery: what to take there. */
data class FoodPart(val shopId: String, val label: String, val items: String, val goodsSom: Int, val point: GeoPoint?)
const val PRIORITY_MARK = "Приоритет: подача быстрее"
const val PHONE_MARK = "По звонку"
const val WAIT_SAVE_MARK = "Подождать: дешевле, подача позже"

/** Drivers repeat the photo check of the car and themselves this often. */
const val PHOTO_CHECK_DAYS = 30

/** The commission that applied to an order made at [millis]. */
fun KgTaxiUiState.commissionAt(millis: Long): Int =
    appConfig.commissionHistory.rateAt(millis, ownerBankConfig.commissionPercent)

/** Money the account must hold to take this order, or null when it can be taken. */
fun KgTaxiUiState.accountNeedFor(order: DriverIncomingOrder): Int? {
    if (!appConfig.prepaid || !com.example.util.AppKind.isDriver) return null
    // Money paid to the service itself costs the driver nothing in advance. A transfer to the driver's card does.
    if (order.paidToService) return null
    fun fee(price: Int) = com.example.data.model.DriverBalance.orderFee(price, ownerBankConfig.commissionPercent, driverFeePeriods)
    // The trip being driven now has not been charged yet.
    val need = fee(order.grossFareSom) + (driverAcceptedOrder?.let { fee(it.grossFareSom) } ?: 0)
    return need.takeIf { driverBalance.accountSom < it }
}
