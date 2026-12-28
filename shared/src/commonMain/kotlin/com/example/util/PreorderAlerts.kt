package com.example.util

import com.example.data.db.PhoneContext
import com.example.data.db.keyValues
import com.example.data.firebase.RideRepository
import com.example.data.firebase.SharedRide
import com.example.i18n.t

/**
 * Driver picks week days (Mon…Sun). When a new intercity pre-order for one of those days
 * appears in the driver's city, a notification is shown — while the app is open (live list)
 * and in the background (check every 15 minutes).
 */
object PreorderAlerts {
    private const val PREFS = "preorder_alerts"
    private const val KEY_DAYS = "days"
    private const val KEY_SEEN = "seen"
    private const val KEY_CITY = "city"
    private const val KEY_READY = "ready"
    private val lock = OneAtATime()

    fun days(context: PhoneContext): Set<Int> =
        prefs(context).getStringSet(KEY_DAYS, emptySet()).orEmpty().mapNotNull { it.toIntOrNull() }.toSet()

    fun setDays(context: PhoneContext, days: Set<Int>) {
        prefs(context).edit().putStringSet(KEY_DAYS, days.map { it.toString() }.toSet()).apply()
    }

    /** Set while a prepaid account is empty: no notifications about new pre-orders. */
    fun setPaused(context: PhoneContext, paused: Boolean) {
        prefs(context).edit().putBoolean("paused", paused).apply()
    }

    fun setCity(context: PhoneContext, city: String) {
        prefs(context).edit().putString(KEY_CITY, city).apply()
    }

    /** Show a notification for each new pre-order on a chosen day. Each pre-order is announced once. */
    fun check(context: PhoneContext, phone: PhoneJobs, preorders: List<SharedRide>) = lock.alone {
        val p = prefs(context)
        val days = days(context)
        val seen = p.getStringSet(KEY_SEEN, emptySet()).orEmpty().toMutableSet()
        val ready = p.getBoolean(KEY_READY, false)
        val now = nowMillis()
        val fresh = preorders.filter { r ->
            val at = r.scheduledAtMillis ?: return@filter false
            at > now && r.id !in seen && dayOf(at) in days
        }
        // The first time: remember what is already there, so we don't send a pile of old ones.
        if (ready && days.isNotEmpty() && !p.getBoolean("paused", false)) {
            fresh.take(5).forEach { r ->
                val whenText = r.scheduledAtMillis?.let { formatDeparture(it) }.orEmpty()
                phone.postNotification(
                    t("Новый предзаказ: $whenText", "Жаңы алдын ала буйрутма: $whenText"),
                    if (r.serviceType == "INTERCITY") t("${r.city} → ${r.dropoffAddress} • ${r.priceSom} сом. Нажмите, чтобы открыть заказ.", "${r.city} → ${r.dropoffAddress} • ${r.priceSom} сом. Буйрутманы ачуу үчүн басыңыз.")
                    else t("${r.city} → ${r.dropoffAddress} • ${r.priceSom} сом. Откройте KG Taxi, чтобы взять заказ.", "${r.city} → ${r.dropoffAddress} • ${r.priceSom} сом. Буйрутманы алуу үчүн KG Taxi'ни ачыңыз."),
                    intercityOrderId = r.id.takeIf { r.serviceType == "INTERCITY" }
                )
            }
        }
        seen += preorders.map { it.id }
        // Keep the list short.
        val trimmed = if (seen.size > 300) seen.toList().takeLast(200).toSet() else seen
        p.edit().putStringSet(KEY_SEEN, trimmed).putBoolean(KEY_READY, true).apply()
    }

    /** One look while the app is closed. Throws when the orders cannot be read. */
    suspend fun look(context: PhoneContext, phone: PhoneJobs) {
        if (days(context).isEmpty()) return
        val city = city(context) ?: return
        check(context, phone, RideRepository(context).fetchOpenPreorders(city))
    }

    private fun city(context: PhoneContext): String? = prefs(context).getString(KEY_CITY, null)

    private fun dayOf(millis: Long): Int = momentOf(millis).weekDay

    private fun prefs(context: PhoneContext) = context.keyValues(PREFS)
}
