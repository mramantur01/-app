@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.util

import com.example.data.db.IosPhone
import com.example.data.db.keyValues
import com.example.data.firebase.IntercityTrip
import com.example.data.firebase.SharedRide
import swiftPMImport.dev.gitlive.firebase.crashlytics.FIRCrashlytics

/** [PhoneJobs] on iPhone, for the passenger app. What only KG Driver asks for does nothing until that app comes to iPhone. */
internal object IosPhoneJobs : PhoneJobs {
    // An iPhone has one sound for all notifications of an app.
    override val canChooseMelody = false
    override fun chooseMelody(kind: SoundKind) = IosPhone.openNotificationSettings()
    override fun ensureChannels() = Unit
    override fun setSoundOn(on: Boolean) = IosPhone.keyValues("app_settings").edit().putBoolean("sound_on", on).apply()
    override fun playCue(cue: SoundCue, soundEnabled: Boolean) = if (soundEnabled) IosSounds.play(cue) else buzz()
    override fun buzz() = IosSounds.buzz()
    override fun postNotification(
        title: String, body: String, isHighPriority: Boolean, notificationId: Int?,
        intercityOrderId: String?, myTrips: Boolean, message: Boolean
    ) = IosNotices.post(title, body, id = notificationId?.toString(), important = isHighPriority, myTrips = myTrips, intercityOrderId = intercityOrderId)

    override fun scheduleNews() = IosBackground.schedule()
    override suspend fun checkNews() = NewsAlerts.check(IosPhone, this)
    override fun tellRideNews(ride: SharedRide) = NewsAlerts.publish(IosPhone, this, NewsAlerts.passengerRides(listOf(ride), emptyMap(), emptySet()))
    override fun remindOf(booked: List<BookedTrip>, passenger: Boolean) = IosReminders.sync(booked, passenger)
    override fun remindOfLate(waiting: List<BookedTrip>) = IosReminders.syncLate(waiting)

    // An iPhone does not let an app stay awake for this: the server's pushes tell about the car.
    override fun keepWaiting(on: Boolean) = Unit

    override suspend fun updatePushToken(city: String, driverOnline: Boolean) = IosPush.save(city, driverOnline)
    override fun crashReportsFor(uid: String) { FIRCrashlytics.crashlytics().setUserID(uid) }

    // The App Store updates the app.
    override fun scheduleUpdateCheck() = Unit
    override suspend fun findUpdate(): UpdateInfo? = null
    override fun canInstallUpdate() = true
    override fun askToInstallUpdates() = Unit
    override suspend fun downloadUpdate(info: UpdateInfo, onProgress: (Int) -> Unit) = false
    override fun updateDownloaded() = false
    override fun installUpdate() = Unit

    // Only for drivers.
    override fun vibrateNewOrder() = Unit
    override fun startOrderVibration(id: String) = Unit
    override fun stopOrderVibration() = Unit
    override fun postNewOrder(title: String, body: String) = Unit
    override fun clearNewOrder() = Unit
    override fun rideIsMine(rideId: String) = Unit
    override fun scheduleBookings() = Unit
    override fun checkBookings(trips: List<IntercityTrip>) = Unit
    override fun stopBookings() = Unit
    override fun schedulePreorders() = Unit
    override fun checkPreorders(preorders: List<SharedRide>) = Unit
    override fun preorderDays(): Set<Int> = emptySet()
    override fun setPreorderDays(days: Set<Int>) = Unit
    override fun setPreorderCity(city: String) = Unit
    override fun setPreordersPaused(paused: Boolean) = Unit
    override fun keepOnLine(on: Boolean) = Unit
}
