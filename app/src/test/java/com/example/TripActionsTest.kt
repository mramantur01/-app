package com.example

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.example.ui.screens.DriverTripActions
import com.example.ui.theme.KgTurquoiseDark
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w400dp-h330dp-night-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TripActionsTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test
    fun everyButtonOfATripWorks() {
        val pressed = mutableListOf<String>()
        rule.setContent {
            com.example.ui.components.DriverPageTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Surface(Modifier.padding(16.dp), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceVariant) {
                        Column(Modifier.padding(14.dp)) {
                            Text("Бишкек → Массы", style = MaterialTheme.typography.titleMedium)
                            Text("пт, 25 декабря 08:00 • свободно 3 из 4")
                            Text("1800 сом за место", color = KgTurquoiseDark)
                            DriverTripActions(true, { pressed += "edit" }, { pressed += "share" }, { pressed += "repeat" }, { pressed += "back" }, { pressed += "cancel" })
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.runOnIdle {
            val view = rule.activity.window.decorView
            val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            java.io.File("build/card.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        listOf("driver_edit_trip", "driver_share_trip", "driver_repeat_trip", "driver_return_trip", "driver_cancel_trip").forEach { rule.onNodeWithTag(it).performClick() }
        assertEquals(listOf("edit", "share", "repeat", "back", "cancel"), pressed)
    }
}
