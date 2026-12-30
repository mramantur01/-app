package com.example.util

import com.example.data.db.PhoneContext
import com.example.data.model.GeoPoint
import com.example.data.model.KgCity
import com.example.data.model.KgGeoCatalog
import com.example.data.model.KgSettlements
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile

data class GpsLookupResult(
    val point: GeoPoint,
    val address: String,
    val matchedCityName: String,
    val fromRealGps: Boolean
)

object LocationAndVoiceHelper {

    private val plusCode = Regex("\\b[23456789CFGHJMPQRVWX]{4,8}\\+[23456789CFGHJMPQRVWX]{0,3}(?![0-9A-Za-z])")

    /** The address without map codes such as "VRMX+V6G". */
    fun withoutPlusCode(address: String): String = com.example.util.withoutPlusCode(address)

    /** [withAddress] = false: only the point, without waiting for the name of the street. */
    suspend fun fetchCurrentLocation(
        context: PhoneContext,
        activeCity: KgCity,
        withAddress: Boolean = true
    ): GpsLookupResult = withContext(Dispatchers.Default) {
        val rawPoint = context.whereAmI()
        if (rawPoint != null) {
            // Check if GPS coordinate is inside Kyrgyzstan bounding box (lat 39.1..43.3, lng 69.2..80.3)
            val insideKg = rawPoint.lat in 39.1..43.3 && rawPoint.lng in 69.2..80.3
            // The nearest settlement of Kyrgyzstan (city, district centre, urban-type settlement…).
            val targetCity = if (insideKg) {
                KgSettlements.nearest(rawPoint)?.let { KgSettlements.cityFor(it) } ?: activeCity
            } else {
                activeCity
            }
            val effectivePoint = if (insideKg) rawPoint else activeCity.center
            GpsLookupResult(
                point = effectivePoint,
                address = if (withAddress) reverseGeocode(context, targetCity, effectivePoint) else "",
                matchedCityName = targetCity.name,
                fromRealGps = insideKg
            )
        } else {
            val fallbackPoint = activeCity.center
            GpsLookupResult(
                point = fallbackPoint,
                address = KgGeoCatalog.placeWithoutStreet(activeCity, fallbackPoint),
                matchedCityName = activeCity.name,
                fromRealGps = false
            )
        }
    }

    /** Only the street, by the phone's own maps; null when they do not know it. For things that move and ask often. */
    suspend fun streetOnly(context: PhoneContext, point: GeoPoint): String? =
        context.streetAt(point)?.street?.takeIf { it.isNotBlank() && !plusCode.containsMatchIn(it) }

    /** The last place asked about: the map with the pin finds its address, and the order asks for the same place again. */
    @Volatile private var lastFound: Pair<GeoPoint, String>? = null

    /** The address when it is known already, without asking anybody. */
    fun knownAddress(point: GeoPoint): String? = lastFound?.takeIf { it.first == point }?.second

    suspend fun reverseGeocode(context: PhoneContext, city: KgCity, point: GeoPoint): String = withContext(Dispatchers.Default) {
        lastFound?.takeIf { it.first == point }?.let { return@withContext it.second }
        val found = context.streetAt(point)
        val street = found?.street?.takeIf { !plusCode.containsMatchIn(it) }
        val house = found?.house?.takeIf { !plusCode.containsMatchIn(it) }
        // The settlement of THIS point, not the passenger's city (a Bishkek address must not say "Кант").
        val place = found?.town?.takeIf { it.isNotBlank() } ?: KgSettlements.nearest(point)?.name ?: city.name
        when {
            // The phone does not know (no Google on it, a new street): ask the open map.
            // A street nobody knows is not kept: the next try may find it.
            street.isNullOrBlank() -> KyrgyzstanRoutingClient.streetNear(point)?.let { "$it, $place" } ?: return@withContext KgGeoCatalog.placeWithoutStreet(city, point)
            !house.isNullOrBlank() && house != street -> "$street, $house, $place"
            else -> "$street, $place"
        }.also { lastFound = point to it }
    }

    /** The address of a point anywhere in the country, whatever city is chosen. */
    suspend fun addressOf(context: PhoneContext, point: GeoPoint): String =
        reverseGeocode(context, KgSettlements.nearest(point)?.let { KgSettlements.cityFor(it) } ?: KgGeoCatalog.cities.first(), point)
}
