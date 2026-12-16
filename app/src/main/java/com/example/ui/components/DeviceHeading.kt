package com.example.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.data.model.GeoPoint
import com.example.data.model.KgGeoCatalog
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Compass course from one point to another, in degrees from north. */
fun courseBetween(from: GeoPoint, to: GeoPoint): Float {
    val lat1 = Math.toRadians(from.lat)
    val lat2 = Math.toRadians(to.lat)
    val dLng = Math.toRadians(to.lng - from.lng)
    val y = sin(dLng) * cos(lat2)
    val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
    return ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
}

/** True when two courses differ enough to be worth turning the map (small shakes are ignored). */
fun turnedEnough(old: Float, new: Float): Boolean = abs(((new - old + 540f) % 360f) - 180f) >= 4f

/**
 * Where the driver is heading, or null while [on] is false (or nothing is known yet).
 * While the car moves it is the course between GPS points; while it stands it is the phone's compass.
 */
@Composable
fun rememberHeading(on: Boolean, position: GeoPoint?): Float? {
    val context = LocalContext.current
    var heading by remember { mutableStateOf<Float?>(null) }
    var last by remember { mutableStateOf<GeoPoint?>(null) }
    var movedAt by remember { mutableStateOf(0L) }

    LaunchedEffect(on, position) {
        val p = position
        if (!on || p == null) { last = p; return@LaunchedEffect }
        val from = last
        if (from == null) { last = p; return@LaunchedEffect }
        // Less than 15 m is GPS noise, not movement.
        if (KgGeoCatalog.haversineKm(from, p) >= 0.015) {
            heading = courseBetween(from, p)
            movedAt = System.currentTimeMillis()
            last = p
        }
    }

    DisposableEffect(on) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val listener = object : SensorEventListener {
            private val matrix = FloatArray(9)
            private val angles = FloatArray(3)
            override fun onSensorChanged(event: SensorEvent) {
                // The GPS course wins for a while after the car has moved.
                if (System.currentTimeMillis() - movedAt < 12_000) return
                SensorManager.getRotationMatrixFromVector(matrix, event.values)
                SensorManager.getOrientation(matrix, angles)
                val course = ((Math.toDegrees(angles[0].toDouble()) + 360.0) % 360.0).toFloat()
                val old = heading
                if (old == null || turnedEnough(old, course)) heading = course
            }
            override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit
        }
        if (on && sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { manager?.unregisterListener(listener) }
    }
    return if (on) heading else null
}
