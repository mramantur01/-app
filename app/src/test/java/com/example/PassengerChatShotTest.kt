package com.example

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.example.data.model.DriverChatMessage
import com.example.ui.components.DriverChatOverlay
import com.example.ui.theme.KgTaxiTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w380dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PassengerChatShotTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test fun chat() {
        val msgs = listOf(
            DriverChatMessage(id = "1", fromPassenger = true, originalText = "Hello, where are you?"),
            DriverChatMessage(id = "2", fromPassenger = false, originalText = "Выезжаю к вам"),
            DriverChatMessage(id = "3", fromPassenger = true, originalText = "OK, I am at the main gate"),
            DriverChatMessage(id = "4", fromPassenger = false, originalText = "Буду через 5 минут")
        )
        val canned = mapOf(
            "Hello, where are you?" to "Здравствуйте, где вы?", "Выезжаю к вам" to "I'm on my way to you",
            "OK, I am at the main gate" to "Хорошо, я у главных ворот", "Буду через 5 минут" to "I'll be there in 5 minutes"
        )
        rule.setContent {
            KgTaxiThemeWrap {
                DriverChatOverlay(
                    driverName = "Азамат", driverCar = "Toyota Camry 01KG123ABC", messages = msgs, translateTargetLang = "RU", isTranslating = false,
                    onSelectTranslateLang = {}, onTranslateAll = {}, onSendMessage = {}, onDismiss = {},
                    translate = { text, _ -> canned[text] }
                )
            }
        }
        rule.waitForIdle()
        rule.runOnIdle {
            val view = rule.activity.window.decorView
            val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            java.io.File("build/passenger_chat.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @androidx.compose.runtime.Composable
    private fun KgTaxiThemeWrap(content: @androidx.compose.runtime.Composable () -> Unit) = KgTaxiTheme { Surface(Modifier.fillMaxSize()) { content() } }
}
