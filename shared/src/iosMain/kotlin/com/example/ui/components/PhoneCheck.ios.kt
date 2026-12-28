package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.data.db.phoneContext
import com.example.i18n.t
import com.example.util.IosNotices
import com.example.util.isOnline
import com.example.util.openAppSettings
import com.example.util.openNotificationSettings
import platform.CoreLocation.CLAccuracyAuthorization
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplicationDidBecomeActiveNotification

@Composable
internal actual fun rememberPhoneChecks(): List<PhoneCheck> {
    val context = phoneContext()
    var looks by remember { mutableIntStateOf(0) }
    // The iPhone answers about notifications a moment later.
    var notices by remember { mutableStateOf(true) }
    DisposableEffect(Unit) {
        val center = NSNotificationCenter.defaultCenter
        val watch = center.addObserverForName(UIApplicationDidBecomeActiveNotification, `object` = null, queue = NSOperationQueue.mainQueue) { looks++ }
        onDispose { center.removeObserver(watch) }
    }
    LaunchedEffect(looks) { notices = IosNotices.allowed() }
    return remember(looks, notices) {
        val place = CLLocationManager()
        val allowed = place.authorizationStatus.let { it == kCLAuthorizationStatusAuthorizedWhenInUse || it == kCLAuthorizationStatusAuthorizedAlways }
        listOf(
            PhoneCheck(
                t("Уведомления", "Билдирмелер"),
                t("Выключены: вы не услышите новый заказ.", "Өчүк: жаңы буйрутманы укпай каласыз."),
                notices
            ) { context.openNotificationSettings() },
            PhoneCheck(
                t("Доступ к местоположению", "Жайгашкан жерге уруксат"),
                t("Нет точного доступа: заказы рядом не найдутся.", "Так уруксат жок: жакынкы буйрутмалар табылбайт."),
                allowed && place.accuracyAuthorization == CLAccuracyAuthorization.CLAccuracyAuthorizationFullAccuracy
            ) { context.openAppSettings() },
            PhoneCheck(
                t("Интернет", "Интернет"),
                t("Нет связи: включите мобильные данные или Wi-Fi.", "Байланыш жок: мобилдик интернетти же Wi-Fi күйгүзүңүз."),
                context.isOnline()
            ) { context.openAppSettings() }
        )
    }
}
