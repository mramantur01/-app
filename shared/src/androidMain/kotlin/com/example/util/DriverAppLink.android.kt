package com.example.util

import com.example.data.db.PhoneContext
import android.content.Intent
import android.net.Uri

private const val DRIVER_PACKAGE = "com.kgtaxi.driver"

actual fun AppKind.isDriverInstalled(context: PhoneContext): Boolean =
    context.packageManager.getLaunchIntentForPackage(DRIVER_PACKAGE) != null

/** Opens the driver app, or its download page if it is not installed. */
actual fun AppKind.openDriverApp(context: PhoneContext) {
    val installed = context.packageManager.getLaunchIntentForPackage(DRIVER_PACKAGE)
    val intent = installed ?: Intent(Intent.ACTION_VIEW, Uri.parse(AppKind.DRIVER_PAGE_URL))
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
