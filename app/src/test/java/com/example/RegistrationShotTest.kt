package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import org.junit.Assert.assertTrue
import com.example.ui.components.PhotoFrame
import com.example.ui.components.FrameOverlay
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performClick
import com.example.data.db.Accounts
import com.example.data.db.Cloud
import com.example.data.db.Db
import com.example.data.firebase.RegPhoto
import com.example.ui.screens.RegistrationScreen
import com.example.ui.theme.KgTaxiTheme
import com.example.util.RegistrationDraft
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

internal object Offline : java.lang.reflect.InvocationHandler {
    override fun invoke(proxy: Any, m: java.lang.reflect.Method, args: Array<out Any?>?): Any? = when {
        m.returnType.isInterface && m.returnType.name.startsWith("com.example.data.db.") -> of(m.returnType)
        m.name == "getUid" || m.name == "getEmail" || m.name == "errorOf" || m.name == "problemOf" -> null
        m.name == "isAnonymous" -> false
        m.name == "report" -> Unit
        // Somebody who watches the database just hears nothing.
        m.name == "snapshots" -> kotlinx.coroutines.flow.emptyFlow<Any>()
        m.name == "toString" -> "offline"
        else -> throw IllegalStateException("no internet in tests: ${m.name}")
    }

    fun of(c: Class<*>): Any = java.lang.reflect.Proxy.newProxyInstance(c.classLoader, arrayOf(c), this)
}

/** Registration cannot be opened on a phone where a driver is already signed in, so it is drawn here. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w380dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RegistrationShotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    // No Firebase in tests: nobody is signed in and every question to the database fails, as without the internet.
    @Before fun noFirebase() {
        Cloud.accounts = Offline.of(Accounts::class.java) as Accounts
        Cloud.database = { Offline.of(Db::class.java) as Db }
        RegistrationDraft.account = { "test" }
    }

    /** The picture itself is given back: the tests of both apps write the same file at the same time, so it is not read again. */
    private fun shot(name: String): Bitmap = rule.runOnIdle {
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File("build/$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap
    }

    private val told = mutableListOf<Pair<String, String>>()

    private fun open(asDriver: Boolean, night: Boolean = false) = rule.setContent {
        KgTaxiTheme(darkTheme = night) {
            RegistrationScreen(
                registration = null, startAsDriver = asDriver, sending = false, defaultName = "Айбек", defaultPhone = "0555123456",
                defaultCity = "Бишкек", onRegisterPassenger = { name, phone -> told += name to phone }, onRegisterDriver = { _, _ -> }, onClose = {}
            )
        }
    }

    private fun count(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().size

    /** A passenger gives a name and a number and nothing else: no passport, no photos, no "Кто вы?". */
    @Test fun firstPage() {
        open(asDriver = false)
        rule.onNodeWithTag("registration_screen").assertIsDisplayed()
        rule.waitForIdle(); shot("registration_first")
        assertEquals("no passport number is asked at the start", 0, count("reg_passport"))
        if (com.example.util.AppKind.isDriver) {
            rule.onNodeWithTag("reg_choice_driver").assertIsDisplayed()
            rule.onNodeWithTag("reg_choice_courier").assertIsDisplayed()
            return
        }
        assertEquals(0, count("reg_choice_driver"))
        assertEquals("no photos either", 0, rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("a photo") { n ->
            n.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.TestTag) { null }?.startsWith("reg_photo") == true
        }).fetchSemanticsNodes().size)
        rule.onNodeWithTag("reg_phone").performTextClearance()
        rule.onNodeWithTag("reg_continue").assertIsNotEnabled()
        rule.onNodeWithTag("reg_phone").performTextInput("0700123456")
        rule.onNodeWithTag("reg_continue").assertIsEnabled().performClick()
        rule.waitForIdle()
        assertEquals(listOf("Айбек" to "+996700123456"), told)
    }

    /** The page is light at night too: what is typed must be dark on it, not white on white. */
    @Test fun readableAtNight() {
        if (com.example.util.AppKind.isDriver) return
        open(asDriver = false, night = true)
        rule.waitForIdle()
        val picture = shot("registration_night")
        for (tag in listOf("reg_full_name", "reg_phone")) {
            val field = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            // Inside the frame: only the letters.
            val dark = (field.top.toInt() + 40 until field.bottom.toInt() - 12).sumOf { y ->
                (field.left.toInt() + 12 until field.right.toInt() - 12).count { x -> picture.getPixel(x, y).let { android.graphics.Color.red(it) + android.graphics.Color.green(it) + android.graphics.Color.blue(it) } < 300 }
            }
            assertTrue("$tag cannot be read at night: $dark dark points", dark > 150)
        }
    }

    /** SMS is not connected: the driver's phone is written down, no code is waited for. */
    @Test fun aDriverGoesOnWithoutACode() {
        if (!com.example.util.AppKind.isDriver) return
        open(asDriver = true)
        rule.onNodeWithTag("reg_choice_driver").performClick()
        rule.waitForIdle(); shot("registration_phone")
        assertEquals(0, count("reg_send_code"))
        rule.onNodeWithTag("reg_continue").assertIsEnabled()
    }

    /** A driver who left half way comes back to the same step, with the photos whose files are still on the phone. */
    @Test fun unfinishedApplicationComesBack() {
        val file = File(rule.activity.cacheDir, "licence.jpg")
        file.outputStream().use { Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF4488CC.toInt()) }.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        RegistrationDraft.save(
            rule.activity,
            mapOf(
                "step" to "DRIVER_ID", "phoneDone" to "true", "role" to "driver", "fullName" to "Айбек",
                "photo_${RegPhoto.LICENSE.id}" to Uri.fromFile(file).toString(),
                "photo_${RegPhoto.PASSPORT.id}" to Uri.fromFile(File(rule.activity.cacheDir, "gone.jpg")).toString()
            )
        )
        open(asDriver = true)
        rule.waitForIdle()
        assertEquals(1, rule.onAllNodesWithTag("reg_photo_delete_${RegPhoto.LICENSE.id}").fetchSemanticsNodes().size)
        assertEquals("a photo whose file is gone is not offered", 0, rule.onAllNodesWithTag("reg_photo_delete_${RegPhoto.PASSPORT.id}").fetchSemanticsNodes().size)
        Thread.sleep(500); rule.waitForIdle(); shot("registration_photos")
        rule.onNodeWithTag("reg_photo_delete_${RegPhoto.LICENSE.id}").performClick()
        rule.waitForIdle()
        assertEquals(0, rule.onAllNodesWithTag("reg_photo_delete_${RegPhoto.LICENSE.id}").fetchSemanticsNodes().size)
    }

    /** A document often lies on white paper: the white outline must be seen there too. */
    @Test fun outlineIsSeenOnWhitePaper() {
        rule.setContent { Box(Modifier.fillMaxSize().background(Color.White)) { FrameOverlay(PhotoFrame.CARD) } }
        rule.waitForIdle()
        val picture = shot("outline_on_white")
        val dark = (0 until picture.height).count { y -> android.graphics.Color.red(picture.getPixel(picture.width / 2, y)) < 200 }
        assertTrue("the outline is lost on white", dark in 2..80)
    }
}
