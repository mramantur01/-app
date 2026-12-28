package com.example.util

import com.example.i18n.Lang

/** A moment on the phone's calendar. [month]: 1..12. [weekDay]: 1 = Sunday … 7 = Saturday. */
data class Moment(val year: Int, val month: Int, val day: Int, val hour: Int, val minute: Int, val weekDay: Int)

expect fun momentOf(millis: Long): Moment

/** The start of that minute. Days and hours past the end go on into the next month or day. */
expect fun millisOf(year: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0): Long

/** A date as text: "dd.MM HH:mm", "d MMMM". Names of months and days in Russian or [english]. */
expect fun formatDate(millis: Long, pattern: String, english: Boolean = Lang.en): String

/** The start of that day, or with [week] of its Monday, or with [month] of the 1st. */
fun dayStart(millis: Long, week: Boolean = false, month: Boolean = false): Long {
    val m = momentOf(millis)
    return millisOf(m.year, m.month, if (month) 1 else if (week) m.day - (m.weekDay + 5) % 7 else m.day)
}

/** How many days the month of that moment has. */
fun daysInMonth(millis: Long): Int {
    val m = momentOf(millis)
    return momentOf(millisOf(m.year, m.month + 1, 1) - 1).day
}

/** The calendar window answers with midnight in London; this is the start of the same day here. */
fun localDay(utcMidnight: Long): Long = millisOf(1970, 1, 1 + utcMidnight.floorDiv(86_400_000L).toInt())
