package com.example.ui.components

import com.example.data.db.PhoneContext
import platform.CoreLocation.CLHeading
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.darwin.NSObject

private class Compass(private val onCourse: (Float) -> Unit) : NSObject(), CLLocationManagerDelegateProtocol {
    override fun locationManager(manager: CLLocationManager, didUpdateHeading: CLHeading) {
        // Negative means the iPhone is not sure: metal or a magnet near by.
        if (didUpdateHeading.headingAccuracy < 0) return
        onCourse((if (didUpdateHeading.trueHeading >= 0) didUpdateHeading.trueHeading else didUpdateHeading.magneticHeading).toFloat())
    }
}

internal actual fun PhoneContext.watchCompass(onCourse: (Float) -> Unit): () -> Unit {
    if (!CLLocationManager.headingAvailable()) return {}
    // The manager does not hold its listener: what stops the compass holds both.
    val listener = Compass(onCourse)
    val manager = CLLocationManager().apply {
        delegate = listener
        headingFilter = 2.0
        startUpdatingHeading()
    }
    return {
        manager.stopUpdatingHeading()
        if (manager.delegate === listener) manager.delegate = null
    }
}
