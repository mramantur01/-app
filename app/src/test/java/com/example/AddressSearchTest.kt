package com.example

import com.example.data.model.GeoPoint
import com.example.data.model.KgPlace
import com.example.util.KyrgyzstanRoutingClient
import org.junit.Assert.assertEquals
import org.junit.Test

class AddressSearchTest {
    private fun place(name: String, lat: Double) =
        KgPlace(name, name, "$name, Бишкек", "Бишкек", GeoPoint(lat, 74.6), "Адрес", 0.0, 0, 1)

    @Test fun anotherStreetIsNotOffered() {
        val found = listOf(place("улица Кызыл-Кийская 95", 42.90), place("Киевская улица 95", 42.87))
        assertEquals(listOf("Киевская улица 95"), KyrgyzstanRoutingClient.rankPlaces("Киевская 95", found).map { it.name })
    }

    @Test fun theTypedHouseComesFirst() {
        val found = listOf(place("Чуй проспект", 42.875), place("Чуй проспект 203", 42.876))
        assertEquals("Чуй проспект 203", KyrgyzstanRoutingClient.rankPlaces("Чуй 203", found).first().name)
    }

    @Test fun halfTypedWordsStillWork() {
        val found = listOf(place("улица Ахунбаева", 42.84))
        assertEquals(1, KyrgyzstanRoutingClient.rankPlaces("ахунб", found).size)
    }

    @org.junit.Test fun aMarketIsSearchedAsBazaar() {
        org.junit.Assert.assertEquals("Ош базар", com.example.util.KyrgyzstanRoutingClient.marketName("Ошский рынок"))
        org.junit.Assert.assertEquals("Орто-Сай базар", com.example.util.KyrgyzstanRoutingClient.marketName("Орто-Сай рынок"))
    }
}
