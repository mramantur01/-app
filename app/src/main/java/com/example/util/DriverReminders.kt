package com.example.util

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.i18n.t
import com.example.ui.components.DriverNotes
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** Two reminders of the driver: to go out before the best hour, and the car's dates coming up. */
object DriverReminders {
    private const val PREFS = "driver_reminders"
    private const val GO_WORK = "driver_go_out"
    private const val CAR_WORK = "driver_car_dates"
    private const val LEAD_MIN = 15

    private fun p(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The hour the driver asked to be reminded of, or -1 when off. */
    fun goHour(c: Context): Int = p(c).getInt("go_hour", -1)

    /** "9:45" for the hour 10. */
    fun goTimeLabel(hour: Int): String = "${(hour + 23) % 24}:${60 - LEAD_MIN}"

    /** How long until the next time the reminder for [hour] is due. */
    fun goDelayMs(hour: Int, now: Long): Long {
        val at = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            add(Calendar.MINUTE, -LEAD_MIN)
        }
        while (at.timeInMillis <= now) at.add(Calendar.DAY_OF_MONTH, 1)
        return at.timeInMillis - now
    }

    fun setGoHour(c: Context, hour: Int) {
        p(c).edit().putInt("go_hour", hour).apply()
        if (hour < 0) WorkManager.getInstance(c).cancelUniqueWork(GO_WORK)
        else scheduleGo(c, hour, ExistingWorkPolicy.REPLACE)
    }

    internal fun scheduleGo(c: Context, hour: Int, policy: ExistingWorkPolicy) {
        val request = OneTimeWorkRequestBuilder<GoOutWorker>()
            .setInitialDelay(goDelayMs(hour, System.currentTimeMillis()), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(c).enqueueUniqueWork(GO_WORK, policy, request)
    }

    /** 0 = too early, 1 = a week or less, 2 = tomorrow, today or overdue. */
    fun dueStage(daysLeft: Int): Int = when {
        daysLeft <= 1 -> 2
        daysLeft <= 7 -> 1
        else -> 0
    }

    /** Looks at the car's dates twice a day. */
    fun watchCarDates(c: Context) {
        val request = PeriodicWorkRequestBuilder<CarDatesWorker>(12, TimeUnit.HOURS).build()
        WorkManager.getInstance(c).enqueueUniquePeriodicWork(CAR_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    @Synchronized
    fun checkCarDates(c: Context) {
        val items = listOf("oil" to t("Замена масла", "Май алмаштыруу"), "inspection" to t("Техосмотр", "Техкөрсөтүү"), "insurance" to t("Страховка", "Камсыздандыруу"))
        items.forEach { (key, label) ->
            val due = DriverNotes.reminder(c, key)
            if (due == 0L) return@forEach
            val days = Math.floorDiv(due - System.currentTimeMillis(), 86_400_000L).toInt() + 1
            val stage = dueStage(days)
            // Each step is announced once for each date.
            val told = "${key}_${due}_$stage"
            if (stage == 0 || p(c).getBoolean(told, false)) return@forEach
            val body = when {
                days < 0 -> t("Просрочено на ${-days} дн.", "${-days} күнгө кечикти.")
                days == 0 -> t("Сегодня последний день.", "Бүгүн акыркы күн.")
                else -> t("Осталось дней: $days.", "Калган күн: $days.")
            }
            SoundAndNotificationManager.postNotification(c, label, body, notificationId = key.hashCode())
            p(c).edit().putBoolean(told, true).apply()
        }
    }
}

class GoOutWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val hour = DriverReminders.goHour(applicationContext)
        if (hour < 0) return Result.success()
        SoundAndNotificationManager.postNotification(
            applicationContext,
            t("Пора на линию", "Линияга чыгуу убагы"),
            t("С $hour:00 у вас обычно самый выгодный час.", "Саат $hour:00 тартып адатта эң пайдалуу убакыт."),
            notificationId = "go_out".hashCode()
        )
        // And again tomorrow.
        DriverReminders.scheduleGo(applicationContext, hour, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }
}

class CarDatesWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        DriverReminders.checkCarDates(applicationContext)
        return Result.success()
    }
}
