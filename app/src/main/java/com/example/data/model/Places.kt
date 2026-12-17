package com.example.data.model

/**
 * Cafes, grocery shops and pharmacies from the open map (assets/places.tsv, © OpenStreetMap contributors).
 * They are not partners: no menu or prices, the customer writes what to buy there.
 */
object Places {
    /** One line: city, kind, name, address, hours, latitude, longitude. */
    fun parse(text: String): List<Pair<Shop, GeoPoint>> = text.lineSequence().mapIndexedNotNull { i, line ->
        val f = line.split('\t')
        if (f.size < 7) return@mapIndexedNotNull null
        val lat = f[5].toDoubleOrNull() ?: return@mapIndexedNotNull null
        val lon = f[6].toDoubleOrNull() ?: return@mapIndexedNotNull null
        Shop(id = "map-$i", name = f[2], kind = f[1], city = f[0], address = f[3], hours = f[4]) to GeoPoint(lat, lon)
    }.toList()

    /** The closest ones first; a city is small enough to compare flat distances. */
    fun nearest(places: List<Pair<Shop, GeoPoint>>, city: String, from: GeoPoint): List<Shop> =
        places.filter { it.first.city == city }
            .sortedBy { (_, p) ->
                val dy = p.lat - from.lat
                val dx = (p.lng - from.lng) * 0.73
                dx * dx + dy * dy
            }
            .map { it.first }
}
