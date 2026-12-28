package com.example.ui.components

import kotlin.math.PI
import com.example.util.nowMillis
import com.example.data.db.PhoneContext
import com.example.data.db.phoneContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.data.model.GeoPoint
import com.example.data.model.KgGeoCatalog
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** The phone's compass: tells the course in degrees from north. Returns what stops it. */
internal expect fun PhoneContext.watchCompass(onCourse: (Float) -> Unit): () -> Unit

/** Compass course from one point to another, in degrees from north. */
fun courseBetween(from: GeoPoint, to: GeoPoint): Float {
    val lat1 = from.lat * PI / 180
    val lat2 = to.lat * PI / 180
    val dLng = (to.lng - from.lng) * PI / 180
    val y = sin(dLng) * cos(lat2)
    val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
    return ((atan2(y, x) * 180 / PI + 360.0) % 360.0).toFloat()
}

/** True when two courses differ enough to be worth turning the map (small shakes are ignored). */
fun turnedEnough(old: Float, new: Float): Boolean = abs(((new - old + 540f) % 360f) - 180f) >= 4f

/**
 * Where the driver is heading, or null while [on] is false (or nothing is known yet).
 * While the car moves it is the course between GPS points; while it stands it is the phone's compass.
 */
@Composable
fun rememberHeading(on: Boolean, position: GeoPoint?): Float? {
    val context = phoneContext()
    var heading by remember { mutableStateOf<Float?>(null) }
    var last by remember { mutableStateOf<GeoPoint?>(null) }
    var movedAt by remember { mutableStateOf(0L) }

    LaunchedEffect(on, position) {
        val p = position
        if (!on || p == null) { last = p; return@LaunchedEffect }
        val from = last
        if (from == null) { last = p; return@LaunchedEffect }
        // Less than 15 m is GPS noise, not movement.
        if (KgGeoCatalog.straightKm(from, p) >= 0.015) {
            heading = courseBetween(from, p)
            movedAt = nowMillis()
            last = p
        }
    }

    DisposableEffect(on) {
        val stop = if (on) context.watchCompass { course ->
            // The GPS course wins for a while after the car has moved.
            val old = heading
            if (nowMillis() - movedAt >= 12_000 && (old == null || turnedEnough(old, course))) heading = course
        } else null
        onDispose { stop?.invoke() }
    }
    return if (on) heading else null
}
