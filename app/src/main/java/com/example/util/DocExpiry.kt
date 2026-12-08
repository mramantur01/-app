package com.example.util

import com.example.i18n.t
import com.example.ui.screens.parseRuDate

/** Driver documents with an end date: ОСАГО, техосмотр and taxi licence ("ДД.ММ.ГГГГ"). */
object DocExpiry {
    /** Start warning this many days before the end date. */
    const val WARN_DAYS = 14

    /** Days left including today; negative when already expired; null when the date is empty or wrong. */
    fun daysLeft(date: String, now: Long = System.currentTimeMillis()): Int? {
        val end = parseRuDate(date.trim()) ?: return null
        return Math.floorDiv(end + 86_400_000L - now, 86_400_000L).toInt()
    }

    fun isSoon(date: String): Boolean = daysLeft(date)?.let { it <= WARN_DAYS } == true

    /** One line for the driver about documents that end soon, or null when all is fine. */
    fun warning(insuranceUntil: String, inspectionUntil: String, taxiLicenseUntil: String = ""): String? {
        val parts = listOf(
            Triple(t("ОСАГО", "ОСАГО"), insuranceUntil, 0),
            Triple(t("Техосмотр", "Техкароо"), inspectionUntil, 1),
            Triple(t("Лицензия такси", "Такси лицензиясы"), taxiLicenseUntil, 2)
        ).mapNotNull { (name, date, _) ->
            val d = daysLeft(date) ?: return@mapNotNull null
            when {
                d < 0 -> t("$name закончился $date", "$name $date бүттү")
                d <= WARN_DAYS -> t("$name заканчивается через $d дн. ($date)", "$name $d күндөн кийин бүтөт ($date)")
                else -> null
            }
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(". ")
    }
}
