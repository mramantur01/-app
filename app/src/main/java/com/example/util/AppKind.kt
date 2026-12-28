package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.BuildConfig

/** Which of the two apps this build is: "KG Taxi" for passengers or "KG Taxi Водитель". */
object AppKind {
    val isDriver: Boolean = BuildConfig.DRIVER_APP
    /** The app's name as people see it on the phone. */
    val title: String get() = if (isDriver) "KG Driver" else "KG Taxi"

    private const val DRIVER_PACKAGE = "com.kgtaxi.driver"
    private const val DRIVER_PAGE = "https://mramantur-site.vercel.app/download.html?app=driver"

    const val DRIVER_PAGE_URL = DRIVER_PAGE

    fun isDriverInstalled(context: Context): Boolean =
        context.packageManager.getLaunchIntentForPackage(DRIVER_PACKAGE) != null

    /** Opens the driver app, or its download page if it is not installed. */
    fun openDriverApp(context: Context) {
        val installed = context.packageManager.getLaunchIntentForPackage(DRIVER_PACKAGE)
        val intent = installed ?: Intent(Intent.ACTION_VIEW, Uri.parse(DRIVER_PAGE))
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
