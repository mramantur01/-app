@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.util

import com.example.data.db.PhoneContext
import com.example.data.model.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.CoreLocation.CLGeocoder
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLPlacemark
import platform.Foundation.NSLocale
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.setValue
import platform.Foundation.writeToFile
import platform.Network.nw_path_get_status
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.Network.nw_path_status_satisfied
import platform.SafariServices.SFSafariViewController
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationState
import platform.UIKit.popoverPresentationController
import platform.darwin.dispatch_get_main_queue
import kotlin.coroutines.resume

/** Watches the internet from the first question on. All of it runs on the main thread. */
private object Net {
    var online = true
        private set
    val listeners = mutableListOf<(Boolean) -> Unit>()
    private val monitor = nw_path_monitor_create()

    init {
        nw_path_monitor_set_update_handler(monitor) { path ->
            val now = nw_path_get_status(path) == nw_path_status_satisfied
            if (now != online) {
                online = now
                listeners.toList().forEach { it(now) }
            }
        }
        nw_path_monitor_set_queue(monitor, dispatch_get_main_queue())
        nw_path_monitor_start(monitor)
    }
}

actual fun PhoneContext.isOnline(): Boolean = Net.online

actual fun PhoneContext.watchOnline(onChange: (Boolean) -> Unit): () -> Unit {
    Net.listeners += onChange
    return { Net.listeners -= onChange }
}

actual fun PhoneContext.isOnScreen(): Boolean =
    UIApplication.sharedApplication.applicationState == UIApplicationState.UIApplicationStateActive

actual fun PhoneContext.openPage(url: String) {
    val page = NSURL.URLWithString(url) ?: return
    frontScreen()?.presentViewController(SFSafariViewController(uRL = page), animated = true, completion = null)
}

@Suppress("CAST_NEVER_SUCCEEDS")
actual suspend fun PhoneContext.shareFile(name: String, text: String, title: String, subject: String?, message: String?, email: String?) {
    val path = NSTemporaryDirectory() + name
    val saved = withContext(Dispatchers.Default) { (text as NSString).writeToFile(path, atomically = true, encoding = NSUTF8StringEncoding, error = null) }
    if (!saved) return
    withContext(Dispatchers.Main) {
        val screen = frontScreen() ?: return@withContext
        val sheet = UIActivityViewController(activityItems = listOfNotNull(message, NSURL.fileURLWithPath(path)), applicationActivities = null)
        subject?.let { sheet.setValue(it, forKey = "subject") }
        // On an iPad the window must hang on something.
        sheet.popoverPresentationController?.sourceView = screen.view
        screen.presentViewController(sheet, animated = true, completion = null)
    }
}

actual suspend fun PhoneContext.streetAt(point: GeoPoint): StreetName? = suspendCancellableCoroutine { wait ->
    val maps = CLGeocoder()
    maps.reverseGeocodeLocation(CLLocation(latitude = point.lat, longitude = point.lng), preferredLocale = NSLocale(localeIdentifier = "ru_KG")) { places, _ ->
        val first = places?.firstOrNull() as? CLPlacemark
        if (wait.isActive) wait.resume(first?.let { StreetName(it.thoroughfare, it.subThoroughfare, it.locality) })
    }
    wait.invokeOnCancellation { maps.cancelGeocode() }
}
