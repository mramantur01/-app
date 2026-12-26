package com.example.util

import com.example.i18n.t

/** When to remind of a booked trip and in what words. Each phone sets the alarm its own way. */
object TripReminder {
    private const val BEFORE_MS = 30 * 60_000L
    private const val PASSENGER_BEFORE_MS = 60 * 60_000L

    /** The driver is reminded 30 minutes before, the passenger an hour before. */
    fun at(departureMillis: Long, passenger: Boolean): Long = departureMillis - if (passenger) PASSENGER_BEFORE_MS else BEFORE_MS

    fun title(passenger: Boolean): String =
        if (passenger) t("Ваша поездка через 1 час", "Сапарыңыз 1 сааттан кийин")
        else t("Предзаказ через 30 минут", "Алдын ала буйрутма 30 мүнөттөн кийин")

    fun body(route: String, departureMillis: Long, passenger: Boolean, driverFound: Boolean): String {
        val time = if (departureMillis > 0) formatDate(departureMillis, "HH:mm", english = true) else ""
        return when {
            !passenger -> t("Выезд в $time: $route. Откройте приложение и начните поездку.", "$time чыгуу: $route. Тиркемени ачып, сапарды баштаңыз.")
            driverFound -> t("Выезд в $time: $route. Водитель уже назначен, будьте готовы.", "$time чыгуу: $route. Айдоочу дайындалган, даяр болуңуз.")
            else -> t("Выезд в $time: $route. Водитель ещё не найден, мы продолжаем искать.", "$time чыгуу: $route. Айдоочу азырынча табыла элек, издеп жатабыз.")
        }
    }

    /** The departure time has come and no driver was found. */
    fun lateTitle(): String = t("Время поездки вышло", "Сапардын убактысы өттү")
    fun lateBody(route: String): String =
        t("$route. Водитель не найден? Нажмите «Изменить» и выберите новое время.", "$route. Айдоочу табылган жокпу? «Өзгөртүү» баскычын басып, жаңы убакыт тандаңыз.")

    /** One departure of one trip: a new time is a new notice. */
    fun key(trip: BookedTrip): String = "${trip.rideId}_${trip.departureMillis}"

    /**
     * What to do about [waiting] trips on a phone that shows a set alarm by itself, even when the app is closed (iPhone).
     * [alarms] and [told] are the keys kept from the last time: an alarm that was set has been seen, so it is not repeated.
     */
    fun late(waiting: List<BookedTrip>, alarms: Set<String>, told: Set<String>, now: Long): Late {
        val (ahead, passed) = waiting.filter { !it.driverFound }.partition { it.departureMillis > now }
        return Late(ahead, passed.filter { key(it) !in alarms && key(it) !in told }, passed.map(::key).toSet())
    }

    /** [ahead] gets an alarm at its departure, [tell] is told now; [told] is to be kept. */
    class Late(val ahead: List<BookedTrip>, val tell: List<BookedTrip>, val told: Set<String>)
}
