package com.example

import com.example.data.firebase.NEAR_SHOWN
import com.example.data.firebase.NearbyCar
import com.example.data.firebase.nearestCars
import org.junit.Assert.assertEquals
import org.junit.Test

class NearestCarsTest {
    private val now = 1_000_000_000L
    private fun car(id: String, lat: Double, busy: Boolean = false, at: Long = now) = NearbyCar(id, lat, 74.6, busy, at)

    @Test
    fun closestFreeCarsOnly() {
        val cars = (1..40).map { car("c$it", 42.87 + it * 0.001) } +
            car("busy", 42.87, busy = true) + car("old", 42.87, at = 0L)
        val shown = nearestCars(cars.shuffled(), 42.87, 74.6, now)
        assertEquals(NEAR_SHOWN, shown.size)
        assertEquals("c1", shown.first().id)
        assertEquals("c$NEAR_SHOWN", shown.last().id)
    }
}
