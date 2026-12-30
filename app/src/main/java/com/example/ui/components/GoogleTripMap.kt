package com.example.ui.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.model.GeoPoint
import com.example.data.model.MapLayerStyle
import com.example.data.model.activeSurgeZones
import com.example.ui.theme.UberAmber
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
    val context = androidx.compose.ui.platform.LocalContext.current
    // The whole trip in view, later the car and where it goes.
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    // Above the car there is a label with its street and minutes, below on the left the length of the trip.
    val label = pins.any { it.bubble != null }
    LaunchedEffect(fitTo, size, label) {
        if (fitTo.size < 2) return@LaunchedEffect
        val stand = standFor(
            fitTo, size.width / density, size.height / density - TRIP_LENGTH_ROOM,
            side = if (label) 96f else 48f, top = if (label) 88f else 58f, bottom = 8f
        ) ?: return@LaunchedEffect
        cameraState.animate(
            com.google.android.gms.maps.CameraUpdateFactory.newLatLngZoom(LatLng(stand.center.lat, stand.center.lng), stand.zoom.toFloat()), 600
        )
    }
    // The "my location" button: the first tap finds the phone, the second comes closer.
    LaunchedEffect(recenterTick) {
        if (recenterTick > 0) cameraState.animate(
            com.google.android.gms.maps.CameraUpdateFactory.newLatLngZoom(LatLng(recenterTo.lat, recenterTo.lng), recenterZoom.toFloat()), 700
        )
    }

    GoogleMap(
        modifier = Modifier.fillMaxSize().onSizeChanged { size = it },
        cameraPositionState = cameraState,
        // Google's name must be seen: it stands above the length of the trip.
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = TRIP_LENGTH_ROOM.dp),
        properties = MapProperties(
            isTrafficEnabled = showTrafficOverlay,
            mapType = if (mapLayerStyle == MapLayerStyle.SATELLITE) MapType.HYBRID else MapType.NORMAL,
            mapStyleOptions = googleMapStyle(com.example.ui.theme.isAppDark() && mapLayerStyle != MapLayerStyle.SATELLITE)
        ),
        uiSettings = MapUiSettings(zoomControlsEnabled = false, myLocationButtonEnabled = false, compassEnabled = false, mapToolbarEnabled = false),
        onMapClick = { latLng -> onTapMapPoint(GeoPoint(latLng.latitude, latLng.longitude)) }
    ) {
        if (route.size >= 2) Polyline(points = route.map { LatLng(it.lat, it.lng) }, color = Color(0xFF0097A7), width = 14f)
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
        pins.forEachIndexed { i, pin -> GooglePin(context, pin, i) }
    }
}

/** A mark of the street map on Google's map. */
@Composable
internal fun GooglePin(context: android.content.Context, pin: OsmPin, order: Int) {
    val icon = remember(pin.color, pin.label, pin.small, pin.bubble) {
        com.google.android.gms.maps.model.BitmapDescriptorFactory.fromBitmap(pinPicture(context, pin).bitmap)
    }
    Marker(
        state = remember(pin.point) { MarkerState(position = LatLng(pin.point.lat, pin.point.lng)) },
        title = pin.title,
        icon = icon,
        anchor = androidx.compose.ui.geometry.Offset(0.5f, if (pin.small) 0.5f else 1f),
        zIndex = order.toFloat()
    )
}
