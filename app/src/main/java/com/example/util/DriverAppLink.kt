package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri

private const val DRIVER_PACKAGE = "com.kgtaxi.driver"

fun AppKind.isDriverInstalled(context: Context): Boolean =
    context.packageManager.getLaunchIntentForPackage(DRIVER_PACKAGE) != null

/** Opens the driver app, or its download page if it is not installed. */
fun AppKind.openDriverApp(context: Context) {
    val installed = context.packageManager.getLaunchIntentForPackage(DRIVER_PACKAGE)
    val intent = installed ?: Intent(Intent.ACTION_VIEW, Uri.parse(AppKind.DRIVER_PAGE_URL))
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
