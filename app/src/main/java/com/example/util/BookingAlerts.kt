package com.example.util

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.firebase.IntercityRepository
import com.example.data.firebase.IntercityTrip
import com.example.data.firebase.isLate
import com.example.i18n.t
import java.util.concurrent.TimeUnit

/**
 * Tells the driver that somebody booked a seat on their trip: at once while the app is open,
 * and by a background check (about every 15 minutes) when it is closed.
 */
object BookingAlerts {
    private const val PREFS = "booking_alerts"
    private const val WORK_NAME = "booking_check"

    /** Seats taken since the last notification; 0 when nothing new. */
    fun newSeats(taken: Int, told: Int): Int = maxOf(0, taken - told)

    @Synchronized
    fun check(context: Context, trips: List<IntercityTrip>) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val edit = p.edit()
        trips.filter { it.status == IntercityTrip.OPEN }.forEach { trip ->
            val taken = trip.seatsTotal - trip.seatsLeft
            val fresh = newSeats(taken, p.getInt(trip.id, 0))
            if (fresh > 0) SoundAndNotificationManager.postNotification(
                context,
                t("Новая бронь: ${trip.fromCity} → ${trip.toCity}", "Жаңы брондоо: ${trip.fromCity} → ${trip.toCity}"),
                t("Заняли мест: $fresh. Нажмите, чтобы посмотреть.", "Ээленген орун: $fresh. Көрүү үчүн басыңыз."),
                notificationId = trip.id.hashCode(),
                myTrips = true
            )
            // A cancelled booking lowers the count, so the next one is announced again.
            edit.putInt(trip.id, taken)
            // The time has passed with seats free: ask once per departure time to move it.
            if (trip.isLate() && p.getLong("late_${trip.id}", 0L) != trip.departureMillis) {
                SoundAndNotificationManager.postNotification(
                    context,
                    t("Время выезда вышло: ${trip.fromCity} → ${trip.toCity}", "Жолго чыгуу убактысы өттү: ${trip.fromCity} → ${trip.toCity}"),
                    t("Ещё ищете пассажиров? Свободно мест: ${trip.seatsLeft}. Поменяйте время.", "Дагы жүргүнчү издеп жатасызбы? Бош орун: ${trip.seatsLeft}. Убакытты өзгөртүңүз."),
                    // Its own id: it must not replace the "new booking" notice.
                    notificationId = trip.id.hashCode() + 1,
                    myTrips = true
                )
                edit.putLong("late_${trip.id}", trip.departureMillis)
            }
        }
        edit.apply()
    }

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<BookingCheckWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun stop(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}

/** Background look at the driver's own trips. */
class BookingCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val trips = runCatching { IntercityRepository(applicationContext).fetchMyDriverTrips() }.getOrNull() ?: return Result.retry()
        BookingAlerts.check(applicationContext, trips)
        return Result.success()
    }
}
