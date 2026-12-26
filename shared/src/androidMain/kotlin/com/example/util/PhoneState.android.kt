package com.example.util

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.location.Geocoder
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.content.FileProvider
import com.example.data.db.PhoneContext
import com.example.data.model.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume

actual fun PhoneContext.isOnline(): Boolean {
    val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
    val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

actual fun PhoneContext.watchOnline(onChange: (Boolean) -> Unit): () -> Unit {
    val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return {}
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = onChange(true)
        override fun onLost(network: Network) = onChange(false)
    }
    if (runCatching { cm.registerDefaultNetworkCallback(callback) }.isFailure) return {}
    return { runCatching { cm.unregisterNetworkCallback(callback) } }
}

actual fun PhoneContext.isOnScreen(): Boolean {
    val info = ActivityManager.RunningAppProcessInfo()
    ActivityManager.getMyMemoryState(info)
    return info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
}

actual fun PhoneContext.openPage(url: String) {
    runCatching {
        val page = CustomTabsIntent.Builder().setShowTitle(true).build()
        page.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        page.launchUrl(this, Uri.parse(url))
    }
}

actual suspend fun PhoneContext.shareFile(name: String, text: String, title: String, subject: String?, message: String?, email: String?) {
    val file = withContext(Dispatchers.IO) {
        // No room on the phone: the letter still goes, without the file.
        runCatching { File(File(cacheDir, "exports").apply { mkdirs() }, name).apply { writeText(text) } }.getOrNull()
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        if (file != null) {
            putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(this@shareFile, "$packageName.fileprovider", file))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        subject?.let { putExtra(Intent.EXTRA_SUBJECT, it) }
        message?.let { putExtra(Intent.EXTRA_TEXT, it) }
        email?.let { putExtra(Intent.EXTRA_EMAIL, arrayOf(it)) }
    }
    runCatching { startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private val russian = Locale.Builder().setLanguage("ru").setRegion("KG").build()

@Suppress("DEPRECATION")
actual suspend fun PhoneContext.streetAt(point: GeoPoint): StreetName? = suspendCancellableCoroutine { wait ->
    // The phone's answer can hang on bad internet and cannot be stopped: whoever asked may leave without it.
    Dispatchers.IO.asExecutor().execute {
        val found = try {
            val first = if (Geocoder.isPresent()) Geocoder(this, russian).getFromLocation(point.lat, point.lng, 1)?.firstOrNull() else null
            first?.let { StreetName(it.thoroughfare, it.subThoroughfare ?: it.featureName, it.locality) }
        } catch (_: Exception) {
            null
        }
        if (wait.isActive) wait.resume(found)
    }
}
