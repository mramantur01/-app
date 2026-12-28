package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import com.example.ui.components.RespectNote
import com.example.ui.theme.KgTaxiTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File

/** The word about respect after the order button: it shows once for a new order and goes with a tap anywhere or by itself. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w380dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RespectNoteTest {
    @get:Rule val rule = createComposeRule()
    private var trip by mutableStateOf<String?>(null)
    private var searching by mutableStateOf(false)

    private fun open(dark: Boolean = false, courier: Boolean = false) = rule.setContent { KgTaxiTheme(darkTheme = dark) { RespectNote(trip, searching, courier) } }

    private fun ride(id: String?, search: Boolean) { rule.runOnIdle { trip = id; searching = search }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle() }
    private fun shown() = rule.onNodeWithTag("respect_note").assertIsDisplayed()
    private fun gone() = rule.onNodeWithTag("respect_note").assertDoesNotExist()
    private fun tapCorner() { rule.onNodeWithTag("respect_note").performTouchInput { click(Offset(width * 0.1f, height * 0.9f)) }; rule.waitForIdle() }

    private fun picture(name: String) {
        val view = ShadowDialog.getLatestDialog().window!!.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnIdle { view.draw(Canvas(bitmap)) }
        File("build/respect_$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun aTapAnywhereClosesItAndTheRealNumberDoesNotBringItBack() {
        open(); gone()
        ride("pending_1", true); shown(); picture("light")
        tapCorner(); gone()
        ride("real", true); gone()
        ride(null, false); ride("pending_2", true); shown()
    }

    @Test fun itGoesByItselfAfterSevenSeconds() {
        open(); ride("pending_1", true)
        rule.mainClock.advanceTimeBy(5_000); rule.waitForIdle(); shown()
        rule.mainClock.advanceTimeBy(1_500); rule.waitForIdle(); gone()
    }

    @Test fun theDriverWhoTookTheOrderClosesIt() {
        open(dark = true)
        ride("pending_1", true); ride("real", true); shown(); picture("dark")
        ride("real", false); gone()
    }

    @Test fun aRideFoundAgainAfterAStartHasNone() {
        open(courier = true); ride("real", true); gone()
    }
}
