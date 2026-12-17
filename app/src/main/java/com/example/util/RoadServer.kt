package com.example.util

import com.example.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Where road routes come from: Mapbox (a paid service with a free monthly allowance) when the app has a key,
 * the free public OSRM server otherwise or when Mapbox does not answer. Both reply in the same shape.
 */
object RoadServer {
    fun addresses(coordPath: String, params: String, token: String = BuildConfig.MAPBOX_TOKEN, traffic: Boolean = false): List<String> = listOfNotNull(
        "https://api.mapbox.com/directions/v5/mapbox/${if (traffic) "driving-traffic" else "driving"}/$coordPath?$params&access_token=$token".takeIf { token.startsWith("pk.") },
        "https://router.project-osrm.org/route/v1/driving/$coordPath?$params"
    )

    /** The first successful answer, or null. [traffic]: times take the jams into account (Mapbox only). */
    fun fetch(client: OkHttpClient, coordPath: String, params: String, traffic: Boolean = false): String? {
        for (url in addresses(coordPath, params, traffic = traffic)) {
            val body = runCatching {
                client.newCall(Request.Builder().url(url).header("User-Agent", "KGTaxiAndroid/1.0").build()).execute()
                    .use { if (it.isSuccessful) it.body?.string() else null }
            }.getOrNull()
            if (body != null && body.contains("\"routes\"")) return body
        }
        return null
    }
}
