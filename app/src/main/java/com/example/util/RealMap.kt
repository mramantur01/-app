package com.example.util

/**
 * Which map to show without a connection. A real map that was on the screen stays: the streets around are already loaded,
 * and a driver must not lose them on a road with a poor signal. The simple drawing is only for an app opened without internet.
 */
class RealMap {
    private var seen = false

    /** True: show the drawing instead of the real map. */
    fun missing(offline: Boolean): Boolean {
        if (!offline) seen = true
        return offline && !seen
    }

    companion object { val shown = RealMap() }
}
