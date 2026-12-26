package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale

actual fun momentOf(millis: Long): Moment = GregorianCalendar().run {
    timeInMillis = millis
    Moment(get(Calendar.YEAR), get(Calendar.MONTH) + 1, get(Calendar.DAY_OF_MONTH), get(Calendar.HOUR_OF_DAY), get(Calendar.MINUTE), get(Calendar.DAY_OF_WEEK))
}

actual fun millisOf(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
    GregorianCalendar(year, month - 1, day, hour, minute, 0).timeInMillis

private val russian = Locale.Builder().setLanguage("ru").build()

actual fun formatDate(millis: Long, pattern: String, english: Boolean): String =
    SimpleDateFormat(pattern, if (english) Locale.US else russian).format(Date(millis))
