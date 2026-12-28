package com.example.util

import com.example.data.firebase.IntercityTrip
import com.example.data.firebase.SharedRide

enum class SoundCue {
    DRIVER_ASSIGNED,
    DRIVER_ARRIVED,
    TRIP_COMPLETED,
    RIDE_CHECK_ALERT
}

/** A pre-order with an agreed time: the phone reminds of it. */
data class BookedTrip(val rideId: String, val departureMillis: Long, val route: String, val driverFound: Boolean = true)

/** The kinds of signals whose melody can be chosen. */
enum class SoundKind { NEW_ORDER, TRIPS, MESSAGES, OTHER }

/**
 * What the app logic asks of the phone's own system: sounds, notifications, work while the app is closed, updates.
 * Android and iPhone do these in their own ways, so each app brings its own answer.
 */
interface PhoneJobs {
    /** False when the phone does not let an app's signals have different melodies. */
    val canChooseMelody: Boolean
    /** The phone's own screen for this kind of signal: melody, volume, vibration. */
    fun chooseMelody(kind: SoundKind)

    // Sounds and notifications.
    fun ensureChannels()
    /** The sound button of the app: background notifications follow it too. */
    fun setSoundOn(on: Boolean)
    fun playCue(cue: SoundCue, soundEnabled: Boolean)
    fun buzz()
    fun vibrateNewOrder()
    fun startOrderVibration(id: String)
    fun stopOrderVibration()
    fun postNewOrder(title: String, body: String)
    fun clearNewOrder()
    /** The siren of another driver's call for help, heard with the sound switched off too. */
    fun startHelpAlarm()
    fun clearHelpAlert()
    fun postNotification(
        title: String,
        body: String,
        isHighPriority: Boolean = true,
        notificationId: Int? = null,
        intercityOrderId: String? = null,
        myTrips: Boolean = false,
        message: Boolean = false
    )

    // News about own orders, also while the app is closed.
    fun scheduleNews()
    /** One look at everything of this account. Throws when the data cannot be read. */
    suspend fun checkNews()
    /** Tells what happened to this pre-order, once. */
    fun tellRideNews(ride: SharedRide)
    /** The driver took this order himself: nothing to announce. */
    fun rideIsMine(rideId: String)

    // Seats taken in the driver's intercity trips.
    fun scheduleBookings()
    fun checkBookings(trips: List<IntercityTrip>)
    fun stopBookings()

    // New pre-orders for drivers.
    fun schedulePreorders()
    fun checkPreorders(preorders: List<SharedRide>)
    fun preorderDays(): Set<Int>
    fun setPreorderDays(days: Set<Int>)
    fun setPreorderCity(city: String)
    fun setPreordersPaused(paused: Boolean)

    // Reminders before a booked trip; the list replaces the previous one.
    fun remindOf(booked: List<BookedTrip>, passenger: Boolean = false)
    /** Tells the passenger once, at the departure time, that no driver was found. */
    fun remindOfLate(waiting: List<BookedTrip>)

    /** Every day a quarter of an hour before this [hour]; -1 = no more. */
    fun remindToGoOut(hour: Int)
    /** Reminds of the car's dates while the app is closed too. */
    fun watchCarDates()

    /** Keeps the app awake while the passenger waits for the car. */
    fun keepWaiting(on: Boolean)
    /** Keeps the app awake while the driver is on the line. */
    fun keepOnLine(on: Boolean)

    // A new version of the app.
    fun scheduleUpdateCheck()
    suspend fun findUpdate(): UpdateInfo?
    /** False when the person must first allow the app to install updates. */
    fun canInstallUpdate(): Boolean
    fun askToInstallUpdates()
    /** [onProgress] gets 0..100. False on error. */
    suspend fun downloadUpdate(info: UpdateInfo, onProgress: (Int) -> Unit): Boolean
    /** True when the new version is already on the phone. */
    fun updateDownloaded(): Boolean
    /** Opens the installer; throws when it cannot be opened. */
    fun installUpdate()

    /** Tells the server this phone's address for pushes. */
    suspend fun updatePushToken(city: String, driverOnline: Boolean)
    /** Whose crash reports these are. */
    fun crashReportsFor(uid: String)
}

/** The same [PhoneJobs] for screens that have no view model at hand. Set by the app before any screen. */
object ThisPhone {
    lateinit var jobs: PhoneJobs
}
