package com.example.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Reminds the driver 30 minutes before a booked pre-order, and the passenger 1 hour before their pre-order.
 * Alarms are kept in step with the list of booked pre-orders: new ones are set, gone ones cancelled.
 */
object PreorderReminder {
    private const val PREFS = "preorder_reminders"
    private const val KEY_IDS = "ids"

    fun sync(context: Context, booked: List<BookedTrip>, passenger: Boolean = false) {
        val app = context.applicationContext
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = prefs.getStringSet(KEY_IDS, emptySet()).orEmpty()
        val now = System.currentTimeMillis()
        val keep = mutableSetOf<String>()
        booked.forEach { b ->
            val at = TripReminder.at(b.departureMillis, passenger)
            if (at <= now) return@forEach
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(app, b.rideId, b.route, b.departureMillis, passenger, b.driverFound)) }
            keep += b.rideId
        }
        (old - keep).forEach { id -> runCatching { am.cancel(pending(app, id, "", 0L, passenger, true)) } }
        prefs.edit().putStringSet(KEY_IDS, keep).apply()
    }

    private const val KEY_LATE = "late_ids"
    private const val KEY_LATE_TOLD = "late_told"

    /** The passenger is told once, at the departure time, that no driver was found and the time should be moved. */
    fun syncLate(context: Context, waiting: List<BookedTrip>, now: Long = System.currentTimeMillis()) {
        val app = context.applicationContext
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = prefs.getStringSet(KEY_LATE, emptySet()).orEmpty()
        val told = prefs.getStringSet(KEY_LATE_TOLD, emptySet()).orEmpty()
        val keep = mutableSetOf<String>()
        val stillTold = mutableSetOf<String>()
        waiting.filter { !it.driverFound }.forEach { b ->
            // A new departure time is a new notice.
            val key = "${b.rideId}_${b.departureMillis}"
            if (b.departureMillis > now) {
                runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, b.departureMillis, late(app, b.rideId, b.route)) }
                keep += b.rideId
            } else {
                // The alarm may have shown it already while the app was closed: the same id only replaces it.
                if (key !in told) showLate(app, b.rideId, b.route)
                stillTold += key
            }
        }
        (old - keep).forEach { id -> runCatching { am.cancel(late(app, id, "")) } }
        prefs.edit().putStringSet(KEY_LATE, keep).putStringSet(KEY_LATE_TOLD, stillTold).apply()
    }

    internal fun showLate(context: Context, rideId: String, route: String) {
        SoundAndNotificationManager.postNotification(
            context,
            TripReminder.lateTitle(),
            TripReminder.lateBody(route),
            notificationId = rideId.hashCode() + 2
        )
    }

    private fun late(context: Context, rideId: String, route: String): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            rideId.hashCode(),
            Intent(context, PreorderReminderReceiver::class.java)
                .setAction("com.example.PREORDER_LATE.$rideId")
                .putExtra("route", route)
                .putExtra("lateRide", rideId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun pending(context: Context, rideId: String, route: String, departure: Long, passenger: Boolean, driverFound: Boolean): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            rideId.hashCode(),
            Intent(context, PreorderReminderReceiver::class.java)
                .setAction("com.example.PREORDER_REMINDER.$rideId")
                .putExtra("route", route)
                .putExtra("departure", departure)
                .putExtra("passenger", passenger)
                .putExtra("driverFound", driverFound),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
}

class PreorderReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val route = intent.getStringExtra("route").orEmpty()
        intent.getStringExtra("lateRide")?.let { PreorderReminder.showLate(context, it, route); return }
        val departure = intent.getLongExtra("departure", 0L)
        val passenger = intent.getBooleanExtra("passenger", false)
        SoundAndNotificationManager.postNotification(
            context,
            TripReminder.title(passenger),
            TripReminder.body(route, departure, passenger, intent.getBooleanExtra("driverFound", true))
        )
    }
}
