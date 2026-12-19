package com.example

import com.example.data.firebase.SharedRide
import com.example.ui.screens.PreorderChange
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreorderChangeTest {
    private val at = System.currentTimeMillis() + 3 * 60 * 60_000L
    private fun order(time: Long = at) = SharedRide(
        id = "1", passengerId = "p", passengerName = "P", status = "SEARCHING", driverId = null, driverName = null,
        driverCar = null, driverPlate = null, driverPayPhone = null, serviceType = "INTERCITY", city = "Бишкек",
        pickupAddress = "a", dropoffAddress = "Ош", pickupLat = 0.0, pickupLng = 0.0, dropoffLat = 0.0, dropoffLng = 0.0,
        priceSom = 1000, comment = null, driverLat = null, driverLng = null, scheduledAtMillis = time, seats = 1
    )

    @Test fun higherPriceStaysInTheSameOrder() {
        assertTrue(PreorderChange(1200, at, 1).onlyRaises(order()))
        assertTrue(PreorderChange(2000, at, 1).onlyRaises(order()))
    }

    @Test fun everythingElseNeedsANewOrder() {
        assertFalse(PreorderChange(900, at, 1).onlyRaises(order()))
        assertFalse(PreorderChange(2100, at, 1).onlyRaises(order()))
        assertFalse(PreorderChange(1200, at + 60_000, 1).onlyRaises(order()))
        assertFalse(PreorderChange(1200, at, 2).onlyRaises(order()))
        val old = System.currentTimeMillis() - 2 * 60 * 60_000L
        assertFalse(PreorderChange(1200, old, 1).onlyRaises(order(old)))
    }
}
