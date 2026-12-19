package com.example.util

import com.example.i18n.t
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

enum class SoundCue {
    DRIVER_ASSIGNED,
    DRIVER_ARRIVED,
    TRIP_COMPLETED,
    RIDE_CHECK_ALERT
}

object SoundAndNotificationManager {
    private const val CHANNEL_TRIPS = "kg_taxi_trips"
    private const val CHANNEL_ALERTS = "kg_taxi_alerts"
    private var nextNotificationId = 1001
    private const val NEW_ORDER_ID = 4243
    /** Loud channel for new orders (alarm-like sound); a new id, since a channel's sound cannot change later. */
    private const val CHANNEL_NEW_ORDER = "kg_taxi_new_order_v2"
    const val EXTRA_NEW_ORDER = "kg_new_order_alert"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val tripChannel = NotificationChannel(
                CHANNEL_TRIPS,
                t("KG Taxi — Поездки и заказы", "KG Taxi — Сапарлар жана буйрутмалар"),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = t("Уведомления о назначении водителя, подаче и маршруте", "Айдоочу дайындалганы, келиши жана маршрут тууралуу билдирмелер")
            }
            val alertChannel = NotificationChannel(
                CHANNEL_ALERTS,
                t("KG Taxi — Пробки, скидки и ТО", "KG Taxi — Тыгындар, арзандатуулар жана ТО"),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = t("Оповещения о пробках, акциях и техобслуживании авто", "Тыгындар, акциялар жана унаа тейлөө тууралуу кабарлар")
            }
            val orderChannel = NotificationChannel(
                CHANNEL_NEW_ORDER,
                t("KG Taxi — Новый заказ (громко)", "KG Taxi — Жаңы буйрутма (катуу)"),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = t("Громкий сигнал и экран нового заказа, даже на заблокированном телефоне", "Жаңы буйрутманын катуу сигналы жана экраны, бөгөттөлгөн телефондо да")
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400, 200, 400, 200, 600)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                setSound(
                    android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_RINGTONE),
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
            }
            nm.createNotificationChannel(tripChannel)
            nm.createNotificationChannel(alertChannel)
            nm.createNotificationChannel(orderChannel)
        }
    }

    /** The phone's own screen for this notification channel: melody, volume, vibration. */
    fun openNewOrderSoundSettings(context: Context) {
        ensureChannels(context)
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, CHANNEL_NEW_ORDER)
        else Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Strong vibration for a new order, felt even when the phone is on silent. */
    fun vibrateNewOrder(context: Context) {
        try {
            val pattern = longArrayOf(0, 400, 200, 400, 200, 600)
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                val vm = context.getSystemService(android.os.VibratorManager::class.java)
                vm?.defaultVibrator?.vibrate(android.os.VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v?.vibrate(android.os.VibrationEffect.createWaveform(pattern, -1))
                } else {
                    // Android 7: no VibrationEffect.
                    @Suppress("DEPRECATION")
                    v?.vibrate(pattern, -1)
                }
            }
        } catch (_: Exception) {
            // No vibrator: nothing to do.
        }
    }

    private var tone: ToneGenerator? = null

    fun playCue(cue: SoundCue, soundEnabled: Boolean) {
        if (!soundEnabled) return
        try {
            val toneGen = tone ?: ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85).also { tone = it }
            when (cue) {
                SoundCue.DRIVER_ASSIGNED -> toneGen.startTone(ToneGenerator.TONE_PROP_ACK, 260)
                SoundCue.DRIVER_ARRIVED -> toneGen.startTone(ToneGenerator.TONE_PROP_BEEP2, 420)
                SoundCue.TRIP_COMPLETED -> toneGen.startTone(ToneGenerator.TONE_CDMA_CONFIRM, 450)
                SoundCue.RIDE_CHECK_ALERT -> toneGen.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 500)
            }
        } catch (e: Exception) {
            Log.w("SoundManager", "Audio cue skipped: ${e.message}")
        }
    }

    /** One "new order" notification at a time: it is replaced by the next and removed when the order is gone. */
    fun postNewOrder(context: Context, title: String, body: String) {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(EXTRA_NEW_ORDER, true)
        val pending = PendingIntent.getActivity(
            context, 7, open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        try {
            val builder = NotificationCompat.Builder(context, CHANNEL_NEW_ORDER)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setTimeoutAfter(60_000)
                .setContentIntent(pending)
            // Full screen over the lock screen where Android allows it; otherwise a loud banner.
            val canFull = Build.VERSION.SDK_INT < 34 ||
                (context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() == true)
            if (canFull) builder.setFullScreenIntent(pending, true)
            NotificationManagerCompat.from(context).notify(NEW_ORDER_ID, builder.build())
        } catch (e: SecurityException) {
            Log.w("SoundManager", "Notification permission missing: ${e.message}")
        }
    }

    fun clearNewOrder(context: Context) {
        NotificationManagerCompat.from(context).cancel(NEW_ORDER_ID)
    }

    const val EXTRA_INTERCITY_ORDER = "intercity_order"
    const val EXTRA_MY_TRIPS = "my_trips"

    private fun openApp(context: Context, intercityOrderId: String? = null, myTrips: Boolean = false): PendingIntent = PendingIntent.getActivity(
        context, intercityOrderId?.hashCode() ?: if (myTrips) 1 else 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .apply {
                if (intercityOrderId != null) putExtra(EXTRA_INTERCITY_ORDER, intercityOrderId)
                if (myTrips) putExtra(EXTRA_MY_TRIPS, true)
            },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun postNotification(
        context: Context,
        title: String,
        body: String,
        isHighPriority: Boolean = true,
        notificationId: Int? = null,
        intercityOrderId: String? = null,
        myTrips: Boolean = false
    ) {
        // The passenger can turn off trip notifications in the settings.
        if (isHighPriority && !context.getSharedPreferences("app_settings", Context.MODE_PRIVATE).getBoolean("trip_notifications", true)) return
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        try {
            val channelId = if (isHighPriority) CHANNEL_TRIPS else CHANNEL_ALERTS
            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(if (isHighPriority) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(openApp(context, intercityOrderId, myTrips))

            NotificationManagerCompat.from(context).notify(notificationId ?: nextNotificationId++, builder.build())
        } catch (e: SecurityException) {
            Log.w("SoundManager", "Notification permission missing: ${e.message}")
        }
    }
}
