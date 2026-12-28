@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.util

import com.example.data.db.IosPhone
import com.example.data.db.keyValues
import com.example.data.firebase.savePushAddress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import platform.BackgroundTasks.BGAppRefreshTaskRequest
import platform.BackgroundTasks.BGTask
import platform.BackgroundTasks.BGTaskScheduler
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.UIKit.UIApplication
import platform.UIKit.registerForRemoteNotifications
import platform.darwin.NSObject
import swiftPMImport.dev.gitlive.firebase.messaging.FIRMessaging
import swiftPMImport.dev.gitlive.firebase.messaging.FIRMessagingDelegateProtocol

/** A look at the orders while the app is closed. The iPhone itself decides when, not more often than every 15 minutes. */
internal object IosBackground {
    /** The same name stands in Info.plist (BGTaskSchedulerPermittedIdentifiers): "com.kgtaxi.app.news". */
    private val NEWS get() = "${NSBundle.mainBundle.bundleIdentifier}.news"
    private val settings get() = IosPhone.keyValues("background")
    private val scope = MainScope()

    /** Only while the app is starting: later the iPhone refuses. */
    fun register() {
        BGTaskScheduler.sharedScheduler.registerForTaskWithIdentifier(NEWS, usingQueue = null) { task -> task?.let(::look) }
    }

    /** One look; it asks for the next one itself. */
    fun schedule() {
        val request = BGAppRefreshTaskRequest(identifier = NEWS)
        request.earliestBeginDate = dateOf(nowMillis() + 15 * 60_000L)
        BGTaskScheduler.sharedScheduler.submitTaskRequest(request, error = null)
    }

    private fun look(task: BGTask) {
        schedule()
        val job = scope.launch {
            // Also when the time is up: the iPhone must be told in any case.
            task.setTaskCompletedWithSuccess(runCatching { ask() }.isSuccess)
        }
        task.expirationHandler = { job.cancel() }
    }

    private suspend fun ask() {
        NewsAlerts.check(IosPhone, IosPhoneJobs)
        if (!AppKind.isDriver) return
        if (settings.getBoolean("bookings", false)) BookingAlerts.look(IosPhone, IosPhoneJobs)
        PreorderAlerts.look(IosPhone, IosPhoneJobs)
    }

    /** Seats taken in the driver's own trips. */
    fun watchBookings(on: Boolean) = settings.edit().putBoolean("bookings", on).apply()
}

/** The iPhone's address for the server's pushes. */
internal object IosPush {
    private val address = MutableStateFlow<String?>(null)
    /** Firebase does not hold its listener. */
    private val listener = Listener()

    fun start() {
        FIRMessaging.messaging().delegate = listener
        // Works without the permission to show notifications too.
        UIApplication.sharedApplication.registerForRemoteNotifications()
    }

    /** Apple's own address of this phone; Firebase makes ours out of it. */
    fun phoneIs(token: NSData) { FIRMessaging.messaging().APNSToken = token }

    suspend fun save(city: String, driverOnline: Boolean) {
        try {
            // Right after the start the address is still on its way.
            val now = withTimeoutOrNull(30_000L) { address.filterNotNull().first() } ?: return
            savePushAddress(now, city, driverOnline)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // No network: pushes just won't arrive; the app still works.
            logProblem("Push", "address not saved: ${e::class.simpleName}")
        }
    }

    private class Listener : NSObject(), FIRMessagingDelegateProtocol {
        override fun messaging(messaging: FIRMessaging, didReceiveRegistrationToken: String?) { address.value = didReceiveRegistrationToken }
    }
}
