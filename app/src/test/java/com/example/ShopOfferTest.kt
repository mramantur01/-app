package com.example

import com.example.data.model.Shop
import com.example.data.model.ShopCart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShopOfferTest {
    private val day = 24L * 3600 * 1000
    private val now = 100 * day
    private fun shop(comeback: Int = 10, every: Int = 10, loyalty: Int = 20) = Shop("s", "Кафе", "Из кафе", "Бишкек", comebackPercent = comeback, loyaltyEvery = every, loyaltyPercent = loyalty)

    @Test fun noOffersMeansNoDiscount() {
        assertNull(ShopCart.offer(shop(0, 0, 0), 1000, 9, now, now))
    }

    @Test fun firstOrderHasNoComebackDiscount() {
        assertNull(ShopCart.offer(shop(), 1000, 0, 0L, now))
    }

    @Test fun comebackAfterThirtyDaysAway() {
        val o = ShopCart.offer(shop(), 1000, 2, now - 31 * day, now)!!
        assertTrue(o.comeback); assertEquals(10, o.percent); assertEquals(100, o.som)
        assertNull(ShopCart.offer(shop(), 1000, 2, now - 29 * day, now))
    }

    @Test fun everyTenthOrderGetsLoyaltyDiscount() {
        val o = ShopCart.offer(shop(), 1000, 9, now - day, now)!!
        assertEquals(20, o.percent); assertEquals(200, o.som)
        assertNull(ShopCart.offer(shop(), 1000, 8, now - day, now))
    }

    @Test fun biggerOfferWinsAndTheyDoNotAdd() {
        val o = ShopCart.offer(shop(), 1000, 9, now - 40 * day, now)!!
        assertEquals(20, o.percent)
    }

    @Test fun emptyCartHasNoDiscount() {
        assertNull(ShopCart.offer(shop(), 0, 9, now - day, now))
    }
}
