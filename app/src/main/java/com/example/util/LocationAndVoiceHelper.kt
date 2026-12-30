package com.example.util

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.Geocoder
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.speech.RecognizerIntent
import com.example.data.model.GeoPoint
import com.example.data.model.KgCity
import com.example.data.model.KgGeoCatalog
import com.example.data.model.KgSettlements
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

data class GpsLookupResult(
    val point: GeoPoint,
    val address: String,
    val matchedCityName: String,
    val fromRealGps: Boolean
)

object LocationAndVoiceHelper {

    private val plusCode = Regex("\\b[23456789CFGHJMPQRVWX]{4,8}\\+[23456789CFGHJMPQRVWX]{0,3}(?![0-9A-Za-z])")

    /** The address without map codes such as "VRMX+V6G". */
    fun withoutPlusCode(address: String): String {
        if ('+' !in address) return address
        return address.split(",")
            .map { it.replace(plusCode, "").trim() }
            .filter { it.isNotEmpty() }
            .joinToString(", ")
            .ifEmpty { address }
    }

    fun isNetworkAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** Where the phone last was in the past ten minutes, at once and without a new search. */
    @SuppressLint("MissingPermission")
    fun lastKnownPlace(context: Context): GeoPoint? = runCatching {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
        manager.getProviders(true).mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .filter { android.os.SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < 600_000_000_000L }
            .maxByOrNull { it.elapsedRealtimeNanos }
            ?.let { GeoPoint(it.latitude, it.longitude) }
    }.getOrNull()

    /** [withAddress] = false: only the point, without waiting for the name of the street. */
    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(
        context: Context,
        activeCity: KgCity,
        withAddress: Boolean = true
    ): GpsLookupResult = withContext(Dispatchers.IO) {
        val fused = LocationServices.getFusedLocationProviderClient(context)
        val loc = try {
            val tokenSource = CancellationTokenSource()
            fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, tokenSource.token).await()
                ?: fused.lastLocation.await()
        } catch (_: Exception) {
            null
        }

        if (loc != null) {
            val rawPoint = GeoPoint(loc.latitude, loc.longitude)
            // Check if GPS coordinate is inside Kyrgyzstan bounding box (lat 39.1..43.3, lng 69.2..80.3)
            val insideKg = rawPoint.lat in 39.1..43.3 && rawPoint.lng in 69.2..80.3
            // The nearest settlement of Kyrgyzstan (city, district centre, urban-type settlement…).
            val targetCity = if (insideKg) {
                KgSettlements.nearest(rawPoint)?.let { KgSettlements.cityFor(it) } ?: activeCity
            } else {
                activeCity
            }
            val effectivePoint = if (insideKg) rawPoint else activeCity.center
            val address = if (withAddress) reverseGeocode(context, targetCity, effectivePoint) else ""
            GpsLookupResult(
                point = effectivePoint,
                address = address,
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

    /** What the phone's own maps say about [point]. */
    @Suppress("DEPRECATION")
    private suspend fun phoneMaps(context: Context, point: GeoPoint): android.location.Address? = suspendCancellableCoroutine { wait ->
        // The answer can hang on bad internet and cannot be stopped: whoever asked may leave without it.
        Dispatchers.IO.asExecutor().execute {
            val found = try {
                if (Geocoder.isPresent()) Geocoder(context, Locale("ru", "KG")).getFromLocation(point.lat, point.lng, 1)?.firstOrNull() else null
            } catch (_: Exception) {
                null
            }
            if (wait.isActive) wait.resume(found)
        }
    }

    /** Only the street, by the phone's own maps; null when they do not know it. For things that move and ask often. */
    suspend fun streetOnly(context: Context, point: GeoPoint): String? =
        phoneMaps(context, point)?.thoroughfare?.takeIf { it.isNotBlank() && !plusCode.containsMatchIn(it) }

    /** The last place asked about: the map with the pin finds its address, and the order asks for the same place again. */
    @Volatile private var lastFound: Pair<GeoPoint, String>? = null

    /** The address when it is known already, without asking anybody. */
    fun knownAddress(point: GeoPoint): String? = lastFound?.takeIf { it.first == point }?.second

    suspend fun reverseGeocode(context: Context, city: KgCity, point: GeoPoint): String {
        lastFound?.takeIf { it.first == point }?.let { return it.second }
        val first = phoneMaps(context, point)
        val street = first?.thoroughfare?.takeIf { !plusCode.containsMatchIn(it) }
        val house = (first?.subThoroughfare ?: first?.featureName)?.takeIf { !plusCode.containsMatchIn(it) }
        // The settlement of THIS point, not the passenger's city (a Bishkek address must not say "Кант").
        val place = first?.locality?.takeIf { it.isNotBlank() } ?: KgSettlements.nearest(point)?.name ?: city.name
        return when {
            // The phone does not know (no Google on it, a new street): ask the open map.
            street.isNullOrBlank() -> withContext(Dispatchers.IO) { KyrgyzstanRoutingClient.streetNear(point) }?.let { "$it, $place" }
                // A street nobody knows is not kept: the next try may find it.
                ?: return KgGeoCatalog.placeWithoutStreet(city, point)
            !house.isNullOrBlank() && house != street -> "$street, $house, $place"
            else -> "$street, $place"
        }.also { lastFound = point to it }
    }

    /** The address of a point anywhere in the country, whatever city is chosen. */
    suspend fun addressOf(context: Context, point: GeoPoint): String =
        reverseGeocode(context, KgSettlements.nearest(point)?.let { KgSettlements.cityFor(it) } ?: KgGeoCatalog.cities.first(), point)

    fun buildVoiceRecognizerIntent(langCode: String, prompt: String): Intent {
        val locale = when (langCode.uppercase()) {
            "EN" -> "en-US"
            "KG" -> "ky-KG"
            else -> "ru-RU"
        }
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale)
            putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
        }
    }
}
