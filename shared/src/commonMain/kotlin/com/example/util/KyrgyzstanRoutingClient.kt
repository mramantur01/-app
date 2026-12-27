package com.example.util

import com.example.data.model.GeoPoint
import com.example.data.model.KgGeoCatalog
import com.example.data.model.KgPlace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlin.math.max
import kotlin.math.roundToInt

data class RoadRouteResult(
    val polyline: List<GeoPoint>,
    val distanceKm: Double,
    val durationMin: Int,
    val fromLiveOsrm: Boolean
)

object KyrgyzstanRoutingClient {

    private const val TIMEOUT_SEC = 6

    /**
     * Fetches real road-following route geometry, distance (km), and duration (min)
     * across Kyrgyzstan using OSRM (OpenStreetMap road network). Falls back smoothly
     * to a curved geodesic route when offline or unreachable.
     */
    suspend fun fetchRoadRoute(
        pickup: GeoPoint,
        dropoff: GeoPoint,
        offlineMode: Boolean,
        waypoints: List<GeoPoint> = emptyList()
    ): RoadRouteResult = withContext(Dispatchers.Default) {
        val stops = buildList {
            add(pickup)
            addAll(waypoints)
            add(dropoff)
        }
        if (!offlineMode) {
            try {
                val coordPath = stops.joinToString(";") { "${it.lng},${it.lat}" }
                val body = RoadServer.fetch(coordPath, "overview=full&geometries=geojson", timeoutSec = TIMEOUT_SEC)
                if (body != null) parseOsrmResponse(body)?.let { return@withContext it }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Graceful fallback to offline route computation below
            }
        }
        buildOfflineFallbackRoute(pickup, dropoff, waypoints)
    }

    fun parseOsrmResponse(jsonBody: String): RoadRouteResult? {
        // The whole route's numbers, not those of its first leg: a route with a stop has several legs.
        val route = parseJson(jsonBody).arr("routes")?.firstOrNull() ?: return null
        val coords = route.obj("geometry").arr("coordinates") ?: return null
        val points = coords.mapNotNull { item ->
            val p = item as? JsonArray ?: return@mapNotNull null
            val lng = p.num(0)
            val lat = p.num(1)
            if (lat.isNaN() || lng.isNaN()) null else GeoPoint(lat, lng)
        }
        if (points.size < 2) return null

        val distanceMeters = route.num("distance")
        val durationSec = route.num("duration")
        if (distanceMeters.isNaN() || durationSec.isNaN()) return null
        val km = max(0.3, ((distanceMeters / 1000.0) * 10.0).roundToInt() / 10.0)
        val min = max(3, (durationSec / 60.0).roundToInt())
        return RoadRouteResult(
            polyline = points,
            distanceKm = km,
            durationMin = min,
            fromLiveOsrm = true
        )
    }

    fun buildOfflineFallbackRoute(
        pickup: GeoPoint,
        dropoff: GeoPoint,
        waypoints: List<GeoPoint> = emptyList()
    ): RoadRouteResult {
        val stops = buildList {
            add(pickup)
            addAll(waypoints)
            add(dropoff)
        }
        var totalKm = 0.0
        val poly = mutableListOf<GeoPoint>()
        for (i in 0 until stops.lastIndex) {
            val a = stops[i]
            val b = stops[i + 1]
            totalKm += KgGeoCatalog.haversineKm(a, b)
            poly += a
            poly += GeoPoint((a.lat + b.lat) / 2.0 + 0.0014, (a.lng + b.lng) / 2.0 - 0.0012)
        }
        poly += stops.last()
        val roundedKm = max(0.8, (totalKm * 10.0).roundToInt() / 10.0)
        val dur = KgGeoCatalog.estimateDurationMin(roundedKm) + waypoints.size * 3
        return RoadRouteResult(
            polyline = poly,
            distanceKm = roundedKm,
            durationMin = dur,
            fromLiveOsrm = false
        )
    }

