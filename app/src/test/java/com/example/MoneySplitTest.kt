package com.example

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.example.ui.components.DriverGreenDark
import com.example.ui.components.MoneySplit
import com.example.ui.theme.KgTaxiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The driver sees all three numbers after a trip and on the money page, and none of them is cut. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w320dp-h640dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MoneySplitTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun show(gross: Int, net: Int, trips: Int, dark: Boolean = false, name: String? = null) {
        rule.setContent {
            KgTaxiTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        MoneySplit(gross, net, onGreen = false)
                        MoneySplit(gross, net, onGreen = true, trips = trips, modifier = Modifier.background(DriverGreenDark).padding(12.dp))
                    }
                }
            }
        }
        rule.waitForIdle()
        if (name != null) rule.runOnIdle {
            val view = rule.activity.window.decorView
            val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            java.io.File("build/$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun layouts(): List<TextLayoutResult> =
        rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes().flatMap { node ->
            mutableListOf<TextLayoutResult>().also { node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }
        }

    @Test fun theThreeNumbersOfATrip() {
        show(180, 155, 1, name = "money_light")
        listOf("180", "−25", "155", "180 сом", "−25 сом", "155 сом", "Всего", "Всего, 1 поездка").forEach { rule.onNodeWithText(it, useUnmergedTree = true).assertIsDisplayed() }
    }

    @Test fun inTheDark() = show(180, 155, 1, dark = true, name = "money_dark")

    @Test fun aMonthOfWorkIsNotCut() {
        show(1_234_500, 1_061_670, 1257, name = "money_long")
        val all = layouts()
        assertEquals(12, all.size)
        all.forEach { assertFalse("cut: ${it.layoutInput.text}", it.didOverflowWidth) }
        val sums = all.filter { it.layoutInput.text.text.endsWith("сом") }.map { it.layoutInput.style.fontSize }
        assertEquals("one size for the three sums", 1, sums.toSet().size)
    }

    @Test fun withoutCommissionThereIsNoMinus() {
        show(200, 200, 0)
        rule.onNodeWithText("0 сом", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("Всего, 0 поездок", useUnmergedTree = true).assertIsDisplayed()
    }
}
