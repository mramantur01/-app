package com.example.util

import com.example.data.db.PhoneContext
import com.example.data.db.keyValues
import com.example.data.firebase.IntercityRepository
import com.example.data.firebase.IntercityTrip
import com.example.data.firebase.isLate
import com.example.i18n.t

/**
 * Tells the driver that somebody booked a seat on their trip: at once while the app is open,
 * and by a background check (about every 15 minutes) when it is closed.
 */
object BookingAlerts {
    private const val PREFS = "booking_alerts"
    private val lock = OneAtATime()

    /** Seats taken since the last notification; 0 when nothing new. */
    fun newSeats(taken: Int, told: Int): Int = maxOf(0, taken - told)

    fun check(context: PhoneContext, phone: PhoneJobs, trips: List<IntercityTrip>) = lock.alone {
        val p = context.keyValues(PREFS)
        val edit = p.edit()
        trips.filter { it.status == IntercityTrip.OPEN }.forEach { trip ->
            val taken = trip.seatsTotal - trip.seatsLeft
            val fresh = newSeats(taken, p.getInt(trip.id, 0))
            if (fresh > 0) phone.postNotification(
                t("Новая бронь: ${trip.fromCity} → ${trip.toCity}", "Жаңы брондоо: ${trip.fromCity} → ${trip.toCity}"),
                t("Заняли мест: $fresh. Нажмите, чтобы посмотреть.", "Ээленген орун: $fresh. Көрүү үчүн басыңыз."),
                notificationId = trip.id.hashCode(),
                myTrips = true
            )
            // A cancelled booking lowers the count, so the next one is announced again.
            edit.putInt(trip.id, taken)
            // The time has passed with seats free: ask once per departure time to move it.
            if (trip.isLate() && p.getLong("late_${trip.id}", 0L) != trip.departureMillis) {
                phone.postNotification(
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

    /** One look while the app is closed. Throws when the trips cannot be read. */
    suspend fun look(context: PhoneContext, phone: PhoneJobs) = check(context, phone, IntercityRepository(context).fetchMyDriverTrips())
}
