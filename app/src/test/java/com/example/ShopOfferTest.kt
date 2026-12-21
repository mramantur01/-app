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

class ShopExtrasTest {
    private val day = 24L * 3600 * 1000
    private val now = 100 * day
    private val menu = listOf(com.example.data.model.MenuItem("Лагман", 200), com.example.data.model.MenuItem("Чай", 50), com.example.data.model.MenuItem("Самса", 60))
    private fun shop(
        promos: List<com.example.data.model.Promo> = emptyList(),
        combos: List<com.example.data.model.Combo> = emptyList(),
        from: String = "", to: String = "", paused: Long = 0
    ) = Shop("s", "Кафе", "Из кафе", "Бишкек", menu = menu, promos = promos, combos = combos, openFrom = from, openTo = to, weekendFrom = from, weekendTo = to, pausedUntilMs = paused)

    @Test fun promoCodeGivesDiscountUntilItEnds() {
        val s = shop(promos = listOf(com.example.data.model.Promo("LAGMAN10", 10, now + day)))
        val o = ShopCart.best(s, mapOf(0 to 2), 0, 0L, now, "lagman10")!!
        assertEquals(ShopCart.Kind.PROMO, o.kind); assertEquals(40, o.som)
        assertNull(ShopCart.best(s, mapOf(0 to 2), 0, 0L, now + 2 * day, "LAGMAN10"))
        assertNull(ShopCart.best(s, mapOf(0 to 2), 0, 0L, now, "WRONG"))
    }

    @Test fun comboNeedsEveryDishAndTheBiggerOfferWins() {
        val s = shop(combos = listOf(com.example.data.model.Combo(listOf("Лагман", "Чай"), 20)), promos = listOf(com.example.data.model.Promo("A5", 5, 0)))
        assertNull(ShopCart.best(s, mapOf(0 to 1), 0, 0L, now, ""))
        val o = ShopCart.best(s, mapOf(0 to 1, 1 to 1), 0, 0L, now, "A5")!!
        assertEquals(ShopCart.Kind.COMBO, o.kind); assertEquals(50, o.som)
    }

    @Test fun closedOutsideHoursAndWhilePaused() {
        val s = shop(from = "09:00", to = "22:00")
        assertNull(ShopCart.closedUntil(s, now, false, 12 * 60))
        assertEquals("09:00", ShopCart.closedUntil(s, now, false, 7 * 60))
        assertEquals("09:00", ShopCart.closedUntil(s, now, false, 23 * 60))
        assertEquals("", ShopCart.closedUntil(shop(paused = now + 1000), now, false, 12 * 60))
        assertNull(ShopCart.closedUntil(shop(), now, false, 3 * 60))
    }

    @Test fun overnightHoursWrapAroundMidnight() {
        val s = shop(from = "18:00", to = "02:00")
        assertNull(ShopCart.closedUntil(s, now, false, 1 * 60))
        assertNull(ShopCart.closedUntil(s, now, false, 20 * 60))
        assertEquals("18:00", ShopCart.closedUntil(s, now, false, 10 * 60))
    }
}

class ShopRepeatTest {
    private val shop = Shop("s", "Кафе", "Из кафе", "Бишкек", menu = listOf(
        com.example.data.model.MenuItem("Лагман", 200, 5), com.example.data.model.MenuItem("Чай", 50, 99)))

    @Test fun repeatsOnlyDishesThatAreStillThere() {
        val c = ShopCart.repeatCounts(shop, "Лагман ×2, Чай ×1, Плов ×3")
        assertEquals(mapOf(0 to 2, 1 to 1), c)
    }

    @Test fun neverMoreThanLeft() {
        assertEquals(mapOf(0 to 5), ShopCart.repeatCounts(shop, "Лагман ×9"))
        assertTrue(ShopCart.repeatCounts(shop, "").isEmpty())
    }
}
