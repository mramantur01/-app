package com.example.data.firebase

import android.content.Context
import com.example.data.db.AndroidAccounts
import com.example.data.db.AndroidDb
import com.example.data.db.AndroidServerCalls
import com.example.data.db.keyValues

// The shared repositories, made the way the Android code always made them: from a Context.

fun DriverQueueRepository(context: Context): DriverQueueRepository = DriverQueueRepository(AndroidDb.of(context), AndroidDb.uid)

fun DriverLocationRepository(context: Context): DriverLocationRepository = DriverLocationRepository(AndroidDb.of(context), AndroidDb.uid)

fun HelpCallRepository(context: Context): HelpCallRepository = HelpCallRepository(AndroidDb.of(context), AndroidDb.uid)

fun RideShareRepository(context: Context): RideShareRepository = RideShareRepository(AndroidDb.of(context), AndroidDb.uid)

fun ShopRepository(context: Context): ShopRepository = ShopRepository(AndroidDb.of(context))

fun TaxiParkRepository(context: Context): TaxiParkRepository = TaxiParkRepository(AndroidDb.of(context))

fun PhoneCodeRepository(context: Context): PhoneCodeRepository =
    PhoneCodeRepository(AndroidDb.of(context), AndroidAccounts, AndroidServerCalls, context.keyValues("phone_confirmed"))

fun PaymentRepository(context: Context): PaymentRepository = PaymentRepository(AndroidDb.of(context), AndroidServerCalls)

fun AppConfigRepository(context: Context): AppConfigRepository = AppConfigRepository(AndroidDb.of(context))

fun SupportRepository(context: Context): SupportRepository = SupportRepository(AndroidDb.of(context), AndroidAccounts)

fun BusinessRequestRepository(context: Context): BusinessRequestRepository = BusinessRequestRepository(AndroidDb.of(context), AndroidAccounts)

fun AnnouncementRepository(context: Context): AnnouncementRepository = AnnouncementRepository(AndroidDb.of(context))

fun DriverApplicationWatcher(context: Context): DriverApplicationWatcher = DriverApplicationWatcher(AndroidDb.of(context), AndroidAccounts)

fun AccountDeletionRepository(context: Context): AccountDeletionRepository = AccountDeletionRepository(AndroidDb.of(context), AndroidAccounts)

fun ReferralRepository(context: Context): ReferralRepository = ReferralRepository(AndroidDb.of(context), AndroidAccounts)

fun PayQrRepository(context: Context): PayQrRepository = PayQrRepository(AndroidDb.of(context), AndroidDb.uid)

/** Makes the picked picture small and saves it as the driver's payment QR. */
suspend fun PayQrRepository.save(context: Context, uri: android.net.Uri): Boolean {
    if (AndroidDb.uid() == null) return false
    return savePhoto(encodePhoto(context, uri) ?: return false)
}

fun RideRepository(context: Context): RideRepository = RideRepository(AndroidDb.of(context), AndroidDb.uid)

fun IntercityRepository(context: Context): IntercityRepository {
    val app = context.applicationContext
    return IntercityRepository(AndroidDb.of(app), AndroidDb.uid) { tripId -> com.example.util.NewsAlerts.watchRequest(app, tripId) }
}

fun RegistrationRepository(context: Context): RegistrationRepository = RegistrationRepository(AndroidDb.of(context), AndroidDb.uid)

fun OwnerRepository(context: Context): OwnerRepository = OwnerRepository(AndroidDb.of(context))

fun FirestoreSyncRepository(context: Context): FirestoreSyncRepository = FirestoreSyncRepository(AndroidDb.of(context), AndroidDb.uid)
