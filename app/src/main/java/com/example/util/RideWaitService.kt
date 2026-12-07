package com.example.util

import com.example.i18n.t
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Keeps the app alive while a passenger's order is active, so "the driver took it", "the car is here"
 * and chat messages arrive with the app minimized or the screen off.
 */
class RideWaitService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, buildNotification(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                startForeground(NOTIFICATION_ID, buildNotification(this))
            }
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (wakeLock == null) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "KGTaxi:RideWait").apply {
                setReferenceCounted(false)
                acquire(3 * 60 * 60 * 1000L)
            }
        }
        return START_NOT_STICKY
    }

    /** Android 15 limits this kind of service in time: it must stop when told. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelf()
    }

    override fun onDestroy() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "kg_taxi_ride_wait"
        private const val NOTIFICATION_ID = 4244

        /** True while a passenger's order is active. */
        @Volatile
        var active = false
            private set

        fun start(context: Context) {
            active = true
            runCatching { ContextCompat.startForegroundService(context, Intent(context, RideWaitService::class.java)) }
        }

        fun stop(context: Context) {
            active = false
            runCatching { context.stopService(Intent(context, RideWaitService::class.java)) }
        }

        private fun buildNotification(context: Context): android.app.Notification {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, t("KG Taxi — Ваш заказ", "KG Taxi — Буйрутмаңыз"), NotificationManager.IMPORTANCE_LOW).apply {
                        description = t("Показывается, пока выполняется ваш заказ", "Буйрутмаңыз аткарылып жатканда көрсөтүлөт")
                    }
                )
            }
            val open = PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(t("Ваш заказ активен", "Буйрутмаңыз активдүү"))
                .setContentText(t("Сообщим, когда водитель приедет.", "Айдоочу келгенде кабарлайбыз."))
                .setOngoing(true)
                .setContentIntent(open)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .build()
        }
    }
}
