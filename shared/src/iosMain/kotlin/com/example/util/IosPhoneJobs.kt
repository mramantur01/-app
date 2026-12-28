@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.util

import com.example.data.db.IosPhone
import com.example.data.db.keyValues
import com.example.data.firebase.IntercityTrip
import com.example.data.firebase.SharedRide
import swiftPMImport.dev.gitlive.firebase.crashlytics.FIRCrashlytics

/** [PhoneJobs] on iPhone. */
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
    override fun vibrateNewOrder() { if (!IosDriverSignals.shaking) buzz() }
    override fun startOrderVibration(id: String) = IosDriverSignals.shake(id)
    override fun stopOrderVibration() = IosDriverSignals.stopShaking()
    override fun postNewOrder(title: String, body: String) =
        IosNotices.post(title, body, id = IosNotices.NEW_ORDER, important = false, sound = IosDriverSignals.NEW_ORDER_SOUND, urgent = true)
    override fun clearNewOrder() {
        stopOrderVibration()
        IosNotices.remove(IosNotices.NEW_ORDER)
    }
    override fun startHelpAlarm() = IosDriverSignals.startSiren()
    override fun clearHelpAlert() {
        stopOrderVibration()
        IosDriverSignals.stopSiren()
        IosNotices.remove(IosNotices.HELP_CALL)
    }
    override fun rideIsMine(rideId: String) = NewsAlerts.mine(IosPhone, this, rideId)

    // The look while the app is closed (IosBackground) asks about these too.
    override fun scheduleBookings() = IosBackground.watchBookings(true)
    override fun checkBookings(trips: List<IntercityTrip>) = BookingAlerts.check(IosPhone, this, trips)
    override fun stopBookings() = IosBackground.watchBookings(false)
    override fun schedulePreorders() = Unit
    override fun checkPreorders(preorders: List<SharedRide>) = PreorderAlerts.check(IosPhone, this, preorders)
    override fun preorderDays(): Set<Int> = PreorderAlerts.days(IosPhone)
    override fun setPreorderDays(days: Set<Int>) = PreorderAlerts.setDays(IosPhone, days)
    override fun setPreorderCity(city: String) = PreorderAlerts.setCity(IosPhone, city)
    override fun setPreordersPaused(paused: Boolean) = PreorderAlerts.setPaused(IosPhone, paused)

    override fun remindToGoOut(hour: Int) {
        if (hour < 0) return IosNotices.cancel(listOf(GO_OUT))
        IosNotices.post(
            DriverReminders.goTitle(), DriverReminders.goBody(hour), id = GO_OUT,
            everyDay = (hour + 23) % 24 to 60 - DriverReminders.LEAD_MIN
        )
    }
    override fun watchCarDates() {
        val kept = IosPhone.keyValues("driver_reminders")
        IosNotices.cancel(kept.getStringSet(CAR_ALARMS, emptySet()).orEmpty().toList())
        val ahead = DriverReminders.carAlarms(IosPhone)
        ahead.forEach { IosNotices.post(it.title, it.body, id = it.id, at = it.at) }
        kept.edit().putStringSet(CAR_ALARMS, ahead.map { it.id }.toSet()).apply()
    }
    override fun keepOnLine(on: Boolean) = IosLine.keep(on)

    private const val GO_OUT = "go_out"
    private const val CAR_ALARMS = "car_alarms"
}
