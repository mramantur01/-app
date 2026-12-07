package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier

/** "Позже" lasts until the app's process ends: the question comes back on the next start. */
private var postponed = false

/**
 * Asks a driver to let KG Taxi work without battery limits, so the phone does not close it
 * while they wait for orders. Android only allows asking: the driver confirms in the system window.
 */
@Composable
fun BatteryUnrestrictedPrompt() {
    val context = LocalContext.current
    var visible by remember { mutableStateOf(!postponed && !isUnrestricted(context)) }
    if (!visible) return

    fun close() {
        postponed = true
        visible = false
    }

    AlertDialog(
        onDismissRequest = ::close,
        modifier = Modifier.testTag("battery_prompt"),
        title = { Text("Чтобы не пропускать заказы") },
        text = {
            Text(
                "Телефон может закрыть KG Taxi для экономии батареи, и заказы перестанут приходить. " +
                    "Нажмите «Разрешить» здесь и ещё раз в окне телефона."
            )
        },
        confirmButton = {
            TextButton(onClick = {
                close()
                openBatteryRequest(context)
            }) { Text("Разрешить") }
        },
        dismissButton = { TextButton(onClick = ::close) { Text("Позже") } }
    )
}

private fun isUnrestricted(context: Context): Boolean {
    val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
    return power.isIgnoringBatteryOptimizations(context.packageName)
}

// Allowed for the APK from the website. Google Play reviews this permission separately.
@SuppressLint("BatteryLife")
private fun openBatteryRequest(context: Context) {
    val ask = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
    // Some phones have no such window: open the battery list instead.
    runCatching { context.startActivity(ask) }
        .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } }
}
