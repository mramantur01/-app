package com.example.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.example.data.db.PhoneContext

internal actual fun PhoneContext.watchCompass(onCourse: (Float) -> Unit): () -> Unit {
    val manager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return {}
    val sensor = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: return {}
    val listener = object : SensorEventListener {
        private val matrix = FloatArray(9)
        private val angles = FloatArray(3)
        override fun onSensorChanged(event: SensorEvent) {
            SensorManager.getRotationMatrixFromVector(matrix, event.values)
            SensorManager.getOrientation(matrix, angles)
            onCourse(((Math.toDegrees(angles[0].toDouble()) + 360.0) % 360.0).toFloat())
        }
        override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit
    }
    manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
    return { manager.unregisterListener(listener) }
}
