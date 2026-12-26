package com.example.util

import com.example.i18n.Lang

/** A moment on the phone's calendar. [month]: 1..12. [weekDay]: 1 = Sunday … 7 = Saturday. */
data class Moment(val year: Int, val month: Int, val day: Int, val hour: Int, val minute: Int, val weekDay: Int)

expect fun momentOf(millis: Long): Moment

/** The start of that minute. Days and hours past the end go on into the next month or day. */
expect fun millisOf(year: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0): Long

/** A date as text: "dd.MM HH:mm", "d MMMM". Names of months and days in Russian or [english]. */
expect fun formatDate(millis: Long, pattern: String, english: Boolean = Lang.en): String
