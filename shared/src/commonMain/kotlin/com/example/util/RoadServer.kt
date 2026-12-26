package com.example.util

/**
 * Where road routes come from: Mapbox (a paid service with a free monthly allowance) when the app has a key,
 * the free public OSRM server otherwise or when Mapbox does not answer. Both reply in the same shape.
 */
object RoadServer {
    /** Set by the app when it starts; empty = only the free server. */
    var mapboxToken: String = ""

    fun addresses(coordPath: String, params: String, token: String = mapboxToken, traffic: Boolean = false): List<String> = listOfNotNull(
        "https://api.mapbox.com/directions/v5/mapbox/${if (traffic) "driving-traffic" else "driving"}/$coordPath?$params&access_token=$token".takeIf { token.startsWith("pk.") },
        "https://router.project-osrm.org/route/v1/driving/$coordPath?$params"
    )

    /** The first successful answer, or null. [traffic]: times take the jams into account (Mapbox only). */
    suspend fun fetch(coordPath: String, params: String, traffic: Boolean = false, timeoutSec: Int = 8): String? {
        for (url in addresses(coordPath, params, traffic = traffic)) {
            val body = httpGet(url, timeoutSec = timeoutSec)
            if (body != null && body.contains("\"routes\"")) return body
        }
        return null
    }
}
