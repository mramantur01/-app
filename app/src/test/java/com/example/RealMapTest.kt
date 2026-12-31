package com.example

import com.example.util.RealMap
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The map on the road does not turn into a drawing when the signal is lost. */
class RealMapTest {
    @Test fun realMapStaysWhenTheConnectionDrops() {
        val map = RealMap()
        assertFalse(map.missing(offline = false))
        assertFalse(map.missing(offline = true))
        assertFalse(map.missing(offline = true))
    }

    @Test fun appOpenedWithoutInternetShowsTheDrawingUntilItIsBack() {
        val map = RealMap()
        assertTrue(map.missing(offline = true))
        assertFalse(map.missing(offline = false))
        assertFalse(map.missing(offline = true))
    }
}
