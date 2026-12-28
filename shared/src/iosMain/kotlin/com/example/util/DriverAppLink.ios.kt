package com.example.util

import com.example.data.db.PhoneContext
import platform.Foundation.NSURL
import platform.UIKit.UIApplication

/** KG Driver answers to this link (its Info.plist). */
private const val DRIVER_APP = "kgdriver://open"

actual fun AppKind.isDriverInstalled(context: PhoneContext): Boolean =
    NSURL.URLWithString(DRIVER_APP)?.let { UIApplication.sharedApplication.canOpenURL(it) } == true

actual fun AppKind.openDriverApp(context: PhoneContext) {
    context.openLink(if (isDriverInstalled(context)) DRIVER_APP else AppKind.DRIVER_PAGE_URL)
}
