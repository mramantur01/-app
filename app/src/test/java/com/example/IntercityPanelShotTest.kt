package com.example

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.example.data.model.IntercityOptions
import com.example.i18n.KgStrings
import com.example.ui.KgTaxiUiState
import com.example.ui.components.IntercitySeatPickerPanel
import com.example.ui.theme.KgTaxiTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w400dp-h1500dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IntercityPanelShotTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test
    fun seatsHaveNames() {
        rule.setContent {
            var state by remember { mutableStateOf(KgTaxiUiState(selectedIntercitySeats = setOf(2, 3))) }
            KgTaxiTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
                        IntercitySeatPickerPanel(
                            com.example.i18n.stringsFor(state.language), state, { }, { }, { },
                            { }, { change -> state = state.copy(intercityOptions = change(state.intercityOptions)) }, { }
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.runOnIdle {
            val view = rule.activity.window.decorView
            val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            java.io.File("build/seats.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
