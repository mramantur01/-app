package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.model.GeoPoint

/** One point drawn on the street map. */
data class OsmPin(val point: GeoPoint, val label: String, val color: Int, val title: String, val small: Boolean = false, val bubble: String? = null)

/** "My location" by turns: the first tap shows where you are, the next one comes close to the exact spot. */
fun locateZoom(taps: Int): Double = if (taps > 0 && taps % 2 == 0) 18.5 else 16.0

/**
 * The street map: pins, an optional route line and taps. Needs internet.
 * Android: the free OpenStreetMap tiles. iPhone: the phone's own Apple map.
 */
@Composable
expect fun OsmMapLayer(
    center: GeoPoint,
    centerKey: String,
    pins: List<OsmPin>,
    route: List<GeoPoint>,
    routeColor: Int,
    darkTheme: Boolean,
    fitTo: List<GeoPoint>,
    onTap: ((GeoPoint) -> Unit)?,
    modifier: Modifier = Modifier,
    zoom: Double = 13.5,
    /** The zoom used by [recenterTick]. */
    recenterZoom: Double = 16.0,
    /** Called when the user stops moving the map, with the point in the middle. */
    onCenterChanged: ((GeoPoint) -> Unit)? = null,
    /** Demand map: soft orange circles where passengers are waiting. */
    heat: List<GeoPoint> = emptyList(),
    /** Navigation: keep the map on this point (the driver) at street zoom. */
    follow: GeoPoint? = null,
    /** True when a card covers the lower part of the map, so the route is kept in the upper half. */
    bottomCovered: Boolean = true,
    /** Space under the map credit line, so a panel at the bottom does not hide it. */
    creditBottom: androidx.compose.ui.unit.Dp = 0.dp,
    /** Over the map there is a top row and a card of [creditBottom]: what matters stands between them (iPhone). */
    coveredTop: androidx.compose.ui.unit.Dp = 0.dp,
    /** A circle of this radius that stays in the middle of the screen (0 = none). The map zooms to show it. */
    centerRingKm: Int = 0,
    /** Each increase moves the map to [recenterTo] (the "my location" button). */
    recenterTick: Int = 0,
    /** The course that points to the top of the screen (null = north is up). */
    heading: Float? = null,
    recenterTo: GeoPoint? = null,
    /** A tap on a pin; without it the pin shows its name. */
    onPinClick: ((OsmPin) -> Unit)? = null,
    /** Called while the map moves; [onCenterChanged] follows when it stops. */
    onMoving: (() -> Unit)? = null
)

/** Map zoom at which a circle of this radius fills most of a phone screen. */
internal fun ringZoom(km: Int): Double = kotlin.math.log2(18_800.0 / km)