    /**
     * Live address autocomplete in Kyrgyzstan.
     *
     * 1. Photon (OpenStreetMap data) — finds streets while the word is still being typed
     *    ("ахунб" → улица Ахунбаева), works with Russian and Kyrgyz names.
     * 2. Nominatim as a fallback for full addresses when Photon finds little.
     * Results are limited to Kyrgyzstan and ranked around the selected city.
     */
    suspend fun searchKyrgyzstanAddresses(
        query: String,
        cityName: String,
        offlineMode: Boolean,
        cityCenter: GeoPoint? = null
    ): List<KgPlace> = withContext(Dispatchers.Default) {
        // The map calls markets «базар»: «Ошский рынок» is «Ош базар» there.
        val q = marketName(query.trim())
        if (offlineMode || q.length < 2) return@withContext emptyList()
        val photon = searchPhoton(q, cityName, cityCenter)
        val house = houseNumber(q)
        // Photon guesses by similar letters: "Киевская 95" may give "Кызыл-Кийская 95". Ask the second search then.
        val exact = photon.any { matchesStreet(q, it) && (house == null || hasHouse(it, house)) }
        if (exact || q.length < 5 || (house == null && photon.isNotEmpty())) return@withContext rankPlaces(q, photon)
        rankPlaces(q, searchNominatim(q, cityName) + photon)
    }

    /** The street and the house at [point] by the open map ("улица Токтогула, 259"), or null when it knows none right there. */
    suspend fun streetNear(point: GeoPoint): String? =
        httpGet("https://photon.komoot.io/reverse?lat=${point.lat}&lon=${point.lng}&limit=4", timeoutSec = 4)?.let { parseStreet(it, point) }

    fun parseStreet(body: String, point: GeoPoint): String? {
        for (f in parseJson(body).arr("features") ?: return null) {
            val props = f.obj("properties") ?: continue
            if (props.str("countrycode").uppercase() != "KG") continue
            val at = f.obj("geometry").arr("coordinates") ?: continue
            val away = KgGeoCatalog.straightKm(GeoPoint(at.num(1), at.num(0)), point)
            if (away.isNaN() || away > 0.15) continue
            val street = props.str("street").ifBlank { if (props.str("osm_key") == "highway") props.str("name") else "" }.ifBlank { continue }
            // The number only of the house the point is at, not of a neighbour's.
            val house = props.str("housenumber").takeIf { it.isNotBlank() && away < 0.05 }
            return listOfNotNull(street, house).joinToString(", ")
        }
        return null
    }

    fun marketName(query: String): String =
        query.replace("ошский рынок", "Ош базар", ignoreCase = true).replace("рынок", "базар", ignoreCase = true)

    private val streetWords = setOf("улица", "ул", "проспект", "пр", "переулок", "пер", "дом", "микрорайон", "мкр", "кочосу", "көчөсү", "бишкек")

