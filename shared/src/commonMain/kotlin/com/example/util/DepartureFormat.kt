package com.example.util

import com.example.i18n.t
import kotlin.math.roundToInt

/** "сегодня 18:00", "завтра 08:00" or "26.11 08:00" for an intercity departure. */
fun formatDeparture(millis: Long, now: Long = nowMillis()): String {
    val at = momentOf(millis)
    val time = "${at.hour.pad2()}:${at.minute.pad2()}"
    val date = dayMonth(millis)
    return when (((dayStart(millis) - dayStart(now)) / (24.0 * 60 * 60 * 1000)).roundToInt()) {
        0 -> t("сегодня $date, $time", "бүгүн $date, $time")
        1 -> t("завтра $date, $time", "эртең $date, $time")
        2 -> t("послезавтра $date, $time", "бүрсүгүнү $date, $time")
        else -> "$date $time"
    }
}

/** "20.12": day and month of a moment. */
fun dayMonth(millis: Long): String = momentOf(millis).run { "${day.pad2()}.${month.pad2()}" }

/** Millis of the given day offset (0 = today) at hour:00. */
fun departureMillis(dayOffset: Int, hour: Int, now: Long = nowMillis()): Long =
    momentOf(now).run { millisOf(year, month, day + dayOffset, hour) }

private fun dayStart(millis: Long): Long = momentOf(millis).run { millisOf(year, month, day) }
