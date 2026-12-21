package com.example

import android.app.NotificationManager
import android.content.Context
import android.os.Looper
import android.os.Vibrator
import androidx.test.core.app.ApplicationProvider
import com.example.util.SoundAndNotificationManager
import com.example.util.SoundCue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class VibrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val vibrator get() = shadowOf(context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)

    @Before fun start() {
        SoundAndNotificationManager.stopOrderVibration(context)
        SoundAndNotificationManager.ensureChannels(context)
        SoundAndNotificationManager.setSoundOn(context, true)
    }

    @Test fun aNewOrderShakesForTenSeconds() {
        SoundAndNotificationManager.startOrderVibration(context, "a")
        assertTrue(vibrator.isVibrating)
        assertEquals(0, vibrator.repeat)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(11))
        assertTrue(vibrator.isCancelled)
    }

    @Test fun takingTheOrderStopsIt() {
        SoundAndNotificationManager.startOrderVibration(context, "b")
        SoundAndNotificationManager.clearNewOrder(context)
        assertTrue(vibrator.isCancelled)
    }

    @Test fun aMutedCueVibrates() {
        SoundAndNotificationManager.playCue(SoundCue.DRIVER_ARRIVED, soundEnabled = false)
        assertTrue(vibrator.isVibrating)
    }

    @Test fun everyNotificationChannelVibrates() {
        val nm = context.getSystemService(NotificationManager::class.java)
        assertTrue(nm.notificationChannels.filter { it.id.startsWith("kg_taxi") }.all { it.shouldVibrate() })
        SoundAndNotificationManager.setSoundOn(context, false)
        SoundAndNotificationManager.postNotification(context, "t", "b", notificationId = 5)
        assertEquals("kg_taxi_muted_v3", shadowOf(nm).getNotification(5).channelId)
        assertFalse(SoundAndNotificationManager.soundOn(context))
    }
}
