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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.i18n.t

/** One thing the phone must allow so that orders reach the driver. */
private class PhoneCheck(val title: String, val problem: String, val ok: Boolean, val fix: Intent)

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

/** "Проверка телефона" in the driver profile: what is switched off and a button to the right settings. */
@Composable
fun PhoneCheckCard() {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Checked again every time the driver comes back from the phone settings.
    var checks by remember { mutableStateOf(phoneChecks(context)) }
    var open by remember { mutableStateOf(false) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) checks = phoneChecks(context)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val problems = checks.count { !it.ok }
    val warn = Color(0xFFC62828)
    val good = Color(0xFF05944F)
    // Dark green like the other cards of the profile.
    val dark = LocalDarkCards.current
    val cardWarn = if (dark) Color(0xFFFFB4AB) else warn
    val cardGood = if (dark) Color(0xFF9FE1CB) else good

    Surface(
        onClick = { checks = phoneChecks(context); open = true },
        shape = RoundedCornerShape(18.dp),
        color = if (dark) DriverGreenDark else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (dark) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().testTag("phone_check_card")
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = if (dark) Color.White else MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t("Проверка телефона", "Телефонду текшерүү"), fontWeight = FontWeight.Bold)
                Text(
                    if (problems == 0) t("Всё включено", "Баары күйүк") else t("Нужно исправить: $problems", "Оңдоо керек: $problems"),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (problems == 0) cardGood else cardWarn
                )
            }
            Icon(if (problems == 0) Icons.Default.CheckCircle else Icons.Default.Warning, contentDescription = null, tint = if (problems == 0) cardGood else cardWarn)
        }
    }

    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(t("Проверка телефона", "Телефонду текшерүү")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).testTag("phone_check_list"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                checks.forEach { check ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (check.ok) Icons.Default.CheckCircle else Icons.Default.Warning, contentDescription = null, tint = if (check.ok) good else warn)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(check.title, fontWeight = FontWeight.SemiBold)
                            if (!check.ok) Text(check.problem, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (!check.ok) TextButton(onClick = { runCatching { context.startActivity(check.fix) } }) { Text(t("Исправить", "Оңдоо")) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text(t("Закрыть", "Жабуу")) } }
    )
}
