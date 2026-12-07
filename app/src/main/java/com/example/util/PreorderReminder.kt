package com.example.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.i18n.t

/**
 * Reminds the driver 30 minutes before a booked pre-order.
 * Alarms are kept in step with the list of booked pre-orders: new ones are set, gone ones cancelled.
 */
object PreorderReminder {
    private const val PREFS = "preorder_reminders"
    private const val KEY_IDS = "ids"
    private const val BEFORE_MS = 30 * 60_000L

    data class Booked(val rideId: String, val departureMillis: Long, val route: String)

    fun sync(context: Context, booked: List<Booked>) {
        val app = context.applicationContext
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = prefs.getStringSet(KEY_IDS, emptySet()).orEmpty()
        val now = System.currentTimeMillis()
        val keep = mutableSetOf<String>()
        booked.forEach { b ->
            val at = b.departureMillis - BEFORE_MS
            if (at <= now) return@forEach
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(app, b.rideId, b.route, b.departureMillis)) }
            keep += b.rideId
        }
        (old - keep).forEach { id -> runCatching { am.cancel(pending(app, id, "", 0L)) } }
        prefs.edit().putStringSet(KEY_IDS, keep).apply()
    }

    private fun pending(context: Context, rideId: String, route: String, departure: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            rideId.hashCode(),
            Intent(context, PreorderReminderReceiver::class.java)
                .setAction("com.example.PREORDER_REMINDER.$rideId")
                .putExtra("route", route)
                .putExtra("departure", departure),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
}

class PreorderReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val route = intent.getStringExtra("route").orEmpty()
        val departure = intent.getLongExtra("departure", 0L)
        val time = if (departure > 0) java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date(departure)) else ""
        SoundAndNotificationManager.postNotification(
            context,
            t("Предзаказ через 30 минут", "Алдын ала буйрутма 30 мүнөттөн кийин"),
            t("Выезд в $time: $route. Откройте приложение и начните поездку.", "$time чыгуу: $route. Тиркемени ачып, сапарды баштаңыз.")
        )
    }
}
