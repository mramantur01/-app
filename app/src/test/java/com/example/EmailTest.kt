package com.example

import android.util.Patterns
import com.example.util.looksLikeEmail
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The shared check of an e-mail must say the same as Android's own. */
@RunWith(RobolectricTestRunner::class)
class EmailTest {
    @Test
    fun saysTheSameAsAndroid() {
        val some = listOf(
            "name@mail.com", "a.b+c_d%e-f@x-y.co.uk", "name@mail", "name@@mail.com", "@mail.com", "name@.com", "name@-mail.com",
            "name mail@mail.com", "имя@почта.рф", "name@mail.c", "name@mail.com.", "", " ", "name@mail.com ", "n@m.kg", "a@b.c.d.e.f", "1@2.3"
        )
        for (mail in some) assertEquals(mail, Patterns.EMAIL_ADDRESS.matcher(mail).matches(), looksLikeEmail(mail))
    }
}
