package com.example

import com.example.data.firebase.orderCity
import org.junit.Assert.assertEquals
import org.junit.Test

class OrderCityTest {
    @Test
    fun pickupDecidesTheTown() {
        assertEquals("Бишкек", orderCity(42.8746, 74.5698, "Кант"))
        assertEquals("Ош", orderCity(40.5283, 72.7985, "Бишкек"))
        // A point outside the country keeps what the orderer had.
        assertEquals("Кант", orderCity(55.75, 37.61, "Кант"))
    }
}
