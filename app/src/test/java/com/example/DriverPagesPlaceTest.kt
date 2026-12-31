package com.example

import com.example.data.model.AppRole
import com.example.ui.showsDriverPages
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Who sees the driver's pages. The answer is the same before and after the server has confirmed the driver, so an open tab stays. */
class DriverPagesPlaceTest {
    @Test
    fun aSignedInDriverSeesThemBeforeAndAfterTheServerAnswers() {
        assertTrue(showsDriverPages(AppRole.PASSENGER, driverApp = true, signedIn = true, guest = false))
        assertTrue(showsDriverPages(AppRole.DRIVER, driverApp = true, signedIn = true, guest = false))
    }

    @Test
    fun nobodyElseSeesThem() {
        assertFalse(showsDriverPages(AppRole.PASSENGER, driverApp = true, signedIn = false, guest = false))
        assertFalse(showsDriverPages(AppRole.PASSENGER, driverApp = true, signedIn = true, guest = true))
        assertFalse(showsDriverPages(AppRole.PASSENGER, driverApp = false, signedIn = true, guest = false))
        assertFalse(showsDriverPages(AppRole.DISPATCHER, driverApp = true, signedIn = true, guest = false))
    }
}