    private fun words(text: String): List<String> =
        text.lowercase().replace('ё', 'е').split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }

    fun houseNumber(query: String): String? = words(query).drop(1).lastOrNull { it.first().isDigit() }

    /** Every typed word of the street begins some word of the found place. */
    fun matchesStreet(query: String, place: KgPlace): Boolean {
        val found = words(place.name + " " + place.address)
        val typed = words(query).filter { it.length >= 3 && !it.first().isDigit() && it !in streetWords }
        return typed.all { t -> found.any { it.startsWith(t.take(6)) } }
    }

    /**
     * The place that is exactly this [address]: its street and, when it has one, its house, near the town it names.
     * Null rather than something similar: a driver goes there.
     */
    fun exactPlace(address: String, found: List<KgPlace>): KgPlace? {
        val parts = address.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val town = parts.drop(1).firstNotNullOfOrNull { p -> com.example.data.model.KgSettlements.all.firstOrNull { it.name.equals(p, ignoreCase = true) } }
        // The map writes the town in its own way ("Bishkek"), and a flat has no place of its own.
        val query = parts.filterNot { it.equals(town?.name, ignoreCase = true) }.joinToString(", ").replace(flat, "")
        if (words(query).none { it.length >= 3 && !it.first().isDigit() && it !in streetWords }) return null
        val house = houseNumber(query)
        return found.firstOrNull {
            (town == null || KgGeoCatalog.straightKm(town.point, it.point) < 30.0) && matchesStreet(query, it) && (house == null || hasHouse(it, house))
        }
    }

    private val flat = Regex("[, ]+(кв|квартира|подъезд|этаж|офис|каб)\\.? *\\d+", RegexOption.IGNORE_CASE)

    private fun hasHouse(place: KgPlace, house: String) = house in words(place.name + " " + place.address)

    /** The typed street first, with the typed house before the rest; other streets only when nothing fits. */
    fun rankPlaces(query: String, found: List<KgPlace>): List<KgPlace> {
        val house = houseNumber(query)
        val street = found.filter { matchesStreet(query, it) }.ifEmpty { found }
        return (if (house == null) street else street.sortedByDescending { hasHouse(it, house) })
            .distinctBy { it.point.lat.fixed(4) + "," + it.point.lng.fixed(4) }
            .take(8)
    }

    private suspend fun searchPhoton(query: String, cityName: String, center: GeoPoint?): List<KgPlace> {
        val bias = center?.let { "&lat=${it.lat}&lon=${it.lng}" }.orEmpty()
        // Bounding box of Kyrgyzstan: lon 69.2..80.3, lat 39.1..43.3
        val url = "https://photon.komoot.io/api/?q=${urlEncode(query)}&limit=8$bias&bbox=69.2,39.1,80.3,43.3"
        return httpGet(url, timeoutSec = TIMEOUT_SEC)?.let { parsePhoton(it, cityName) }.orEmpty()
    }

    fun parsePhoton(body: String, cityName: String): List<KgPlace> {
        val features = parseJson(body).arr("features") ?: return emptyList()
        val results = mutableListOf<KgPlace>()
        for ((i, f) in features.withIndex()) {
            val props = f.obj("properties") ?: continue
            if (props.str("countrycode").uppercase() != "KG") continue
            val coords = f.obj("geometry").arr("coordinates") ?: continue
            val lng = coords.num(0)
            val lat = coords.num(1)
            if (lat.isNaN() || lng.isNaN()) continue
            val street = props.str("street")
            val house = props.str("housenumber")
            val streetLine = listOf(street, house).filter { it.isNotBlank() }.joinToString(" ")
            val name = props.str("name").ifBlank { streetLine }.ifBlank { continue }
            val city = props.str("city").ifBlank { props.str("county") }.ifBlank { cityName }
            val address = listOf(
                streetLine.takeIf { it.isNotBlank() && it != name },
                props.str("district").takeIf { it.isNotBlank() },
                city
            ).filterNotNull().joinToString(", ")
            results += KgPlace(
                id = "ph_${props.str("osm_type")}${props.str("osm_id").ifBlank { "$i" }}",
                name = name,
                address = if (address.isBlank()) name else "$name, $address",
                city = city,
                point = GeoPoint(lat, lng),
                category = "Адрес",
                rating = 0.0,
                reviewCount = 0,
                priceLevel = 1
            )
        }
        return results
    }

    private suspend fun searchNominatim(query: String, cityName: String): List<KgPlace> {
        val url = "https://nominatim.openstreetmap.org/search?format=json&countrycodes=kg&limit=5&q=${urlEncode("$query, $cityName, Kyrgyzstan")}"
        return httpGet(url, mapOf("Accept-Language" to "ru,ky,en"), TIMEOUT_SEC)?.let { parseNominatim(it, cityName) }.orEmpty()
    }

    fun parseNominatim(body: String, cityName: String): List<KgPlace> {
        val found = parseJson(body) as? JsonArray ?: return emptyList()
        val results = mutableListOf<KgPlace>()
        for ((i, item) in found.withIndex()) {
            val lat = item.str("lat").toDoubleOrNull() ?: continue
            val lng = item.str("lon").toDoubleOrNull() ?: continue
            val displayName = item.str("display_name").ifBlank { continue }
            val parts = displayName.split(",").map { it.trim() }
            // A house comes as "95, Киевская улица, …": say the street first.
            val isHouse = parts.size > 1 && parts[0].firstOrNull()?.isDigit() == true && parts[0].length <= 6
            val shortName = if (isHouse) "${parts[1]} ${parts[0]}" else parts[0]
            val cleanAddr = (listOf(shortName) + parts.drop(if (isHouse) 2 else 1).take(2)).joinToString(", ")
            results += KgPlace(
                id = "nom_${item.str("place_id").ifBlank { "$i" }}",
                name = shortName,
                address = cleanAddr,
                city = cityName,
                point = GeoPoint(lat, lng),
                category = "Адрес",
                rating = 0.0,
                reviewCount = 0,
                priceLevel = 1
            )
        }
        return results
    }
}
