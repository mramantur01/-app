package com.example.ui.screens

import com.example.util.millisOf
import com.example.util.momentOf
import com.example.util.nowMillis

private val RU_DATE = Regex("[0-9]{2}\\.[0-9]{2}\\.[0-9]{4}")

/** "ДД.ММ.ГГГГ" -> millis at the start of that day, or null. */
fun parseRuDate(s: String): Long? {
    if (!RU_DATE.matches(s)) return null
    val (day, month, year) = s.split('.').map { it.toInt() }
    val at = millisOf(year, month, day)
    // 31.02 would slide into March: such a day does not exist.
    return at.takeIf { momentOf(it).run { this.year == year && this.month == month && this.day == day } }
}

/** Full years from a birth date "ДД.ММ.ГГГГ". */
fun ageFromRuDate(s: String): Int? {
    val b = momentOf(parseRuDate(s) ?: return null)
    val now = momentOf(nowMillis())
    val hadBirthday = now.month * 100 + now.day >= b.month * 100 + b.day
    return (now.year - b.year - if (hadBirthday) 0 else 1).takeIf { it in 0..120 }
}
