package com.example.util

import com.example.data.db.PhoneContext
import com.example.data.db.keyValues
import com.example.i18n.t
import com.example.ui.components.DriverNotes

/** Two reminders of the driver: to go out before the best hour, and the car's dates coming up. */
object DriverReminders {
    private const val PREFS = "driver_reminders"
    const val LEAD_MIN = 15
    private const val DAY = 86_400_000L
    private val lock = OneAtATime()

    /** A notice the phone shows by itself at a set time. */
    data class Alarm(val id: String, val title: String, val body: String, val at: Long)

    private fun p(c: PhoneContext) = c.keyValues(PREFS)

    /** The hour the driver asked to be reminded of, or -1 when off. */
    fun goHour(c: PhoneContext): Int = p(c).getInt("go_hour", -1)

    /** "9:45" for the hour 10. */
    fun goTimeLabel(hour: Int): String = "${(hour + 23) % 24}:${60 - LEAD_MIN}"

    /** How long until the next time the reminder for [hour] is due. */
    fun goDelayMs(hour: Int, now: Long): Long {
        val m = momentOf(now)
        return (0..2).map { millisOf(m.year, m.month, m.day + it, hour) - LEAD_MIN * 60_000L }.first { it > now } - now
    }

    fun setGoHour(c: PhoneContext, hour: Int) {
        p(c).edit().putInt("go_hour", hour).apply()
        ThisPhone.jobs.remindToGoOut(hour)
    }

    fun goTitle(): String = t("Пора на линию", "Линияга чыгуу убагы")
    fun goBody(hour: Int): String = t("С $hour:00 у вас обычно самый выгодный час.", "Саат $hour:00 тартып адатта эң пайдалуу убакыт.")

    /** 0 = too early, 1 = a week or less, 2 = tomorrow, today or overdue. */
    fun dueStage(daysLeft: Int): Int = when {
        daysLeft <= 1 -> 2
        daysLeft <= 7 -> 1
        else -> 0
    }

    private class CarDate(val key: String, val label: String, val due: Long) {
        fun told(stage: Int) = "${key}_${due}_$stage"
    }

    private fun carDates(c: PhoneContext): List<CarDate> = listOf(
        "oil" to t("Замена масла", "Май алмаштыруу"), "inspection" to t("Техосмотр", "Техкөрсөтүү"), "insurance" to t("Страховка", "Камсыздандыруу")
    ).map { (key, label) -> CarDate(key, label, DriverNotes.reminder(c, key)) }.filter { it.due != 0L }

    private fun daysLeft(due: Long, now: Long): Int = (due - now).floorDiv(DAY).toInt() + 1

    private fun bodyOf(days: Int): String = when {
        days < 0 -> t("Просрочено на ${-days} дн.", "${-days} күнгө кечикти.")
        days == 0 -> t("Сегодня последний день.", "Бүгүн акыркы күн.")
        else -> t("Осталось дней: $days.", "Калган күн: $days.")
    }

    /** Tells what is due now. Each step is announced once for each date. */
    fun checkCarDates(c: PhoneContext) = lock.alone {
        val now = nowMillis()
        carDates(c).forEach { date ->
            val days = daysLeft(date.due, now)
            val stage = dueStage(days)
            if (stage == 0 || p(c).getBoolean(date.told(stage), false)) return@forEach
            ThisPhone.jobs.postNotification(date.label, bodyOf(days), notificationId = date.key.hashCode())
            p(c).edit().putBoolean(date.told(stage), true).apply()
        }
    }

    /**
     * For a phone that shows notices at a set time by itself (iPhone): a week and a day before each date, at 10:00.
     * These steps count as told, so opening the page does not repeat them.
     */
    fun carAlarms(c: PhoneContext, now: Long = nowMillis()): List<Alarm> = carDates(c).flatMap { date ->
        listOf(7, 1).mapNotNull { days ->
            val at = date.due - days * DAY + 10 * 3600_000L
            if (at <= now) return@mapNotNull null
            p(c).edit().putBoolean(date.told(dueStage(days)), true).apply()
            Alarm("car_${date.key}_$days", date.label, bodyOf(days), at)
        }
    }
}
