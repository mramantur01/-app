@file:Suppress("UNUSED_PARAMETER")

package com.example.data.firebase

import com.example.data.db.Cloud
import com.example.data.db.PhoneContext
import com.example.data.db.keyValues

// The repositories as every screen makes them.

fun DriverQueueRepository(context: PhoneContext): DriverQueueRepository = DriverQueueRepository(Cloud.database(), Cloud.uid)

fun DriverLocationRepository(context: PhoneContext): DriverLocationRepository = DriverLocationRepository(Cloud.database(), Cloud.uid)

fun HelpCallRepository(context: PhoneContext): HelpCallRepository = HelpCallRepository(Cloud.database(), Cloud.uid)

fun RideShareRepository(context: PhoneContext): RideShareRepository = RideShareRepository(Cloud.database(), Cloud.uid)

fun ShopRepository(context: PhoneContext): ShopRepository = ShopRepository(Cloud.database())

fun TaxiParkRepository(context: PhoneContext): TaxiParkRepository = TaxiParkRepository(Cloud.database())

fun PhoneCodeRepository(context: PhoneContext): PhoneCodeRepository =
    PhoneCodeRepository(Cloud.database(), Cloud.accounts, Cloud.server, context.keyValues("phone_confirmed"))

fun PaymentRepository(context: PhoneContext): PaymentRepository = PaymentRepository(Cloud.database(), Cloud.server)

fun AppConfigRepository(context: PhoneContext): AppConfigRepository = AppConfigRepository(Cloud.database())

fun SupportRepository(context: PhoneContext): SupportRepository = SupportRepository(Cloud.database(), Cloud.accounts)

fun BusinessRequestRepository(context: PhoneContext): BusinessRequestRepository = BusinessRequestRepository(Cloud.database(), Cloud.accounts)

fun AnnouncementRepository(context: PhoneContext): AnnouncementRepository = AnnouncementRepository(Cloud.database())

fun DriverApplicationWatcher(context: PhoneContext): DriverApplicationWatcher = DriverApplicationWatcher(Cloud.database(), Cloud.accounts)

fun AccountDeletionRepository(context: PhoneContext): AccountDeletionRepository = AccountDeletionRepository(Cloud.database(), Cloud.accounts)

fun ReferralRepository(context: PhoneContext): ReferralRepository = ReferralRepository(Cloud.database(), Cloud.accounts)

fun PayQrRepository(context: PhoneContext): PayQrRepository = PayQrRepository(Cloud.database(), Cloud.uid)

fun RideRepository(context: PhoneContext): RideRepository = RideRepository(Cloud.database(), Cloud.uid)

fun IntercityRepository(context: PhoneContext): IntercityRepository =
    IntercityRepository(Cloud.database(), Cloud.uid) { tripId -> Cloud.onSeatRequest(tripId) }

fun RegistrationRepository(context: PhoneContext): RegistrationRepository = RegistrationRepository(Cloud.database(), Cloud.uid)

fun OwnerRepository(context: PhoneContext): OwnerRepository = OwnerRepository(Cloud.database())

fun FirestoreSyncRepository(context: PhoneContext): FirestoreSyncRepository = FirestoreSyncRepository(Cloud.database(), Cloud.uid)
