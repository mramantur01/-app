package com.example

import com.example.data.firebase.AppConfig
import com.example.data.firebase.TariffPrice
import com.example.data.model.KgGeoCatalog
import com.example.ui.KgTaxiUiState
import org.junit.Assert.assertEquals
import org.junit.Test

/** A city price wins over the common one; other tariffs and cities keep the common or default price. */
class CityTariffTest {
    private val econom = KgGeoCatalog.taxiTariffs.first { it.id == "econom" }
    private val comfort = KgGeoCatalog.taxiTariffs.first { it.id == "comfort" }
    private val config = AppConfig(
        tariffs = mapOf("econom" to TariffPrice(100, 22)),
        cityTariffs = mapOf("Ош" to mapOf("econom" to TariffPrice(80, 15)))
    )

    private fun state(city: String) = KgTaxiUiState(selectedCity = KgGeoCatalog.cityByName(city), appConfig = config)

    @Test
    fun cityPriceWins() {
        assertEquals(80, state("Ош").priced(econom).baseSom)
        assertEquals(15, state("Ош").priced(econom).perKmSom)
    }

    @Test
    fun otherCitiesUseTheCommonPrice() {
        assertEquals(100, state("Бишкек").priced(econom).baseSom)
    }

    @Test
    fun tariffWithoutOwnPriceKeepsTheDefault() {
        assertEquals(comfort.baseSom, state("Ош").priced(comfort).baseSom)
    }
}
