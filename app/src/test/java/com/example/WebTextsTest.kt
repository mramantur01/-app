package com.example

import com.example.util.KyrgyzstanRoutingClient
import com.example.util.TurnByTurnNavigator
import com.example.util.urlEncode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** The shared code answers exactly like the Android tools it replaced. */
class WebTextsTest {
    @Test
    fun addressTextIsEncodedLikeBefore() {
        for (t in listOf("Киевская 95", "Өзгөн, көчөсү №7", "a+b&c=d/e?f#g%", "it's (ok)! ~*-._", "😀 чат", "")) {
            assertEquals(java.net.URLEncoder.encode(t, "UTF-8"), urlEncode(t))
        }
    }

    @Test
    fun kilometresAreWrittenLikeBefore() {
        for (m in 1000..60_000) assertEquals(String.format(Locale("ru"), "%.1f км", m / 1000.0), TurnByTurnNavigator.distanceLabel(m))
    }

    @Test
    fun foundAddressesAreRead() {
        val photon = """{"features":[
            {"geometry":{"coordinates":[74.59,42.87]},"properties":{"countrycode":"KG","osm_type":"W","osm_id":12,"street":"Киевская улица","housenumber":"95","city":"Бишкек"}},
            {"geometry":{"coordinates":[70.0,42.0]},"properties":{"countrycode":"KZ","name":"Чужая"}},
            {"properties":{"countrycode":"KG","name":"Без точки"}}]}"""
        val p = KyrgyzstanRoutingClient.parsePhoton(photon, "Бишкек").single()
        assertEquals("ph_W12", p.id)
        assertEquals("Киевская улица 95", p.name)
        assertEquals("Киевская улица 95, Бишкек", p.address)
        assertEquals(42.87, p.point.lat, 0.0)

        val nominatim = """[{"place_id":5,"lat":"42.87","lon":"74.59","display_name":"95, Киевская улица, Бишкек, Кыргызстан"},{"lat":"","lon":"74"}]"""
        val n = KyrgyzstanRoutingClient.parseNominatim(nominatim, "Бишкек").single()
        assertEquals("nom_5", n.id)
        assertEquals("Киевская улица 95, Бишкек, Кыргызстан", n.address)
    }

    @Test
    fun brokenAnswersAreJustEmpty() {
        for (bad in listOf("", "<html>", "null", "[]", "{}", """{"features":null,"routes":[null]}""")) {
            assertTrue(KyrgyzstanRoutingClient.parsePhoton(bad, "Ош").isEmpty())
            assertTrue(KyrgyzstanRoutingClient.parseNominatim(bad, "Ош").isEmpty())
            assertEquals(null, KyrgyzstanRoutingClient.parseOsrmResponse(bad))
        }
    }
}
