package com.example.util

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** [BookingAlerts] and [PreorderAlerts] while the app is closed: a look about every 15 minutes. */
object DriverAlertWork {
    private const val BOOKINGS = "booking_check"
    private const val PREORDERS = "preorder_alerts_check"

    fun scheduleBookings(context: Context) =
        plan(context, BOOKINGS, PeriodicWorkRequestBuilder<BookingCheckWorker>(15, TimeUnit.MINUTES).setConstraints(online()).build())

    fun stopBookings(context: Context) { WorkManager.getInstance(context).cancelUniqueWork(BOOKINGS) }

    /** Starts or stops the look depending on whether any day is chosen. */
    fun schedulePreorders(context: Context) {
        if (PreorderAlerts.days(context).isEmpty()) WorkManager.getInstance(context).cancelUniqueWork(PREORDERS)
        else plan(context, PREORDERS, PeriodicWorkRequestBuilder<PreorderCheckWorker>(15, TimeUnit.MINUTES).setConstraints(online()).build())
    }

    private fun online() = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    private fun plan(context: Context, name: String, request: PeriodicWorkRequest) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(name, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}

// Android remembers a planned job by the name of its class: these two keep theirs.
class BookingCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        runCatching { BookingAlerts.look(applicationContext, AndroidPhoneJobs(applicationContext)) }.fold({ Result.success() }, { Result.retry() })
}

class PreorderCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        runCatching { PreorderAlerts.look(applicationContext, AndroidPhoneJobs(applicationContext)) }.fold({ Result.success() }, { Result.retry() })
}
