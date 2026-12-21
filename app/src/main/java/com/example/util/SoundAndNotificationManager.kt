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
    private const val CHANNEL_TRIPS = "kg_taxi_trips_v3"
    private const val CHANNEL_ALERTS = "kg_taxi_alerts_v3"
    private var nextNotificationId = 1001
    private const val NEW_ORDER_ID = 4243
    private const val HELP_ALERT_ID = 4244
    /** Loud channel for new orders (alarm-like sound); a new id, since a channel's sound cannot change later. */
    private const val CHANNEL_NEW_ORDER = "kg_taxi_new_order_v3"
    const val EXTRA_NEW_ORDER = "kg_new_order_alert"
    private const val CHANNEL_MUTED = "kg_taxi_muted_v3"
    /** Messages of the driver and the passenger: their own melody. */
    private const val CHANNEL_CHAT = "kg_taxi_messages_v3"
    private const val CHANNEL_NEW_ORDER_MUTED = "kg_taxi_new_order_muted_v3"
    /** The loud alarm channel for a driver's call for help (the server sends to this id). */
    private const val CHANNEL_HELP = "kg_taxi_help_v1"

    fun ensureChannels(context: Context) {
        appContext = context.applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val tripChannel = NotificationChannel(
                CHANNEL_TRIPS,
                t("KG Taxi — Поездки и заказы", "KG Taxi — Сапарлар жана буйрутмалар"),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
                vibrationPattern = SHORT_BUZZ
                description = t("Уведомления о назначении водителя, подаче и маршруте", "Айдоочу дайындалганы, келиши жана маршрут тууралуу билдирмелер")
            }
            val alertChannel = NotificationChannel(
                CHANNEL_ALERTS,
                t("KG Taxi — Пробки, скидки и ТО", "KG Taxi — Тыгындар, арзандатуулар жана ТО"),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                enableVibration(true)
                vibrationPattern = SHORT_BUZZ
                description = t("Оповещения о пробках, акциях и техобслуживании авто", "Тыгындар, акциялар жана унаа тейлөө тууралуу кабарлар")
            }
            val orderChannel = NotificationChannel(
                CHANNEL_NEW_ORDER,
                t("KG Taxi — Новый заказ (громко)", "KG Taxi — Жаңы буйрутма (катуу)"),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = t("Громкий сигнал и экран нового заказа, даже на заблокированном телефоне", "Жаңы буйрутманын катуу сигналы жана экраны, бөгөттөлгөн телефондо да")
                enableVibration(true)
                vibrationPattern = LONG_ORDER_BUZZ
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
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_CHAT, t("KG Taxi — Сообщения", "KG Taxi — Билдирүүлөр"), NotificationManager.IMPORTANCE_HIGH).apply {
                    enableVibration(true)
                    vibrationPattern = SHORT_BUZZ
                }
            )
            nm.createNotificationChannel(alertChannel)
            nm.createNotificationChannel(orderChannel)
            // A driver asks for help: a real alarm sound that plays on a silent phone too, and a long strong buzz.
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_HELP, t("KG Taxi — Тревога: водителю нужна помощь", "KG Taxi — Тынчсыздануу: айдоочуга жардам керек"), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = t("Сигнал тревоги, когда водитель рядом просит о помощи", "Жакын айдоочу жардам сураганда тынчсыздануу сигналы")
                    enableVibration(true)
                    vibrationPattern = LONG_ORDER_BUZZ
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    setSound(
                        android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_ALARM)
                            ?: android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_RINGTONE),
                        android.media.AudioAttributes.Builder()
                            .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                }
            )
            // With the app's sound switched off: the same notifications, only vibration.
            listOf(
                Triple(CHANNEL_MUTED, t("KG Taxi — Без звука (вибрация)", "KG Taxi — Үнсүз (дирилдөө)"), SHORT_BUZZ),
                Triple(CHANNEL_NEW_ORDER_MUTED, t("KG Taxi — Новый заказ без звука", "KG Taxi — Жаңы буйрутма үнсүз"), LONG_ORDER_BUZZ)
            ).forEach { (id, name, pattern) ->
                nm.createNotificationChannel(NotificationChannel(id, name, NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(null, null)
                    enableVibration(true)
                    vibrationPattern = pattern
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                })
            }
            // Earlier channels without vibration; a channel cannot be changed, only replaced.
            for (old in listOf("kg_taxi_trips_v2", "kg_taxi_alerts_v2", "kg_taxi_new_order_v2", "kg_taxi_muted", "kg_taxi_messages", "kg_taxi_new_order_muted")) nm.deleteNotificationChannel(old)
            nm.deleteNotificationChannel("kg_taxi_trips")
            nm.deleteNotificationChannel("kg_taxi_alerts")
        }
    }

    /** The kinds of signals whose melody can be chosen. */
    enum class SoundKind { NEW_ORDER, TRIPS, MESSAGES, OTHER }

    fun openNewOrderSoundSettings(context: Context) = openSoundSettings(context, SoundKind.NEW_ORDER)

    /** The phone's own screen for this notification channel: melody, volume, vibration. */
    fun openSoundSettings(context: Context, kind: SoundKind) {
        val channel = when (kind) {
            SoundKind.NEW_ORDER -> CHANNEL_NEW_ORDER
            SoundKind.TRIPS -> CHANNEL_TRIPS
            SoundKind.MESSAGES -> CHANNEL_CHAT
            SoundKind.OTHER -> CHANNEL_ALERTS
        }
        ensureChannels(context)
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, channel)
        else Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private var appContext: Context? = null

    /** The app's own sound button: off means silent notifications that only vibrate. */
    fun soundOn(context: Context): Boolean = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE).getBoolean("sound_on", true)
    fun setSoundOn(context: Context, on: Boolean) =
        context.getSharedPreferences("app_settings", Context.MODE_PRIVATE).edit().putBoolean("sound_on", on).apply()

    private val SHORT_BUZZ = longArrayOf(0, 700, 250, 700, 250, 700)
    private val ORDER_PULSE = longArrayOf(0, 1200, 300)
    private val LONG_ORDER_BUZZ = longArrayOf(0, 1200, 300, 1200, 300, 1200)
    /** How long a new order keeps the phone shaking: the time the driver has to take it. */
    const val ORDER_VIBRATION_MS = 10_000L

    private var orderId: String? = null
    private var orderUntil = 0L
    private val main by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }
    private var stopOrder: Runnable? = null

    private fun vibrator(context: Context): android.os.Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") (context.getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator)

    /** [repeat] = -1 plays once, 0 loops until cancelled. [alarm]: felt on a silent phone and in the background too. */
    private fun vibrate(context: Context, pattern: LongArray, repeat: Int, alarm: Boolean) {
        try {
            val v = vibrator(context) ?: return
            val audio = android.media.AudioAttributes.Builder()
                .setUsage(if (alarm) android.media.AudioAttributes.USAGE_ALARM else android.media.AudioAttributes.USAGE_NOTIFICATION)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                @Suppress("DEPRECATION")
                // Full strength on the "on" parts of the pattern where the phone allows it.
                val effect = if (Build.VERSION.SDK_INT >= 26 && v.hasAmplitudeControl()) {
                    android.os.VibrationEffect.createWaveform(pattern, IntArray(pattern.size) { i -> if (i % 2 == 0) 0 else 255 }, repeat)
                } else android.os.VibrationEffect.createWaveform(pattern, repeat)
                v.vibrate(effect, audio)
            } else {
                // Android 7: no VibrationEffect.
                @Suppress("DEPRECATION")
                v.vibrate(pattern, repeat, audio)
            }
        } catch (_: Exception) {
            // No vibrator: nothing to do.
        }
    }

    private fun orderShaking() = orderId != null && android.os.SystemClock.elapsedRealtime() < orderUntil

    /** One short buzz; does not interrupt the long one of a new order. */
    fun buzz(context: Context) {
        if (!orderShaking()) vibrate(context, SHORT_BUZZ, -1, alarm = false)
    }

    /** Shakes until the order is taken, skipped or gone, and never longer than [ORDER_VIBRATION_MS]. */
    @Synchronized
    fun startOrderVibration(context: Context, id: String) {
        if (id == orderId && orderShaking()) return
        val app = context.applicationContext
        stopOrder?.let { main.removeCallbacks(it) }
        orderId = id
        orderUntil = android.os.SystemClock.elapsedRealtime() + ORDER_VIBRATION_MS
        vibrate(app, ORDER_PULSE, 0, alarm = true)
        stopOrder = Runnable { stopOrderVibration(app) }.also { main.postDelayed(it, ORDER_VIBRATION_MS) }
    }

    @Synchronized
    fun stopOrderVibration(context: Context) {
        if (orderId == null) return
        orderId = null
        orderUntil = 0L
        stopOrder?.let { main.removeCallbacks(it) }
        stopOrder = null
        runCatching { vibrator(context)?.cancel() }
    }

    private var alarmPlayer: android.media.MediaPlayer? = null
    private var savedAlarmVolume = -1
    private var stopAlarm: Runnable? = null

    /** A real alarm siren for a call for help; loops up to [seconds] and stops at once on [stopHelpAlarm]. */
    @Synchronized
    fun startHelpAlarm(context: Context, seconds: Int = 20) {
        stopHelpAlarm()
        val app = context.applicationContext
        try {
            // A real alarm must be heard: the alarm volume goes to the top and comes back when it stops.
            (app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.let { am ->
                savedAlarmVolume = am.getStreamVolume(AudioManager.STREAM_ALARM)
                am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
            }
            val uri = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_ALARM)
                ?: android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_RINGTONE)
            alarmPlayer = android.media.MediaPlayer().apply {
                setAudioAttributes(
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(app, uri)
                isLooping = true
                prepare()
                start()
            }
            stopAlarm = Runnable { stopHelpAlarm() }.also { main.postDelayed(it, seconds * 1000L) }
        } catch (_: Exception) {
            alarmPlayer = null
        }
    }

    @Synchronized
    fun stopHelpAlarm() {
        stopAlarm?.let { main.removeCallbacks(it) }
        stopAlarm = null
        runCatching { alarmPlayer?.stop() }
        runCatching { alarmPlayer?.release() }
        alarmPlayer = null
        if (savedAlarmVolume >= 0) {
            runCatching { (appContext?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.setStreamVolume(AudioManager.STREAM_ALARM, savedAlarmVolume, 0) }
            savedAlarmVolume = -1
        }
    }

    /** A single strong buzz: an order assigned or changed by someone else. */
    fun vibrateNewOrder(context: Context) {
        if (!orderShaking()) vibrate(context, LONG_ORDER_BUZZ, -1, alarm = true)
    }

    private var tone: ToneGenerator? = null

    fun playCue(cue: SoundCue, soundEnabled: Boolean) {
        if (!soundEnabled) {
            appContext?.let { buzz(it) }
            return
        }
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
            val builder = NotificationCompat.Builder(context, if (soundOn(context)) CHANNEL_NEW_ORDER else CHANNEL_NEW_ORDER_MUTED)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                // Android 7 has no channels.
                .setVibrate(LONG_ORDER_BUZZ)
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

    /** A driver near by asks for help: the siren, a long buzz and a full-screen card over the lock screen where Android allows it. */
    fun postHelpAlert(context: Context, title: String, body: String) {
        ensureChannels(context)
        startOrderVibration(context, "help_alert")
        startHelpAlarm(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(EXTRA_NEW_ORDER, true)
        val pending = PendingIntent.getActivity(context, 8, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        try {
            val builder = NotificationCompat.Builder(context, CHANNEL_HELP)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVibrate(LONG_ORDER_BUZZ)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setTimeoutAfter(10 * 60_000)
                .setContentIntent(pending)
            val canFull = Build.VERSION.SDK_INT < 34 ||
                (context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() == true)
            if (canFull) builder.setFullScreenIntent(pending, true)
            NotificationManagerCompat.from(context).notify(HELP_ALERT_ID, builder.build())
        } catch (e: SecurityException) {
            Log.w("SoundManager", "Notification permission missing: ${e.message}")
        }
    }

    fun clearHelpAlert(context: Context) {
        stopOrderVibration(context)
        stopHelpAlarm()
        NotificationManagerCompat.from(context).cancel(HELP_ALERT_ID)
    }

    fun clearNewOrder(context: Context) {
        stopOrderVibration(context)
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
        myTrips: Boolean = false,
        message: Boolean = false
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
            val channelId = if (!soundOn(context)) CHANNEL_MUTED else if (message) CHANNEL_CHAT else if (isHighPriority) CHANNEL_TRIPS else CHANNEL_ALERTS
            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(if (isHighPriority) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(openApp(context, intercityOrderId, myTrips))
                .setVibrate(SHORT_BUZZ)

            NotificationManagerCompat.from(context).notify(notificationId ?: nextNotificationId++, builder.build())
        } catch (e: SecurityException) {
            Log.w("SoundManager", "Notification permission missing: ${e.message}")
        }
    }
}
