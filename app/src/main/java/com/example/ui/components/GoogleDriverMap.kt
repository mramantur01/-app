package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.example.data.model.activeSurgeZones
import com.example.i18n.t
import com.example.ui.theme.UberGreen
import com.example.ui.theme.UberPurple
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.*

/** The driver's map on Google Maps. */
@Composable
internal fun GoogleDriverMap(view: DriverMapView) = with(view) {
    val camState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng(city.center.lat, city.center.lng), 13.5f)
    }
    LaunchedEffect(city.name) {
        camState.position = CameraPosition.fromLatLngZoom(LatLng(city.center.lat, city.center.lng), 13.5f)
    }
    var loaded by remember { mutableStateOf(false) }
    // The whole order (A and B) in view when it appears.
    LaunchedEffect(target?.id, loaded) {
        val o = target ?: return@LaunchedEffect
        if (!loaded) return@LaunchedEffect
        val box = LatLngBounds.builder()
            .include(LatLng(o.pickupPoint.lat, o.pickupPoint.lng))
            .include(LatLng(o.dropoffPoint.lat, o.dropoffPoint.lng)).build()
        try { camState.animate(CameraUpdateFactory.newLatLngBounds(box, 160)) } catch (_: Exception) { }
    }
    // The "my location" button: first tap finds the phone, the second zooms in.
    LaunchedEffect(locateTick) {
        val p = me
        if (locateTick > 0 && p != null) {
            camState.animate(CameraUpdateFactory.newLatLngZoom(LatLng(p.lat, p.lng), locateZoom.toFloat()), 700)
        }
    }
    // Navigation: the map stays on the driver.
    LaunchedEffect(follow) {
        val p = follow ?: return@LaunchedEffect
        camState.animate(CameraUpdateFactory.newLatLngZoom(LatLng(p.lat, p.lng), 17f), 600)
    }
    GoogleMap(
        modifier = modifier,
        cameraPositionState = camState,
        properties = MapProperties(isTrafficEnabled = true, mapStyleOptions = googleMapStyle(darkTheme)),
        uiSettings = MapUiSettings(zoomControlsEnabled = false, compassEnabled = false, mapToolbarEnabled = false),
        onMapLoaded = { loaded = true }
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
        val target = target
        val home = home
        val showHome = target == null && homeLine.size >= 2
        val line = if (navLine.size >= 2) navLine
            else if (target != null) listOf(target.pickupPoint, target.dropoffPoint)
            else homeLine
        if (line.size >= 2) {
            Polyline(
                points = line.map { LatLng(it.lat, it.lng) },
                color = if (inTrip) UberGreen else if (showHome) Color(0xFF2F7A5B) else Color(0xFF0097A7),
                width = 14f
            )
        }
        if (target != null) {
            Marker(
                state = markerAt(target.pickupPoint.lat, target.pickupPoint.lng),
                title = t("Подача: ${target.pickupAddress}", "Отургузуу: ${target.pickupAddress}"),
                icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_CYAN)
            )
            Marker(
                state = markerAt(target.dropoffPoint.lat, target.dropoffPoint.lng),
                title = t("Куда: ${target.dropoffAddress}", "Кайда: ${target.dropoffAddress}")
            )
        } else if (home != null) {
            Marker(
                state = markerAt(home.lat, home.lng),
                title = t("Дом", "Үй"),
                icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN)
            )
        }
        // The driver's own dot.
        (driverPos ?: me)?.let { d ->
            Circle(center = LatLng(d.lat, d.lng), radius = 14.0, fillColor = Color(0xFF2962FF), strokeColor = Color.White, strokeWidth = 4f, zIndex = 2f)
        }
    }
}
