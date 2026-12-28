package com.example.util

import android.content.Context
import com.example.data.firebase.IntercityTrip
import com.example.data.firebase.PushTokenRegistry
import com.example.data.firebase.SharedRide
import com.google.firebase.crashlytics.FirebaseCrashlytics
import java.io.File

/** [PhoneJobs] on Android: notifications, background checks, services and the updater of this app. */
class AndroidPhoneJobs(private val app: Context) : PhoneJobs {
    override val canChooseMelody = true
    override fun chooseMelody(kind: SoundKind) = SoundAndNotificationManager.openSoundSettings(app, kind)
    override fun ensureChannels() = SoundAndNotificationManager.ensureChannels(app)
    override fun setSoundOn(on: Boolean) = SoundAndNotificationManager.setSoundOn(app, on)
    override fun playCue(cue: SoundCue, soundEnabled: Boolean) = SoundAndNotificationManager.playCue(cue, soundEnabled)
    override fun buzz() = SoundAndNotificationManager.buzz(app)
    override fun vibrateNewOrder() = SoundAndNotificationManager.vibrateNewOrder(app)
    override fun startOrderVibration(id: String) = SoundAndNotificationManager.startOrderVibration(app, id)
    override fun stopOrderVibration() = SoundAndNotificationManager.stopOrderVibration(app)
    override fun postNewOrder(title: String, body: String) = SoundAndNotificationManager.postNewOrder(app, title, body)
    override fun clearNewOrder() = SoundAndNotificationManager.clearNewOrder(app)
    override fun startHelpAlarm() = SoundAndNotificationManager.startHelpAlarm(app)
    override fun clearHelpAlert() = SoundAndNotificationManager.clearHelpAlert(app)
    override fun postNotification(
        title: String, body: String, isHighPriority: Boolean, notificationId: Int?,
        intercityOrderId: String?, myTrips: Boolean, message: Boolean
    ) = SoundAndNotificationManager.postNotification(app, title, body, isHighPriority, notificationId, intercityOrderId, myTrips, message)

    override fun scheduleNews() = NewsWorker.schedule(app)
    override suspend fun checkNews() = NewsAlerts.check(app, this)
    override fun tellRideNews(ride: SharedRide) = NewsAlerts.publish(app, this, NewsAlerts.passengerRides(listOf(ride), emptyMap(), emptySet()))
    override fun rideIsMine(rideId: String) = NewsAlerts.mine(app, this, rideId)

    override fun scheduleBookings() = DriverAlertWork.scheduleBookings(app)
    override fun checkBookings(trips: List<IntercityTrip>) = BookingAlerts.check(app, this, trips)
    override fun stopBookings() = DriverAlertWork.stopBookings(app)

    override fun schedulePreorders() = DriverAlertWork.schedulePreorders(app)
    override fun checkPreorders(preorders: List<SharedRide>) = PreorderAlerts.check(app, this, preorders)
    override fun preorderDays(): Set<Int> = PreorderAlerts.days(app)
    override fun setPreorderDays(days: Set<Int>) {
        PreorderAlerts.setDays(app, days)
        schedulePreorders()
    }
    override fun setPreorderCity(city: String) = PreorderAlerts.setCity(app, city)
    override fun setPreordersPaused(paused: Boolean) = PreorderAlerts.setPaused(app, paused)

    override fun remindOf(booked: List<BookedTrip>, passenger: Boolean) = PreorderReminder.sync(app, booked, passenger)
    override fun remindOfLate(waiting: List<BookedTrip>) = PreorderReminder.syncLate(app, waiting)

    override fun remindToGoOut(hour: Int) = DriverReminderWork.remindToGoOut(app, hour)
    override fun watchCarDates() = DriverReminderWork.watchCarDates(app)

    override fun keepWaiting(on: Boolean) = if (on) RideWaitService.start(app) else RideWaitService.stop(app)
    override fun keepOnLine(on: Boolean) = if (on) DriverOnlineService.start(app) else DriverOnlineService.stop(app)

    private var updateFile: File? = null
    override fun scheduleUpdateCheck() = AppUpdater.scheduleDailyCheck(app)
    override suspend fun findUpdate(): UpdateInfo? = UpdateChecker.check(app)
    override fun canInstallUpdate(): Boolean = AppUpdater.canInstall(app)
    override fun askToInstallUpdates() = AppUpdater.openInstallPermission(app)
    override suspend fun downloadUpdate(info: UpdateInfo, onProgress: (Int) -> Unit): Boolean {
        updateFile = AppUpdater.download(app, info, onProgress) ?: return false
        return true
    }
    override fun updateDownloaded(): Boolean = updateFile?.exists() == true
    override fun installUpdate() = AppUpdater.install(app, checkNotNull(updateFile) { "no update downloaded" })

    override suspend fun updatePushToken(city: String, driverOnline: Boolean) = PushTokenRegistry.update(city, driverOnline)
    override fun crashReportsFor(uid: String) = FirebaseCrashlytics.getInstance().setUserId(uid)
}
