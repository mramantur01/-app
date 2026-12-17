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
}
