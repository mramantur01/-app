package com.example.util

import com.example.data.db.IosPhone
import com.example.data.db.keyValues
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSDateComponents
import platform.Foundation.NSUUID
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatusDenied
import platform.UserNotifications.UNAuthorizationStatusNotDetermined
import platform.UserNotifications.UNCalendarNotificationTrigger
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationInterruptionLevel
import platform.UserNotifications.UNNotificationPresentationOptionBanner
import platform.UserNotifications.UNNotificationPresentationOptionList
import platform.UserNotifications.UNNotificationPresentationOptionNone
import platform.UserNotifications.UNNotificationPresentationOptionSound
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNPushNotificationTrigger
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject
import kotlin.coroutines.resume

/** The iPhone's notifications: shown now or at a set time (then also with the app closed). */
internal object IosNotices {
    /** The server gives its pushes the same names (functions/index.js). */
    const val NEW_ORDER = "new_order"
    const val HELP_CALL = "help_call"
    private const val MY_TRIPS = "my_trips"
    private const val INTERCITY_ORDER = "intercity_order"

    private val center get() = UNUserNotificationCenter.currentNotificationCenter()
    private val settings get() = IosPhone.keyValues("app_settings")
    /** The center does not hold its listener. */
    private val listener = Listener()

    /** Must run before the app has started, or a tap that opened the app is lost. */
    fun start() { center.delegate = listener }

    /** Asks once to show notifications; later the phone answers by itself. */
    suspend fun ask() = suspendCancellableCoroutine { wait ->
        center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound or UNAuthorizationOptionBadge) { _, _ ->
            if (wait.isActive) wait.resume(Unit)
        }
    }

    /** False when the person switched the notifications of this app off. */
    suspend fun allowed(): Boolean = suspendCancellableCoroutine { wait ->
        center.getNotificationSettingsWithCompletionHandler { now ->
            if (wait.isActive) wait.resume(now?.authorizationStatus != UNAuthorizationStatusDenied && now?.authorizationStatus != UNAuthorizationStatusNotDetermined)
        }
    }

    /**
     * A new one with the same [id] replaces the old one. [at]: when to show it, null = now. [everyDay]: at this
     * hour and minute each day. [sound]: a file of [IosDriverSignals]. [urgent]: also when the iPhone is told to be quiet.
     */
    fun post(
        title: String, body: String, id: String? = null, at: Long? = null,
        important: Boolean = true, myTrips: Boolean = false, intercityOrderId: String? = null,
        everyDay: Pair<Int, Int>? = null, sound: String? = null, urgent: Boolean = false
    ) {
        // The passenger can turn off trip notifications in the settings.
        if (important && !settings.getBoolean("trip_notifications", true)) return
        val what = UNMutableNotificationContent()
        what.setTitle(title)
        what.setBody(body)
        if (settings.getBoolean("sound_on", true)) what.setSound(if (sound != null) UNNotificationSound.soundNamed(sound) else UNNotificationSound.defaultSound)
        if (urgent) what.setInterruptionLevel(UNNotificationInterruptionLevel.UNNotificationInterruptionLevelTimeSensitive)
        what.setUserInfo(buildMap<Any?, Any?> {
            if (myTrips) put(MY_TRIPS, "1")
            if (intercityOrderId != null) put(INTERCITY_ORDER, intercityOrderId)
        })
        val moment = when {
            everyDay != null -> UNCalendarNotificationTrigger.triggerWithDateMatchingComponents(
                NSDateComponents().apply { hour = everyDay.first.toLong(); minute = everyDay.second.toLong() }, repeats = true
            )
            at != null -> UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(maxOf(1.0, (at - nowMillis()) / 1000.0), repeats = false)
            else -> null
        }
        center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier(id ?: NSUUID().UUIDString, what, moment), withCompletionHandler = null)
    }

    /** Takes back notifications that wait for their time. */
    fun cancel(ids: List<String>) { if (ids.isNotEmpty()) center.removePendingNotificationRequestsWithIdentifiers(ids) }

    /** Takes a notification off the screen. */
    fun remove(id: String) = center.removeDeliveredNotificationsWithIdentifiers(listOf(id))

    private class Listener : NSObject(), UNUserNotificationCenterDelegateProtocol {
        /** The app is open. It watches its orders itself, so the server's push about the same thing stays silent. */
        override fun userNotificationCenter(
            center: UNUserNotificationCenter, willPresentNotification: UNNotification,
            withCompletionHandler: (UNNotificationPresentationOptions) -> Unit
        ) = withCompletionHandler(
            if (willPresentNotification.request.trigger is UNPushNotificationTrigger) UNNotificationPresentationOptionNone
            // The order itself is already on the screen.
            else if (willPresentNotification.request.identifier == NEW_ORDER) UNNotificationPresentationOptionSound
            else UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionList or UNNotificationPresentationOptionSound
        )

        /** A tap opens the app at the right place. */
        override fun userNotificationCenter(
            center: UNUserNotificationCenter, didReceiveNotificationResponse: UNNotificationResponse,
            withCompletionHandler: () -> Unit
        ) {
            val info = didReceiveNotificationResponse.notification.request.content.userInfo
            if (info[MY_TRIPS] != null) DriverNav.myTrips = true
            (info[INTERCITY_ORDER] as? String)?.let { DriverNav.intercityOrderId = it }
            withCompletionHandler()
        }
    }
}

/** Reminders before a booked trip. The iPhone shows them at their time by itself. */
internal object IosReminders {
    private const val IDS = "ids"
    private const val LATE_ALARMS = "late_alarms"
    private const val LATE_TOLD = "late_told"
    private val store get() = IosPhone.keyValues("preorder_reminders")
    private fun kept(key: String): Set<String> = store.getStringSet(key, emptySet()).orEmpty()

    fun sync(booked: List<BookedTrip>, passenger: Boolean) {
        val now = nowMillis()
        val ahead = booked.filter { TripReminder.at(it.departureMillis, passenger) > now }
        val ids = ahead.map { "remind_${it.rideId}" }.toSet()
        IosNotices.cancel((kept(IDS) - ids).toList())
        ahead.forEach {
            IosNotices.post(
                TripReminder.title(passenger), TripReminder.body(it.route, it.departureMillis, passenger, it.driverFound),
                id = "remind_${it.rideId}", at = TripReminder.at(it.departureMillis, passenger)
            )
        }
        store.edit().putStringSet(IDS, ids).apply()
    }

    fun syncLate(waiting: List<BookedTrip>) {
        val alarms = kept(LATE_ALARMS)
        val plan = TripReminder.late(waiting, alarms, kept(LATE_TOLD), nowMillis())
        val next = plan.ahead.map(TripReminder::key).toSet()
        IosNotices.cancel((alarms - next).map { "late_$it" })
        plan.ahead.forEach { IosNotices.post(TripReminder.lateTitle(), TripReminder.lateBody(it.route), id = "late_${TripReminder.key(it)}", at = it.departureMillis) }
        plan.tell.forEach { IosNotices.post(TripReminder.lateTitle(), TripReminder.lateBody(it.route), id = "late_${TripReminder.key(it)}") }
        store.edit().putStringSet(LATE_ALARMS, next).putStringSet(LATE_TOLD, plan.told).apply()
    }
}
