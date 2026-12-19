package com.example.util

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import com.google.firebase.crashlytics.FirebaseCrashlytics

/**
 * After the system said "not responding", the next start sends the phone's own stack trace of that hang
 * to Crashlytics (only code lines, no personal data), so the exact slow place can be found and fixed.
 */
object AnrReport {
    fun sendLastIfAny(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        Thread {
            runCatching {
                val prefs = context.getSharedPreferences("anr_report", Context.MODE_PRIVATE)
                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                val anr = am.getHistoricalProcessExitReasons(context.packageName, 0, 5)
                    .firstOrNull { it.reason == ApplicationExitInfo.REASON_ANR && it.timestamp > prefs.getLong("last", 0L) }
                    ?: return@runCatching
                prefs.edit().putLong("last", anr.timestamp).apply()
                val trace = anr.traceInputStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                // The part that matters: the main thread.
                val main = trace.substringAfter("\"main\"", trace).take(6000)
                val c = FirebaseCrashlytics.getInstance()
                c.setCustomKey("anr_description", anr.description.orEmpty().take(200))
                c.recordException(RuntimeException("ANR main thread: $main"))
            }
        }.start()
    }
}
