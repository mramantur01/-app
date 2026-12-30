package com.example.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import com.example.data.model.activeSurgeZones
import com.example.ui.theme.UberPurple
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.*

/** The driver's map on Google Maps. */
@Composable
internal fun GoogleDriverMap(view: DriverMapView) = with(view) {
    val camState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng(city.center.lat, city.center.lng), 13.5f)
    }
    LaunchedEffect(city.name) {
        if (fitTo.isEmpty() && follow == null) camState.position = CameraPosition.fromLatLngZoom(LatLng(city.center.lat, city.center.lng), 13.5f)
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    // On a low phone the card may leave almost nothing: the map keeps a little room anyway.
    val freeHeight = size.height / density - coveredTop.value - coveredBottom.value
    // The whole order (A and B) in view when it appears, in the free part of the map.
    LaunchedEffect(fitTo, size, coveredTop, coveredBottom, follow == null) {
        if (follow != null || fitTo.size < 2) return@LaunchedEffect
        val stand = standFor(fitTo, size.width / density, freeHeight, side = 40f, top = 54f, bottom = 16f) ?: return@LaunchedEffect
        camState.animate(CameraUpdateFactory.newLatLngZoom(LatLng(stand.center.lat, stand.center.lng), stand.zoom.toFloat()), 600)
    }
    // The "my location" button: first tap finds the phone, the second zooms in.
    LaunchedEffect(locateTick) {
        val p = me
        if (locateTick > 0 && p != null) {
            camState.animate(CameraUpdateFactory.newLatLngZoom(LatLng(p.lat, p.lng), locateZoom.toFloat()), 700)
        }
    }
    // Navigation: the map stays on the driver.
    LaunchedEffect(follow, coveredTop, coveredBottom) {
        val p = follow ?: return@LaunchedEffect
        camState.animate(CameraUpdateFactory.newLatLngZoom(LatLng(p.lat, p.lng), 17f), 600)
    }
    GoogleMap(
        modifier = modifier.onSizeChanged { size = it },
        cameraPositionState = camState,
        // What stands over the map: its middle and Google's name are in the part that is seen.
        contentPadding = if (freeHeight > 60f) PaddingValues(top = coveredTop, bottom = coveredBottom) else PaddingValues(bottom = coveredBottom),
        properties = MapProperties(isTrafficEnabled = true, mapStyleOptions = googleMapStyle(darkTheme)),
        uiSettings = MapUiSettings(zoomControlsEnabled = false, compassEnabled = false, mapToolbarEnabled = false)
    ) {
        if (showSurgeHeatmap) {
            city.activeSurgeZones.forEach { z ->
                Circle(
                    center = LatLng(z.center.lat, z.center.lng),
                    radius = z.radiusKm * 750.0,
                    fillColor = UberPurple.copy(alpha = 0.24f),
                    strokeColor = UberPurple,
                    strokeWidth = 2f
                )
            }
        }
        heat.forEach { h ->
            Circle(
                center = LatLng(h.lat, h.lng),
                radius = 350.0,
                fillColor = Color(0xFFFF9800).copy(alpha = 0.22f),
                strokeColor = Color.Transparent,
                strokeWidth = 0f
            )
        }
        if (line.size >= 2) Polyline(points = line.map { LatLng(it.lat, it.lng) }, color = Color(lineColor), width = 14f)
        pins.forEachIndexed { i, pin -> GooglePin(context, pin, i) }
    }
}
