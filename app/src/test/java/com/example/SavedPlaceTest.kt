package com.example

import com.example.data.model.GeoPoint
import com.example.data.model.KgPlace
import com.example.util.KyrgyzstanRoutingClient
import com.example.util.MyData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Home", "Work" and a repeated trip: the driver goes to the real place, or the passenger is asked, nothing is made up. */
class SavedPlaceTest {
    private fun place(name: String, address: String, lat: Double = 42.8743, lng: Double = 74.5695) =
        KgPlace(id = name, name = name, address = address, city = "Бишкек", point = GeoPoint(lat, lng), category = "Адрес", rating = 0.0, reviewCount = 0, priceLevel = 1)

    private val toktogul = place("улица Токтогула 259", "улица Токтогула 259, Bishkek")

    @Test fun thePlaceIsKeptWithItsAddress() {
        val line = MyData.placeLine("Дом; серые ворота, Бишкек", GeoPoint(42.8743, 74.5695))
        assertEquals(GeoPoint(42.8743, 74.5695), MyData.readPlace(line, "Дом; серые ворота, Бишкек"))
        assertNull("another address needs another place", MyData.readPlace(line, "улица Киевская, 95, Бишкек"))
        assertNull(MyData.readPlace("", ""))
    }

    @Test fun theSameStreetAndHouse() {
        assertEquals(toktogul, KyrgyzstanRoutingClient.exactPlace("улица Токтогула, 259, Бишкек", listOf(toktogul)))
        assertEquals(toktogul, KyrgyzstanRoutingClient.exactPlace("Токтогула 259, кв. 12", listOf(toktogul)))
    }

    @Test fun somethingSimilarIsNotTheAddress() {
        assertNull(KyrgyzstanRoutingClient.exactPlace("Киевская 95", listOf(place("улица Кызыл-Кийская 95", "улица Кызыл-Кийская 95, Bishkek"))))
        assertNull("another house", KyrgyzstanRoutingClient.exactPlace("улица Токтогула, 12, Бишкек", listOf(toktogul)))
        assertNull("the same street in another town", KyrgyzstanRoutingClient.exactPlace("улица Токтогула, 259, Ош", listOf(toktogul)))
        assertNull(KyrgyzstanRoutingClient.exactPlace("Точка на карте, Бишкек", listOf(toktogul)))
        assertNull(KyrgyzstanRoutingClient.exactPlace("дом 5", listOf(toktogul)))
    }

    @Test fun aLongMessageStaysLongEnoughToBeRead() {
        assertEquals(3_000L, com.example.util.bannerMillis("Адрес сохранён"))
        assertTrue(com.example.util.bannerMillis("Не нашли на карте: Выдуманная 777. Выберите это место через поиск или на карте.") > 5_000L)
        assertEquals(9_000L, com.example.util.bannerMillis("а".repeat(500)))
    }
}
