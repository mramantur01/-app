package com.example

import com.example.data.model.MenuItem
import com.example.data.model.Shop
import com.example.data.model.ShopCart
import org.junit.Assert.assertEquals
import org.junit.Test

class ShopCartTest {
    private val shop = Shop("1", "Кафе", "Из кафе", "Кант", "ул. Ленина 1", menu = listOf(MenuItem("Лагман", 220), MenuItem("Самса", 60)))

    @Test
    fun `cart becomes the courier's list and sum`() {
        val counts = mapOf(1 to 2, 0 to 1)
        assertEquals("Лагман ×1, Самса ×2", ShopCart.items(shop, counts))
        assertEquals(340, ShopCart.totalSom(shop, counts))
        assertEquals("Кафе, ул. Ленина 1", shop.label)
    }

    @Test
    fun `search looks at names and dishes of the chosen kind`() {
        val other = Shop("2", "Дарыкана", "Аптека", "Кант")
        assertEquals(listOf(shop), ShopCart.find(listOf(shop, other), "Из кафе", "самса"))
        assertEquals(emptyList<Shop>(), ShopCart.find(listOf(shop, other), "Из кафе", "пицца"))
    }

    @Test
    fun deliveryCostsMoreWithDistance() {
        assertEquals(150, com.example.data.model.Delivery.feeSom(0.5))
        assertEquals(150, com.example.data.model.Delivery.feeSom(3.0))
        assertEquals(170, com.example.data.model.Delivery.feeSom(3.1))
        assertEquals(290, com.example.data.model.Delivery.feeSom(10.0))
        assertEquals(45, com.example.data.model.Delivery.minutes(10.0))
    }

    @Test
    fun openingHoursFromTheMap() {
        val at = { hours: String, h: Int -> com.example.data.model.Places.openAt(hours, h * 60) }
        assertEquals(true, at("круглосуточно", 3)?.now)
        assertEquals("23:00", at("08:00-23:00", 12)?.until)
        assertEquals(false, at("08:00-23:00", 7)?.now)
        assertEquals(true, at("10:00-02:00", 1)?.now)
        assertEquals(false, at("10:00-02:00", 5)?.now)
        assertEquals(true, at("09:00-00:00", 23)?.now)
        assertEquals(null, at("Mo-Fr 08:00-00:00", 12))
        assertEquals(null, at("", 12))
    }

    @Test
    fun aShopNextDoorIsNotAKilometreAway() {
        val me = com.example.data.model.GeoPoint(42.8766, 74.6037)
        assertEquals(0.1, com.example.data.model.Delivery.km(me, com.example.data.model.GeoPoint(42.8773, 74.6037)), 0.001)
    }

    @Test
    fun aChangedRouteChargesTheRoadFactorOnce() {
        val a = com.example.data.model.GeoPoint(42.80, 74.60)
        val near = com.example.data.model.GeoPoint(42.83, 74.60)
        val far = com.example.data.model.GeoPoint(42.86, 74.60)
        val price = com.example.data.model.RouteRequest.newPrice(200, a, near, far, null, 20, 90)
        // 3.34 km more in a straight line is 4.27 km of road: 85 som.
        assertEquals(285, price)
        // A stop on the way adds only the stop fee.
        assertEquals(230, com.example.data.model.RouteRequest.newPrice(200, a, far, far, a, 20, 90))
    }

    @Test
    fun neighbouringTilesGetDifferentPictures() {
        fun place(name: String, kind: String) = com.example.data.model.Shop(id = name, name = name, kind = kind, city = "Бишкек")
        val cafes = com.example.ui.screens.tilePhotos((1..15).map { place("Кафе $it", "Из кафе") })
        assertEquals(15, cafes.toSet().size)
        val shops = com.example.ui.screens.tilePhotos((1..18).map { place("Магазин $it", "Продукты") })
        assertEquals(9, shops.toSet().size)
        assertEquals(0, shops.zipWithNext().count { it.first == it.second })
    }

    @Test
    fun theShoppingListCountsAndStaysShort() {
        var lines = com.example.ui.screens.addToCart(emptyList(), " Лагман ")
        lines = com.example.ui.screens.addToCart(lines, "лагман")
        lines = com.example.ui.screens.addToCart(lines, "Чай")
        assertEquals("Лагман ×2, Чай", com.example.ui.screens.cartText(lines))
        assertEquals("Чай", com.example.ui.screens.cartText(com.example.ui.screens.changeQty(com.example.ui.screens.changeQty(lines, 0, -1), 0, -1)))
        repeat(20) { lines = com.example.ui.screens.addToCart(lines, "Очень длинное название товара номер $it") }
        assert(com.example.ui.screens.cartText(lines).length <= 220)
    }
}
