package com.example.util

import android.provider.Settings
import android.content.ClipboardManager
import android.content.ClipData
import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.example.data.db.PhoneContext
import com.example.data.model.GeoPoint
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.tasks.await
import java.util.Calendar

private tailrec fun Context.screen(): Activity? = this as? Activity ?: (this as? ContextWrapper)?.baseContext?.screen()

/** Opens another app; false when there is none for it. */
private fun Context.open(intent: Intent): Boolean = try {
    // Only a screen may open another one next to itself; anything else needs a task of its own.
    startActivity(if (screen() == null) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) else intent)
    true
} catch (e: Exception) {
    logProblem("PhoneActions", "no app for ${intent.action}: ${e.message}")
    false
}

actual fun PhoneContext.dial(number: String): Boolean = open(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))

actual fun PhoneContext.writeSms(phones: List<String>, text: String): Boolean =
    open(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + phones.joinToString(";"))).putExtra("sms_body", text))

actual fun PhoneContext.shareText(text: String, title: String?, subject: String?) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    if (subject != null) send.putExtra(Intent.EXTRA_SUBJECT, subject)
    open(Intent.createChooser(send, title))
}

actual fun PhoneContext.openAppSettings() {
    open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
}

actual fun PhoneContext.openLink(url: String): Boolean = open(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

actual fun PhoneContext.showOnMap(lat: Double, lng: Double): Boolean = openLink("geo:$lat,$lng?q=$lat,$lng")

actual fun PhoneContext.openNavigator(to: GeoPoint, label: String, provider: String) {
    fun openIfThere(link: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return intent.resolveActivity(packageManager) != null && open(intent)
    }
    val app = when (provider.uppercase()) {
        "2GIS" -> "dgis://2gis.ru/routeSearch/rsType/car/to/${to.lng},${to.lat}"
        "YANDEX" -> "yandexnavi://build_route_on_map?lat_to=${to.lat}&lon_to=${to.lng}"
        else -> "google.navigation:q=${to.lat},${to.lng}"
    }
    if (openIfThere(app) || openIfThere("geo:${to.lat},${to.lng}?q=${to.lat},${to.lng}(${Uri.encode(label)})")) return
    openLink("https://www.google.com/maps/dir/?api=1&destination=${to.lat},${to.lng}&travelmode=driving")
}

actual fun PhoneContext.say(text: String, long: Boolean) =
    Toast.makeText(this, text, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()

actual fun PhoneContext.pickDate(at: Long, min: Long?, max: Long?, onPicked: (Long) -> Unit) {
    val c = Calendar.getInstance().apply { timeInMillis = at }
    DatePickerDialog(this, { _, y, m, d -> c.set(y, m, d); onPicked(c.timeInMillis) }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))
        .apply { min?.let { datePicker.minDate = it }; max?.let { datePicker.maxDate = it } }
        .show()
}

actual fun PhoneContext.pickTime(at: Long, onPicked: (Long) -> Unit) {
    val c = Calendar.getInstance().apply { timeInMillis = at }
    TimePickerDialog(this, { _, h, min ->
        c.set(Calendar.HOUR_OF_DAY, h)
        c.set(Calendar.MINUTE, min)
        onPicked(c.timeInMillis)
    }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true).show()
}

@SuppressLint("MissingPermission")
actual suspend fun PhoneContext.whereAmI(): GeoPoint? {
    fun allowed(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED
    if (!allowed(Manifest.permission.ACCESS_FINE_LOCATION) && !allowed(Manifest.permission.ACCESS_COARSE_LOCATION)) return null
    return try {
        val fused = LocationServices.getFusedLocationProviderClient(this)
        val loc = fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token).await() ?: fused.lastLocation.await()
        loc?.let { GeoPoint(it.latitude, it.longitude) }
    } catch (_: Exception) {
        null
    }
}

@SuppressLint("MissingPermission")
actual fun PhoneContext.lastKnownPlace(): GeoPoint? = runCatching {
    val manager = getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
    manager.getProviders(true).mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
        .filter { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < 600_000_000_000L }
        .maxByOrNull { it.elapsedRealtimeNanos }
        ?.let { GeoPoint(it.latitude, it.longitude) }
}.getOrNull()

actual fun upTimeMillis(): Long = SystemClock.elapsedRealtime()

actual fun PhoneContext.copyText(text: String) {
    (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("code", text))
}

actual fun PhoneContext.openNotificationSettings() {
    open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
}
