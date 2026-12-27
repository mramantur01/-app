package com.example.util

import com.example.data.model.GeoPoint
import com.example.data.model.KgGeoCatalog
import com.example.data.model.KgPlace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

data class RoadRouteResult(
    val polyline: List<GeoPoint>,
    val distanceKm: Double,
    val durationMin: Int,
    val fromLiveOsrm: Boolean
)

object KyrgyzstanRoutingClient {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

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
    ): RoadRouteResult = withContext(Dispatchers.IO) {
        val stops = buildList {
            add(pickup)
            addAll(waypoints)
            add(dropoff)
        }
        if (!offlineMode) {
            try {
                val coordPath = stops.joinToString(";") { "${it.lng},${it.lat}" }
                val body = RoadServer.fetch(client, coordPath, "overview=full&geometries=geojson")
                if (body != null) parseOsrmResponse(body)?.let { return@withContext it }
            } catch (_: Exception) {
                // Graceful fallback to offline route computation below
            }
        }
        buildOfflineFallbackRoute(pickup, dropoff, waypoints)
    }

    internal fun parseOsrmResponse(jsonBody: String): RoadRouteResult? {
        // The whole route's numbers, not those of its first leg: a route with a stop has several legs.
        val route = runCatching { JSONObject(jsonBody).optJSONArray("routes")?.optJSONObject(0) }.getOrNull() ?: return null
        val coords = route.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return null
        val points = (0 until coords.length()).mapNotNull { i ->
            val p = coords.optJSONArray(i) ?: return@mapNotNull null
            val lng = p.optDouble(0)
            val lat = p.optDouble(1)
            if (lat.isNaN() || lng.isNaN()) null else GeoPoint(lat, lng)
        }
        if (points.size < 2) return null

        val distanceMeters = route.optDouble("distance")
        val durationSec = route.optDouble("duration")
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
    ): List<KgPlace> = withContext(Dispatchers.IO) {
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

    internal fun marketName(query: String): String =
        query.replace("ошский рынок", "Ош базар", ignoreCase = true).replace("рынок", "базар", ignoreCase = true)

    private val streetWords = setOf("улица", "ул", "проспект", "пр", "переулок", "пер", "дом", "микрорайон", "мкр", "кочосу", "көчөсү", "бишкек")

    private fun words(text: String): List<String> =
        text.lowercase().replace('ё', 'е').split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }

    internal fun houseNumber(query: String): String? = words(query).drop(1).lastOrNull { it.first().isDigit() }

    /** Every typed word of the street begins some word of the found place. */
    internal fun matchesStreet(query: String, place: KgPlace): Boolean {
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
    internal fun rankPlaces(query: String, found: List<KgPlace>): List<KgPlace> {
        val house = houseNumber(query)
        val street = found.filter { matchesStreet(query, it) }.ifEmpty { found }
        return (if (house == null) street else street.sortedByDescending { hasHouse(it, house) })
            .distinctBy { "%.4f,%.4f".format(java.util.Locale.US, it.point.lat, it.point.lng) }
            .take(8)
    }

    /** The street and the house at [point] by the open map ("улица Токтогула, 259"), or null when it knows none right there. */
    fun streetNear(point: GeoPoint): String? = try {
        val req = Request.Builder()
            .url("https://photon.komoot.io/reverse?lat=${point.lat}&lon=${point.lng}&limit=4")
            .header("User-Agent", "KGTaxiAndroid/1.0")
            .build()
        val call = client.newCall(req)
        call.timeout().timeout(4, java.util.concurrent.TimeUnit.SECONDS)
        call.execute().use { resp -> if (resp.isSuccessful) resp.body?.string()?.let { parseStreet(it, point) } else null }
    } catch (_: Exception) {
        null
    }

    fun parseStreet(body: String, point: GeoPoint): String? {
        val features = runCatching { org.json.JSONObject(body).optJSONArray("features") }.getOrNull() ?: return null
        for (i in 0 until features.length()) {
            val f = features.optJSONObject(i) ?: continue
            val props = f.optJSONObject("properties") ?: continue
            if (props.optString("countrycode").uppercase() != "KG") continue
            val at = f.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
            val away = KgGeoCatalog.straightKm(GeoPoint(at.optDouble(1, Double.NaN), at.optDouble(0, Double.NaN)), point)
            if (away.isNaN() || away > 0.15) continue
            val street = props.optString("street").ifBlank { if (props.optString("osm_key") == "highway") props.optString("name") else "" }.ifBlank { continue }
            // The number only of the house the point is at, not of a neighbour's.
            val house = props.optString("housenumber").takeIf { it.isNotBlank() && away < 0.05 }
            return listOfNotNull(street, house).joinToString(", ")
        }
        return null
    }

    private fun searchPhoton(query: String, cityName: String, center: GeoPoint?): List<KgPlace> = try {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val bias = center?.let { "&lat=${it.lat}&lon=${it.lng}" }.orEmpty()
        // Bounding box of Kyrgyzstan: lon 69.2..80.3, lat 39.1..43.3
        val url = "https://photon.komoot.io/api/?q=$encoded&limit=8$bias&bbox=69.2,39.1,80.3,43.3"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "KGTaxiAndroid/1.0")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val body = resp.body?.string() ?: return@use emptyList()
            val features = org.json.JSONObject(body).optJSONArray("features") ?: return@use emptyList()
            val results = mutableListOf<KgPlace>()
            for (i in 0 until features.length()) {
                val f = features.optJSONObject(i) ?: continue
                val props = f.optJSONObject("properties") ?: continue
                if (props.optString("countrycode").uppercase() != "KG") continue
                val coords = f.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
                val lng = coords.optDouble(0, Double.NaN)
                val lat = coords.optDouble(1, Double.NaN)
                if (lat.isNaN() || lng.isNaN()) continue
                val street = props.optString("street")
                val house = props.optString("housenumber")
                val streetLine = listOf(street, house).filter { it.isNotBlank() }.joinToString(" ")
                val name = props.optString("name").ifBlank { streetLine }.ifBlank { continue }
                val city = props.optString("city").ifBlank { props.optString("county") }.ifBlank { cityName }
                val address = listOf(
                    streetLine.takeIf { it.isNotBlank() && it != name },
                    props.optString("district").takeIf { it.isNotBlank() },
                    city
                ).filterNotNull().joinToString(", ")
                results += KgPlace(
                    id = "ph_${props.optString("osm_type")}${props.optLong("osm_id", i.toLong())}",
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
            results
        }
    } catch (_: Exception) {
        emptyList()
    }

    private fun searchNominatim(query: String, cityName: String): List<KgPlace> {
        return try {
            val encoded = URLEncoder.encode("$query, $cityName, Kyrgyzstan", "UTF-8")
            val url = "https://nominatim.openstreetmap.org/search?format=json&countrycodes=kg&limit=5&q=$encoded"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "KGTaxiAndroid/1.0")
                .header("Accept-Language", "ru,ky,en")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val body = resp.body?.string() ?: return@use emptyList()
                val arr = JSONArray(body)
                val results = mutableListOf<KgPlace>()
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val lat = item.optString("lat").toDoubleOrNull() ?: continue
                    val lng = item.optString("lon").toDoubleOrNull() ?: continue
                    val displayName = item.optString("display_name").ifBlank { continue }
                    val parts = displayName.split(",").map { it.trim() }
                    // A house comes as "95, Киевская улица, …": say the street first.
                    val isHouse = parts.size > 1 && parts[0].firstOrNull()?.isDigit() == true && parts[0].length <= 6
                    val shortName = if (isHouse) "${parts[1]} ${parts[0]}" else parts[0]
                    val cleanAddr = (listOf(shortName) + parts.drop(if (isHouse) 2 else 1).take(2)).joinToString(", ")
                    results += KgPlace(
                        id = "nom_${item.optString("place_id", "$i")}",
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
                results
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
