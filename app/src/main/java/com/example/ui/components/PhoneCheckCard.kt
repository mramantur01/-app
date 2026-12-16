package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.i18n.t

/** One thing the phone must allow so that orders reach the driver. */
internal class PhoneCheck(val title: String, val problem: String, val ok: Boolean, val fix: Intent)

private fun phoneChecks(context: Context): List<PhoneCheck> {
    val app = Uri.parse("package:${context.packageName}")
    val appSettings = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)
    val location = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    val gpsOn = location != null && (location.isProviderEnabled(LocationManager.GPS_PROVIDER) || location.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
    val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    val online = connectivity?.activeNetwork?.let { connectivity.getNetworkCapabilities(it) }
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    return listOf(
        PhoneCheck(
            t("Уведомления", "Билдирмелер"),
            t("Выключены: вы не услышите новый заказ.", "Өчүк: жаңы буйрутманы укпай каласыз."),
            NotificationManagerCompat.from(context).areNotificationsEnabled(),
            if (android.os.Build.VERSION.SDK_INT >= 26) Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            else appSettings
        ),
        PhoneCheck(
            t("Доступ к местоположению", "Жайгашкан жерге уруксат"),
            t("Нет точного доступа: заказы рядом не найдутся.", "Так уруксат жок: жакынкы буйрутмалар табылбайт."),
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED,
            appSettings
        ),
        PhoneCheck(
            "GPS",
            t("Выключен на телефоне.", "Телефондо өчүк."),
            gpsOn,
            Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        ),
        PhoneCheck(
            t("Работа без ограничений батареи", "Батареянын чектөөсүз иштөө"),
            t("Телефон может закрыть приложение, пока вы ждёте заказ.", "Буйрутма күтүп жатканда телефон колдонмону жаап салышы мүмкүн."),
            isUnrestricted(context),
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        ),
        PhoneCheck(
            t("Интернет", "Интернет"),
            t("Нет связи: включите мобильные данные или Wi-Fi.", "Байланыш жок: мобилдик интернетти же Wi-Fi күйгүзүңүз."),
            online,
            Intent(Settings.ACTION_WIRELESS_SETTINGS)
        )
    )
}

/** The phone checks, run again every time the driver comes back from the phone settings. */
@Composable
internal fun rememberPhoneChecks(): List<PhoneCheck> {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var checks by remember { mutableStateOf(phoneChecks(context)) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) checks = phoneChecks(context)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return checks
}
