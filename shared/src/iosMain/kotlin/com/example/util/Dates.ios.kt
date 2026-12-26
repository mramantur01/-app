package com.example.util

import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitHour
import platform.Foundation.NSCalendarUnitMinute
import platform.Foundation.NSCalendarUnitMonth
import platform.Foundation.NSCalendarUnitWeekday
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSDate
import platform.Foundation.NSDateComponents
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.timeIntervalSince1970

/** Always the usual calendar: a phone may be set to another one (Buddhist, Japanese). */
internal val gregorian: NSCalendar get() = NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian)

internal fun dateOf(millis: Long): NSDate = NSDate.dateWithTimeIntervalSince1970(millis / 1000.0)

actual fun momentOf(millis: Long): Moment {
    val units = NSCalendarUnitYear or NSCalendarUnitMonth or NSCalendarUnitDay or NSCalendarUnitHour or NSCalendarUnitMinute or NSCalendarUnitWeekday
    val c = gregorian.components(units, fromDate = dateOf(millis))
    return Moment(c.year.toInt(), c.month.toInt(), c.day.toInt(), c.hour.toInt(), c.minute.toInt(), c.weekday.toInt())
}

actual fun millisOf(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
    val c = NSDateComponents()
    c.year = year.toLong(); c.month = month.toLong(); c.day = day.toLong(); c.hour = hour.toLong(); c.minute = minute.toLong()
    return ((gregorian.dateFromComponents(c)?.timeIntervalSince1970 ?: 0.0) * 1000).toLong()
}

actual fun formatDate(millis: Long, pattern: String, english: Boolean): String {
    val f = NSDateFormatter()
    f.calendar = gregorian
    f.locale = NSLocale(localeIdentifier = if (english) "en_US_POSIX" else "ru_RU")
    f.dateFormat = pattern
    return f.stringFromDate(dateOf(millis))
}
