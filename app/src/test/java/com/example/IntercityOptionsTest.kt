package com.example

import com.example.data.model.IntercityOptions
import com.example.data.model.IntercityRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IntercityOptionsTest {
    private val route = IntercityRoute("r", "Бишкек", "Ош", 670.0, 620, 2000, 400)

    @Test fun recommendedCountsFrontSeatExtra() {
        val o = IntercityOptions()
        assertEquals(2000, o.total(route, setOf(2)))
        assertEquals(2000 + 2400, o.total(route, setOf(1, 2)))
    }

    @Test fun wholeCabinIsEverySeat() {
        val car4 = IntercityOptions(car7 = false, wholeCabin = true)
        assertEquals(4, car4.allSeats().size)
        assertEquals(4 * 2000 + 400, car4.total(route, car4.allSeats()))
        assertEquals(7, IntercityOptions().allSeats().size)
    }

    @Test fun ownPriceStaysInsideTheFairRange() {
        val seats = IntercityOptions(ownPriceSom = 100)
        assertEquals(1500, seats.total(route, setOf(2)))
        assertEquals(20000 * 2, IntercityOptions(ownPriceSom = 90000).total(route, setOf(2, 3)))
        assertEquals(1900, IntercityOptions(ownPriceSom = 1900).total(route, setOf(2)))
        val whole = IntercityOptions(car7 = false, wholeCabin = true, ownPriceSom = 7000)
        assertEquals(7000, whole.total(route, whole.allSeats()))
    }

    @Test fun notesTellTheDriver() {
        val n = IntercityOptions(luggage = 2, pet = true).notes(2)
        assertTrue("мест: 2" in n[0]); assertTrue("багаж: 2" in n); assertTrue("с животным" in n)
    }
}
