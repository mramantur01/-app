package com.example

import com.example.ui.components.fuelSom
import org.junit.Assert.assertEquals
import org.junit.Test

class FuelSumTest {
    @Test fun petrolByKilometres() {
        assertEquals(638, fuelSom(100.0, 8.5f, 75))
        assertEquals(0, fuelSom(0.0, 8.5f, 75))
    }
}
