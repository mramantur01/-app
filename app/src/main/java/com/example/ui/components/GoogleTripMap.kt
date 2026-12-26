package com.example.ui.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.example.BuildConfig
import com.example.data.model.GeoPoint
import com.example.data.model.MapLayerStyle
import com.example.data.model.activeSurgeZones
import com.example.i18n.t
import com.example.ui.theme.UberAmber
import com.example.ui.theme.UberBlue
import com.example.ui.theme.UberRed
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.*

/** True when the app was built with a key for Google Maps. */
val hasGoogleMapsKey: Boolean =
    BuildConfig.MAPS_API_KEY.isNotBlank() && !BuildConfig.MAPS_API_KEY.contains("YOUR_GOOGLE_MAPS_API_KEY")

/** The map of a trip on Google Maps. */
@Composable
internal fun GoogleTripMap(view: TripMapView) = with(view) {
    val cameraState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng(city.center.lat, city.center.lng), 12.8f)
    }
    LaunchedEffect(city.name) {
        cameraState.position = CameraPosition.fromLatLngZoom(LatLng(city.center.lat, city.center.lng), 12.8f)
    }

    val polyPoints = remember(routePolyline, pickupPoint, dropoffPoint) {
        if (routePolyline.size >= 2) {
            routePolyline.map { LatLng(it.lat, it.lng) }
        } else {
            listOf(
                LatLng(pickupPoint.lat, pickupPoint.lng),
                LatLng((pickupPoint.lat + dropoffPoint.lat) / 2.0 + 0.002, (pickupPoint.lng + dropoffPoint.lng) / 2.0 - 0.002),
                LatLng(dropoffPoint.lat, dropoffPoint.lng)
            )
        }
    }

    GoogleMap(
        modifier = Modifier.fillMaxSize(),
        cameraPositionState = cameraState,
        properties = MapProperties(
            isTrafficEnabled = showTrafficOverlay,
            mapType = if (mapLayerStyle == MapLayerStyle.SATELLITE) MapType.HYBRID else MapType.NORMAL,
            mapStyleOptions = googleMapStyle(com.example.ui.theme.isAppDark() && mapLayerStyle != MapLayerStyle.SATELLITE)
        ),
        uiSettings = MapUiSettings(zoomControlsEnabled = false, myLocationButtonEnabled = false),
        onMapClick = { latLng -> onTapMapPoint(GeoPoint(latLng.latitude, latLng.longitude)) }
    ) {
        Marker(
            state = markerAt(pickupPoint.lat, pickupPoint.lng),
            title = t("Подача (A)", "Отургузуу (A)")
        )
        waypoints.forEachIndexed { idx, wp ->
            Marker(
                state = markerAt(wp.point.lat, wp.point.lng),
                title = t("Остановка ${idx + 1}: ${wp.name}", "${idx + 1}-аялдама: ${wp.name}")
            )
        }
        Marker(
            state = markerAt(dropoffPoint.lat, dropoffPoint.lng),
            title = t("Назначение (B)", "Барчу жер (B)")
        )
        Polyline(
            points = polyPoints,
            color = UberBlue,
            width = 11f
        )
        if (showSurgeHeatmap) {
            city.activeSurgeZones.forEach { zone ->
                Circle(
                    center = LatLng(zone.center.lat, zone.center.lng),
                    radius = zone.radiusKm * 500.0,
                    fillColor = UberRed.copy(alpha = 0.24f),
                    strokeColor = UberAmber,
                    strokeWidth = 2f
                )
            }
        }
        nearbyDrivers.forEach { d ->
            Marker(
                state = markerAt(d.point.lat, d.point.lng),
                title = if (d.isEv) "Green EV" else "KG Taxi"
            )
        }
        val ride = activeRide
        if (ride != null && polyPoints.size >= 2) {
            // Real ride: live GPS position of the driver. Demo ride: position along the route.
            val pos = ride.driverPoint?.let { LatLng(it.lat, it.lng) }
                ?: interpolateLatLng(polyPoints, ride.progress.coerceIn(0f, 1f))
            Marker(
                state = markerAt(pos.latitude, pos.longitude),
                title = ride.driverName
            )
        }
    }
}

private fun interpolateLatLng(points: List<LatLng>, fraction: Float): LatLng {
    if (points.size < 2) return points.first()
    val scaled = fraction.coerceIn(0f, 1f) * (points.size - 1)
    val idx = scaled.toInt().coerceIn(0, points.size - 2)
    val localT = scaled - idx
    val a = points[idx]
    val b = points[idx + 1]
    return LatLng(a.latitude + (b.latitude - a.latitude) * localT, a.longitude + (b.longitude - a.longitude) * localT)
}

@Composable
internal fun markerAt(lat: Double, lng: Double): MarkerState = remember(lat, lng) { MarkerState(position = LatLng(lat, lng)) }
