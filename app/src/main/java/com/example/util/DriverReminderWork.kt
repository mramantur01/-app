package com.example.util

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** [DriverReminders] while the app is closed. */
object DriverReminderWork {
    private const val GO_WORK = "driver_go_out"
    private const val CAR_WORK = "driver_car_dates"

    fun remindToGoOut(c: Context, hour: Int) {
        if (hour < 0) WorkManager.getInstance(c).cancelUniqueWork(GO_WORK)
        else scheduleGo(c, hour, ExistingWorkPolicy.REPLACE)
    }

    internal fun scheduleGo(c: Context, hour: Int, policy: ExistingWorkPolicy) {
        val request = OneTimeWorkRequestBuilder<GoOutWorker>()
            .setInitialDelay(DriverReminders.goDelayMs(hour, System.currentTimeMillis()), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(c).enqueueUniqueWork(GO_WORK, policy, request)
    }

    /** Looks at the car's dates twice a day. */
    fun watchCarDates(c: Context) {
        val request = PeriodicWorkRequestBuilder<CarDatesWorker>(12, TimeUnit.HOURS).build()
        WorkManager.getInstance(c).enqueueUniquePeriodicWork(CAR_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}

// Android remembers a planned job by the name of its class: these two keep theirs.
class GoOutWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val hour = DriverReminders.goHour(applicationContext)
        if (hour < 0) return Result.success()
        SoundAndNotificationManager.postNotification(applicationContext, DriverReminders.goTitle(), DriverReminders.goBody(hour), notificationId = "go_out".hashCode())
        // And again tomorrow.
        DriverReminderWork.scheduleGo(applicationContext, hour, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }
}

class CarDatesWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        DriverReminders.checkCarDates(applicationContext)
        return Result.success()
    }
}
