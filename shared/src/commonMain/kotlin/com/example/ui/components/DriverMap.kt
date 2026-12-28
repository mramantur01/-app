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
    /** The order the driver is on, or the one being offered. */
    val target: DriverIncomingOrder?,
    val inTrip: Boolean,
    val showSurgeHeatmap: Boolean,
    val darkTheme: Boolean,
    val heat: List<GeoPoint>,
    val navLine: List<GeoPoint>,
    val homeLine: List<GeoPoint>,
    val home: GeoPoint?,
    /** The car during navigation. */
    val driverPos: GeoPoint?,
    /** Where the phone is. */
    val me: GeoPoint?,
    /** The map keeps this point in the middle. */
    val follow: GeoPoint?,
    /** Grows with every tap on "where am I". */
    val locateTick: Int,
    val locateZoom: Double,
    val modifier: Modifier
)

object DriverMap {
    /** The driver's Google map, when the app has a key for it. Without one the driver is on the free street map. */
    var google: (@Composable (DriverMapView) -> Unit)? = null
}

/** The height of the app's window. */
@Composable
internal fun windowHeight(): Dp = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
