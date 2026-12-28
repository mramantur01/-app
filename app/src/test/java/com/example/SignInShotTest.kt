package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.example.data.db.Accounts
import com.example.data.db.Cloud
import com.example.ui.components.SignInDialog
import com.example.ui.theme.KgTaxiTheme
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.time.Duration

/**
 * Draws the sign-in window in each of its forms. Without the Compose test rule: in these tests it never sees
 * a dialog with a text field get quiet, even an empty one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w380dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SignInShotTest {
    private fun draw(mode: String, apple: Boolean = false, dark: Boolean = false, byPhone: Boolean = false) {
        Cloud.accounts = Offline.of(Accounts::class.java) as Accounts
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent { KgTaxiTheme(darkTheme = dark) { SignInDialog(onSignInWithGoogle = {}, onDismiss = {}, startMode = mode, byPhone = byPhone, onSignInWithApple = if (apple) ({}) else null) } }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(600))
        val view = ShadowDialog.getLatestDialog().window!!.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File("build/sign_in_$mode${if (apple) "_apple" else ""}${if (dark) "_dark" else ""}${if (byPhone) "_by_phone" else ""}.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val colours = (0 until 400).map { bitmap.getPixel((it * 37) % bitmap.width, (it * 101) % bitmap.height) }.toSet()
        assertTrue("the window is empty", colours.size > 2)
    }

    @Test fun firstPage() = draw("choice")
    @Test fun firstPageOnIphone() = draw("choice", apple = true)
    @Test fun firstPageOnIphoneAtNight() = draw("choice", apple = true, dark = true)
    @Test fun keepTheTrips() = draw("choice", apple = true, byPhone = true)
    @Test fun keepTheTripsByEmail() = draw("email", byPhone = true)
    @Test fun byEmail() = draw("email")
    @Test fun register() = draw("register")
}
