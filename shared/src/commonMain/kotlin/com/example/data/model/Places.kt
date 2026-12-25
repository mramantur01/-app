package com.example.data.model

import com.example.util.pad2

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
        Shop(id = "map-$i", name = f[2], kind = f[1], city = f[0], address = f[3], hours = f[4], point = GeoPoint(lat, lon)) to GeoPoint(lat, lon)
    }.toList()

    /** Whether the place works now and the time that changes it; hours is empty for round the clock. */
    data class Open(val now: Boolean, val until: String)

    private val SPAN = Regex("""(\d{1,2}):(\d{2})\s*[-–]\s*(\d{1,2}):(\d{2})""")

    /** Null when the map's hours are missing or too complex to judge ("Mo-Fr …"). */
    fun openAt(hours: String, minuteOfDay: Int): Open? {
        val h = hours.trim()
        if (h == "круглосуточно" || h == "24/7") return Open(true, "")
        val g = SPAN.matchEntire(h)?.groupValues ?: return null
        val from = g[1].toInt() * 60 + g[2].toInt()
        val to = g[3].toInt() * 60 + g[4].toInt()
        if (from >= 24 * 60 || to > 24 * 60) return null
        // Closing past midnight ("10:00-02:00") wraps around.
        val now = if (from < to) minuteOfDay in from until to else minuteOfDay >= from || minuteOfDay < to
        fun clock(m: Int) = (m / 60 % 24).pad2() + ":" + (m % 60).pad2()
        return Open(now, clock(if (now) to else from))
    }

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
