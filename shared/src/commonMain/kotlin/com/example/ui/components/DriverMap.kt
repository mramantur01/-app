package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import com.example.data.model.DriverIncomingOrder
import com.example.data.model.GeoPoint
import com.example.data.model.KgCity

/** What the driver's map shows. */
class DriverMapView(
    val city: KgCity,
    /** The order with A and B, the home, the driver's own dot: the same marks as on the street map. */
    val pins: List<OsmPin>,
    val line: List<GeoPoint>,
    val lineColor: Int,
    /** The points that must be in view; empty when there is nothing to show. */
    val fitTo: List<GeoPoint>,
    val showSurgeHeatmap: Boolean,
    val darkTheme: Boolean,
    val heat: List<GeoPoint>,
    /** Where the phone is. */
    val me: GeoPoint?,
    /** The map keeps this point in the middle. */
    val follow: GeoPoint?,
    /** Grows with every tap on "where am I". */
    val locateTick: Int,
    val locateZoom: Double,
    /** What stands over the map: the top row with the turn, and the card below. */
    val coveredTop: androidx.compose.ui.unit.Dp,
    val coveredBottom: androidx.compose.ui.unit.Dp,
    val modifier: Modifier
)

object DriverMap {
    /** The driver's Google map, when the app has a key for it. Without one the driver is on the free street map. */
    var google: (@Composable (DriverMapView) -> Unit)? = null
}

/** The height of the app's window. */
@Composable
internal fun windowHeight(): Dp = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
