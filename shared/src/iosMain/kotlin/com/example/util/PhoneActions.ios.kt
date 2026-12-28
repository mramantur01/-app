@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.util

import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIPasteboard
import com.example.data.db.PhoneContext
import com.example.data.model.GeoPoint
import com.example.i18n.t
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import platform.CoreGraphics.CGRectMake
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusNotDetermined
import platform.CoreLocation.kCLLocationAccuracyBest
import platform.Foundation.NSCharacterSet
import platform.Foundation.NSError
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.URLQueryAllowedCharacterSet
import platform.Foundation.create
import platform.Foundation.stringByAddingPercentEncodingWithAllowedCharacters
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.timeIntervalSinceNow
import platform.UIKit.NSTextAlignmentCenter
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIAlertAction
import platform.UIKit.UIAlertActionStyleCancel
import platform.UIKit.UIAlertActionStyleDefault
import platform.UIKit.UIAlertController
import platform.UIKit.UIAlertControllerStyleAlert
import platform.UIKit.UIApplication
import platform.UIKit.UIColor
import platform.UIKit.UIDatePicker
import platform.UIKit.UIDatePickerMode
import platform.UIKit.UIDatePickerStyle
import platform.UIKit.UIFont
import platform.UIKit.UILabel
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.popoverPresentationController
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.NSObject
import platform.darwin.dispatch_after
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time
import kotlin.coroutines.resume

private fun keyWindow(): UIWindow? =
    UIApplication.sharedApplication.windows.mapNotNull { it as? UIWindow }.let { all -> all.firstOrNull { it.isKeyWindow() } ?: all.firstOrNull() }

/** The app's window, for the phone's own dialogs that need one. */
internal fun appWindow(): UIWindow = keyWindow() ?: UIWindow()

/** The screen in front: a new window opens over it. */
internal fun frontScreen(): UIViewController? {
    var c = keyWindow()?.rootViewController ?: return null
    while (true) c = c.presentedViewController ?: return c
}

private fun open(link: String): Boolean {
    val app = UIApplication.sharedApplication
    val url = NSURL.URLWithString(link)?.takeIf { app.canOpenURL(it) } ?: return false
    app.openURL(url, options = emptyMap<Any?, Any?>(), completionHandler = null)
    return true
}

@Suppress("CAST_NEVER_SUCCEEDS")
private fun inLink(text: String): String =
    (text as NSString).stringByAddingPercentEncodingWithAllowedCharacters(NSCharacterSet.URLQueryAllowedCharacterSet)?.replace("&", "%26").orEmpty()

actual fun PhoneContext.dial(number: String): Boolean = open("tel:" + number.filter { it.isDigit() || it == '+' })

actual fun PhoneContext.writeSms(phones: List<String>, text: String): Boolean =
    open("sms:/open?addresses=" + phones.joinToString(",") { p -> p.filter { it.isDigit() || it == '+' } } + "&body=" + inLink(text))

actual fun PhoneContext.shareText(text: String, title: String?, subject: String?) {
    val screen = frontScreen() ?: return
    val sheet = UIActivityViewController(activityItems = listOf(text), applicationActivities = null)
    // On an iPad the window must hang on something.
    sheet.popoverPresentationController?.sourceView = screen.view
    screen.presentViewController(sheet, animated = true, completion = null)
}

actual fun PhoneContext.openLink(url: String): Boolean = open(url)

actual fun PhoneContext.showOnMap(lat: Double, lng: Double): Boolean = open("https://maps.apple.com/?ll=$lat,$lng&q=$lat,$lng")

actual fun PhoneContext.openNavigator(to: GeoPoint, label: String, provider: String) {
    val app = when (provider.uppercase()) {
        "2GIS" -> "dgis://2gis.ru/routeSearch/rsType/car/to/${to.lng},${to.lat}"
        "YANDEX" -> "yandexnavi://build_route_on_map?lat_to=${to.lat}&lon_to=${to.lng}"
        else -> "comgooglemaps://?daddr=${to.lat},${to.lng}&directionsmode=driving"
    }
    if (!open(app)) open("https://maps.apple.com/?daddr=${to.lat},${to.lng}&dirflg=d")
}

actual fun PhoneContext.say(text: String, long: Boolean) {
    val window = keyWindow() ?: return
    val (width, height) = window.bounds.useContents { size.width to size.height }
    val label = UILabel().apply {
        this.text = text
        numberOfLines = 0
        textAlignment = NSTextAlignmentCenter
        font = UIFont.systemFontOfSize(15.0)
        textColor = UIColor.whiteColor
        backgroundColor = UIColor.blackColor.colorWithAlphaComponent(0.82)
        layer.cornerRadius = 14.0
        clipsToBounds = true
        userInteractionEnabled = false
    }
    val room = width - 80
    val need = label.sizeThatFits(platform.CoreGraphics.CGSizeMake(room, 400.0)).useContents { this.width to this.height }
    val w = minOf(need.first, room) + 32
    val h = need.second + 22
    label.setFrame(CGRectMake((width - w) / 2, height - h - 110, w, h))
    window.addSubview(label)
    dispatch_after(dispatch_time(DISPATCH_TIME_NOW, if (long) 3_500_000_000L else 2_000_000_000L), dispatch_get_main_queue()) { label.removeFromSuperview() }
}

