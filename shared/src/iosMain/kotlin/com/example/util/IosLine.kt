@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.util

import com.example.data.model.GeoPoint
import kotlinx.cinterop.useContents
import platform.CoreLocation.CLActivityTypeAutomotiveNavigation
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLDistanceFilterNone
import platform.CoreLocation.kCLLocationAccuracyBest
import platform.Foundation.NSError
import platform.Foundation.timeIntervalSinceNow
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * Keeps KG Driver awake while the driver is on the line. An iPhone lets an app work behind other apps and with the
 * screen off only while it follows the place, so orders arrive as long as this runs. A blue mark by the clock tells of it.
 */
internal object IosLine {
    private var manager: CLLocationManager? = null
    private val listener = Listener()
    private var last: CLLocation? = null

    fun keep(on: Boolean) = dispatch_async(dispatch_get_main_queue()) {
        // The passenger app has no right to it, and the iPhone would close it for asking.
        if (AppKind.isDriver && on != (manager != null)) if (on) start() else stop()
    }

    private fun start() {
        manager = CLLocationManager().apply {
            delegate = listener
            desiredAccuracy = kCLLocationAccuracyBest
            // Every second, standing still too: the place must stay fresh.
            distanceFilter = kCLDistanceFilterNone
            activityType = CLActivityTypeAutomotiveNavigation
            pausesLocationUpdatesAutomatically = false
            allowsBackgroundLocationUpdates = true
            showsBackgroundLocationIndicator = true
            startUpdatingLocation()
        }
    }

    private fun stop() {
        manager?.stopUpdatingLocation()
        manager?.delegate = null
        manager = null
        last = null
    }

    /** The place this has just seen, so nobody has to wait for a new search. */
    fun place(): GeoPoint? = last?.takeIf { it.timestamp.timeIntervalSinceNow > -30.0 }?.coordinate?.useContents { GeoPoint(latitude, longitude) }

    private class Listener : NSObject(), CLLocationManagerDelegateProtocol {
        override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) { last = didUpdateLocations.lastOrNull() as? CLLocation }
        /** Without it a lost signal closes the app. */
        override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) = Unit
    }
}