private fun pick(mode: UIDatePickerMode, at: Long, min: Long?, max: Long?, onPicked: (Long) -> Unit) {
    val screen = frontScreen() ?: return
    val wheel = UIDatePicker().apply {
        datePickerMode = mode
        preferredDatePickerStyle = UIDatePickerStyle.UIDatePickerStyleWheels
        date = dateOf(at)
        min?.let { minimumDate = dateOf(it) }
        max?.let { maximumDate = dateOf(it) }
        setFrame(CGRectMake(0.0, 10.0, 270.0, 200.0))
    }
    // The empty lines make room for the wheel inside the window.
    val box = UIAlertController.alertControllerWithTitle(null, "\n\n\n\n\n\n\n\n\n", UIAlertControllerStyleAlert)
    box.view.addSubview(wheel)
    box.addAction(UIAlertAction.actionWithTitle(t("Отмена", "Жокко чыгаруу"), UIAlertActionStyleCancel, null))
    box.addAction(UIAlertAction.actionWithTitle(t("Готово", "Даяр"), UIAlertActionStyleDefault) { _ ->
        onPicked((wheel.date.timeIntervalSince1970 * 1000).toLong())
    })
    screen.presentViewController(box, animated = true, completion = null)
}

actual fun PhoneContext.pickDate(at: Long, min: Long?, max: Long?, onPicked: (Long) -> Unit) =
    pick(UIDatePickerMode.UIDatePickerModeDate, at, min, max, onPicked)

actual fun PhoneContext.pickTime(at: Long, onPicked: (Long) -> Unit) =
    pick(UIDatePickerMode.UIDatePickerModeTime, at, null, null, onPicked)

/** Gets one answer from the phone's GPS. */
private class OneFix(val done: (CLLocation?) -> Unit) : NSObject(), CLLocationManagerDelegateProtocol {
    override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) = done(didUpdateLocations.lastOrNull() as? CLLocation)
    override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) = done(null)
}

/** Hears the person's answer about the place. The iPhone calls it at once too, before the question. */
private class PlaceAnswer(val done: () -> Unit) : NSObject(), CLLocationManagerDelegateProtocol {
    override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
        if (manager.authorizationStatus != kCLAuthorizationStatusNotDetermined) done()
    }
}

/** Asks once to use the place while the app is open, and waits for the answer; later the iPhone answers by itself. */
internal suspend fun askForPlace() = withContext(Dispatchers.Main) {
    val manager = CLLocationManager()
    if (manager.authorizationStatus != kCLAuthorizationStatusNotDetermined) return@withContext
    var listener: PlaceAnswer? = null
    suspendCancellableCoroutine { wait ->
        // The manager does not hold its listener: keep it here until the answer.
        listener = PlaceAnswer { if (wait.isActive) wait.resume(Unit) }
        manager.delegate = listener
        manager.requestWhenInUseAuthorization()
    }
    manager.delegate = null
    listener = null
}

actual suspend fun PhoneContext.whereAmI(): GeoPoint? = withContext(Dispatchers.Main) {
    IosLine.place()?.let { return@withContext it }
    val manager = CLLocationManager()
    val allowed = manager.authorizationStatus.let { it == kCLAuthorizationStatusAuthorizedWhenInUse || it == kCLAuthorizationStatusAuthorizedAlways }
    if (!allowed) return@withContext null
    var listener: OneFix? = null
    val fix = withTimeoutOrNull(15_000) {
        suspendCancellableCoroutine<CLLocation?> { wait ->
            // The manager does not hold its listener: keep it here until the answer.
            listener = OneFix { if (wait.isActive) wait.resume(it) }
            manager.delegate = listener
            manager.desiredAccuracy = kCLLocationAccuracyBest
            manager.requestLocation()
        }
    } ?: manager.location
    manager.delegate = null
    listener = null
    fix?.coordinate?.useContents { GeoPoint(latitude, longitude) }
}

actual fun PhoneContext.lastKnownPlace(): GeoPoint? =
    CLLocationManager().location?.takeIf { it.timestamp.timeIntervalSinceNow > -600.0 }?.coordinate?.useContents { GeoPoint(latitude, longitude) }

actual fun upTimeMillis(): Long = (NSProcessInfo.processInfo.systemUptime * 1000).toLong()

actual fun PhoneContext.copyText(text: String) { UIPasteboard.generalPasteboard.string = text }

actual fun PhoneContext.openNotificationSettings() { openLink(UIApplicationOpenSettingsURLString) }

actual fun PhoneContext.openAppSettings() { openLink(UIApplicationOpenSettingsURLString) }
