package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.data.model.GeoPoint
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

/** One point drawn on the street map. */
data class OsmPin(val point: GeoPoint, val label: String, val color: Int, val title: String, val small: Boolean = false, val bubble: String? = null)

/** "My location" by turns: the first tap shows where you are, the next one comes close to the exact spot. */
fun locateZoom(taps: Int): Double = if (taps > 0 && taps % 2 == 0) 18.5 else 16.0

/**
 * Free real street map (OpenStreetMap) used when there is no Google Maps key.
 * Shows pins, an optional route line and handles taps. Needs internet for tiles.
 */
@Composable
fun OsmMapLayer(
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
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val tapHandler by rememberUpdatedState(onTap)
    val pinHandler by rememberUpdatedState(onPinClick)

    val mapView = remember {
        setUpMaps(context)
        MapView(context).apply {
            setTileSource(mapTiles(darkTheme))
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            minZoomLevel = 6.0
            maxZoomLevel = 19.0
            controller.setZoom(zoom)
            controller.setCenter(org.osmdroid.util.GeoPoint(center.lat, center.lng))
        }
    }
    val eventsOverlay = remember {
        MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: org.osmdroid.util.GeoPoint): Boolean {
                val h = tapHandler ?: return false
                h(GeoPoint(p.latitude, p.longitude))
                return true
            }

            override fun longPressHelper(p: org.osmdroid.util.GeoPoint): Boolean = false
        })
    }

    val centerHandler by rememberUpdatedState(onCenterChanged)
    val movingHandler by rememberUpdatedState(onMoving)
    DisposableEffect(mapView) {
        // Two fingers move the middle of the map as well: a zoom counts like a move.
        fun listener(tell: () -> Unit) = object : org.osmdroid.events.MapListener {
            override fun onScroll(event: org.osmdroid.events.ScrollEvent?): Boolean { tell(); return false }
            override fun onZoom(event: org.osmdroid.events.ZoomEvent?): Boolean { tell(); return false }
        }
        val moves = listener { movingHandler?.invoke() }
        val stops = org.osmdroid.events.DelayedMapListener(listener {
            val c = mapView.mapCenter
            centerHandler?.invoke(GeoPoint(c.latitude, c.longitude))
        }, 250)
        mapView.addMapListener(moves)
        mapView.addMapListener(stops)
        onDispose { mapView.removeMapListener(moves); mapView.removeMapListener(stops) }
    }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    LaunchedEffect(centerKey) {
        // With a route to show, the fit below decides the view; do not jump to the city center.
        if (fitTo.size < 2) mapView.controller.animateTo(org.osmdroid.util.GeoPoint(center.lat, center.lng), zoom, 600L)
    }
    LaunchedEffect(centerRingKm) {
        if (centerRingKm > 0) mapView.controller.zoomTo(ringZoom(centerRingKm), 400L)
    }
    LaunchedEffect(heading) {
        mapView.mapOrientation = heading?.let { (360f - it) % 360f } ?: 0f
    }
    LaunchedEffect(recenterTick) {
        val p = recenterTo
        if (recenterTick > 0 && p != null) mapView.controller.animateTo(org.osmdroid.util.GeoPoint(p.lat, p.lng), recenterZoom, 700L)
    }
    LaunchedEffect(follow) {
        val f = follow ?: return@LaunchedEffect
        mapView.controller.animateTo(org.osmdroid.util.GeoPoint(f.lat, f.lng), 16.5, 700L)
    }
    LaunchedEffect(fitTo) {
        if (follow != null) return@LaunchedEffect
        if (fitTo.size >= 2) {
            val lats = fitTo.map { it.lat }
            val lngs = fitTo.map { it.lng }
            val margin = 0.004
            // The bottom part of the screen is covered by the order card: keep the route in the upper half.
            val span = (lats.max() - lats.min()).coerceAtLeast(0.005)
            val covered = if (bottomCovered) span * 1.1 else 0.0
            val box = BoundingBox(lats.max() + margin, lngs.max() + margin, lats.min() - margin - covered, lngs.min() - margin)
            val pad = ((if (bottomCovered) 64 else 52) * mapView.resources.displayMetrics.density).toInt()
            // The map may not be laid out yet: fit after the first layout, otherwise right away.
            if (mapView.width > 0 && mapView.height > 0) {
                mapView.post { mapView.showWhole(box, pad) }
            } else {
                mapView.addOnFirstLayoutListener { _, _, _, _, _ -> mapView.showWhole(box, pad) }
            }
            // After the search the map is still growing back: the route is fitted again as it grows.
            var height = mapView.height
            repeat(12) {
                kotlinx.coroutines.delay(100)
                if (mapView.height != height) { height = mapView.height; mapView.showWhole(box, pad) }
            }
        }
    }

    // Rebuild the overlays only when their inputs change; recomposition alone must not redo them (it caused jank and ANR).
    val overlayInputs = listOf<Any?>(route, pins, heat, darkTheme, routeColor, creditBottom, centerRingKm)
    val overlayHolder = remember { OverlayHolder() }
    AndroidView(
        factory = { mapView },
        // The map view must not draw over the header above it.
        modifier = modifier.clipToBounds(),
        update = { mv ->
            if (overlayHolder.last == overlayInputs) return@AndroidView
            overlayHolder.last = overlayInputs
            mv.overlays.clear()
            mv.overlays.add(eventsOverlay)
            // Mapbox has its own dark style; the plain OpenStreetMap tiles are darkened by inverting colours.
            if (hasMapbox) {
                if (mv.tileProvider.tileSource.name() != mapTiles(darkTheme).name()) mv.setTileSource(mapTiles(darkTheme))
                mv.overlayManager.tilesOverlay.setColorFilter(null)
            } else {
                mv.overlayManager.tilesOverlay.setColorFilter(if (darkTheme) DARK_TILES else android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix()))
            }
            heat.forEach { h ->
                val circle = org.osmdroid.views.overlay.Polygon(mv).apply {
                    points = org.osmdroid.views.overlay.Polygon.pointsAsCircle(org.osmdroid.util.GeoPoint(h.lat, h.lng), 450.0)
                    fillPaint.color = 0x40FF6D00
                    outlinePaint.color = 0x80FF6D00.toInt()
                    outlinePaint.strokeWidth = 2f
                    setOnClickListener { _, _, _ -> false }
                }
                mv.overlays.add(circle)
            }
            if (route.size >= 2) {
                val line = Polyline(mv).apply {
                    setPoints(route.map { org.osmdroid.util.GeoPoint(it.lat, it.lng) })
                    outlinePaint.color = routeColor
                    outlinePaint.strokeWidth = 12f
                    outlinePaint.strokeCap = Paint.Cap.ROUND
                    isEnabled = true
                    setOnClickListener { _, _, _ -> false }
                }
                mv.overlays.add(line)
            }
            pins.forEach { pin ->
                val m = Marker(mv).apply {
                    position = org.osmdroid.util.GeoPoint(pin.point.lat, pin.point.lng)
                    icon = pinPicture(mv.context, pin)
                    setAnchor(Marker.ANCHOR_CENTER, if (pin.small) Marker.ANCHOR_CENTER else Marker.ANCHOR_BOTTOM)
                    title = pin.title
                    setOnMarkerClickListener { marker, _ -> pinHandler?.invoke(pin) ?: marker.showInfoWindow(); true }
                }
                mv.overlays.add(m)
            }
            if (centerRingKm > 0) mv.overlays.add(CenterRing(centerRingKm * 1000f))
            if (hasMapbox) mv.overlays.add(RussianCityLabels(darkTheme, mv.resources.displayMetrics.density))
            mv.overlays.add(CopyrightOverlay(mv.context).apply {
                // The credit must stay readable on the dark map too.
                if (darkTheme) setTextColor(0xFFE0E0E0.toInt())
                setOffset(10, 10 + (creditBottom.value * mv.resources.displayMetrics.density).toInt())
            })
            mv.invalidate()
        }
    )
}

/**
 * Mapbox raster tiles have English labels (Bishkek); the owner chose to keep them. false = OpenStreetMap tiles,
 * which show local Russian/Kyrgyz names (Бишкек).
 */
/**
 * Night map from the plain OpenStreetMap tiles: colours are inverted, then the hue is turned back half a circle,
 * so parks stay green and water blue on a dark grey map (a bare inversion made them pink and purple).
 */
private val DARK_TILES: android.graphics.ColorFilter by lazy {
    val m = android.graphics.ColorMatrix(floatArrayOf(
        -1f, 0f, 0f, 0f, 255f,
        0f, -1f, 0f, 0f, 255f,
        0f, 0f, -1f, 0f, 255f,
        0f, 0f, 0f, 1f, 0f
    ))
    m.postConcat(android.graphics.ColorMatrix(floatArrayOf(
        -0.574f, 1.430f, 0.144f, 0f, 0f,
        0.426f, 0.430f, 0.144f, 0f, 0f,
        0.426f, 1.430f, -0.856f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    )))
    m.postConcat(android.graphics.ColorMatrix().apply { setSaturation(0.55f) })
    android.graphics.ColorMatrixColorFilter(m)
}

private const val USE_MAPBOX_TILES = false
private val hasMapbox = USE_MAPBOX_TILES && com.example.BuildConfig.MAPBOX_TOKEN.startsWith("pk.")

/** Mapbox street map (light or dark) when a token is set, otherwise the free OpenStreetMap tiles. */
private fun mapTiles(dark: Boolean): org.osmdroid.tileprovider.tilesource.ITileSource {
    if (!hasMapbox) return TileSourceFactory.MAPNIK
    val style = if (dark) "dark-v11" else "streets-v12"
    return object : org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase(
        "Mapbox-$style", 0, 19, 256, ".png", arrayOf("https://api.mapbox.com/styles/v1/mapbox/$style/tiles/256/"),
        "© Mapbox © OpenStreetMap"
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String =
            baseUrl + org.osmdroid.util.MapTileIndex.getZoom(pMapTileIndex) + "/" + org.osmdroid.util.MapTileIndex.getX(pMapTileIndex) +
                "/" + org.osmdroid.util.MapTileIndex.getY(pMapTileIndex) + "@2x?access_token=" + com.example.BuildConfig.MAPBOX_TOKEN
    }
}

/** The picture of a mark: the same on the street map and on Google's. */
fun pinPicture(context: Context, pin: OsmPin): BitmapDrawable =
    pinIcon(context, pin.color, pin.label, pin.small).let { base -> pin.bubble?.let { withBubble(context, base, it) } ?: base }

/** Round pin with a letter (A, B, 1, 2…) or a small dot for cars. */
private fun pinIcon(context: Context, color: Int, label: String, small: Boolean): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val size = ((if (small) 22 else 36) * density).toInt()
    val tail = if (small) 0 else (10 * density).toInt()
    val bmp = Bitmap.createBitmap(size, size + tail, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val r = size / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    if (!small) {
        paint.color = color
        val path = android.graphics.Path().apply {
            moveTo(r - r * 0.45f, r + r * 0.6f)
            lineTo(r, (size + tail).toFloat())
            lineTo(r + r * 0.45f, r + r * 0.6f)
            close()
        }
        c.drawPath(path, paint)
    }
    paint.color = android.graphics.Color.WHITE
    c.drawCircle(r, r, r, paint)
    paint.color = color
    c.drawCircle(r, r, r - 3 * density, paint)
    if (label.isNotEmpty()) {
        paint.color = android.graphics.Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = r * (if (label.length > 1) 0.8f else 1.0f)
        val y = r - (paint.descent() + paint.ascent()) / 2
        c.drawText(label, r, y, paint)
    }
    return BitmapDrawable(context.resources, bmp)
}

/** A white label ("12 мин") above a pin; the pin tip stays at the bottom middle. */
private fun withBubble(context: Context, pin: BitmapDrawable, text: String): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textSize = 14 * density
        textAlign = Paint.Align.CENTER
    }
    val padX = 10 * density
    val height = 26 * density
    val gap = 4 * density
    val width = maxOf(paint.measureText(text) + padX * 2, pin.bitmap.width.toFloat())
    val bmp = Bitmap.createBitmap(width.toInt(), (height + gap).toInt() + pin.bitmap.height, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    paint.color = android.graphics.Color.WHITE
    c.drawRoundRect(0f, 0f, width, height, height / 2, height / 2, paint)
    paint.color = android.graphics.Color.rgb(0x1F, 0x2D, 0x30)
    c.drawText(text, width / 2, height / 2 - (paint.descent() + paint.ascent()) / 2, paint)
    c.drawBitmap(pin.bitmap, (width - pin.bitmap.width) / 2, height + gap, null)
    return BitmapDrawable(context.resources, bmp)
}

/** Map zoom at which a circle of this radius fills most of a phone screen. */
internal fun ringZoom(km: Int): Double = kotlin.math.log2(18_800.0 / km)

private class CenterRing(private val meters: Float) : org.osmdroid.views.overlay.Overlay() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2E2F7A5B }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2F7A5B.toInt(); style = Paint.Style.STROKE; strokeWidth = 6f }
    override fun draw(canvas: Canvas, projection: org.osmdroid.views.Projection) {
        val r = projection.metersToPixels(meters)
        val x = projection.intrinsicScreenRect.exactCenterX()
        val y = projection.intrinsicScreenRect.exactCenterY()
        canvas.drawCircle(x, y, r, fill)
        canvas.drawCircle(x, y, r, line)
    }
}

/**
 * Mapbox tiles print English city names on the far zoom (Bishkek). On that zoom we cover them with
 * Russian names (Бишкек); close up the street names are already local, so nothing is drawn.
 */
private class RussianCityLabels(private val dark: Boolean, private val density: Float) : org.osmdroid.views.overlay.Overlay() {
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textSize = 13 * density
        textAlign = Paint.Align.CENTER
        color = if (dark) 0xFFE6F2F3.toInt() else 0xFF1F2D30.toInt()
    }
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dark) 0xFF111B1C.toInt() else 0xFFF3F0E9.toInt() }
    override fun draw(canvas: Canvas, projection: org.osmdroid.views.Projection) {
        val zoom = projection.zoomLevel
        if (zoom > 12.5 || zoom < 6) return
        val pt = android.graphics.Point()
        for (c in com.example.data.model.KgGeoCatalog.cities) {
            projection.toPixels(org.osmdroid.util.GeoPoint(c.center.lat, c.center.lng), pt)
            val w = text.measureText(c.name) + 12 * density
            val h = 20 * density
            canvas.drawRoundRect(pt.x - w / 2, pt.y - h / 2, pt.x + w / 2, pt.y + h / 2, h / 2, h / 2, bg)
            canvas.drawText(c.name, pt.x.toFloat(), pt.y - (text.descent() + text.ascent()) / 2, text)
        }
    }
}

/** The map library looks through the phone's storage when set up: once is enough. */
private var mapsSetUp = false

private fun setUpMaps(context: Context) {
    if (mapsSetUp) return
    mapsSetUp = true
    Configuration.getInstance().apply {
        load(context.applicationContext, context.getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
        userAgentValue = context.packageName
    }
}

/** Remembers the last inputs the map overlays were built from. */
private class OverlayHolder {
    var last: Any? = null
}

/**
 * Shows the whole [box] with [margin] pixels around it. On a low map the margins take half of it at most: when they leave
 * nothing, osmdroid counts the zoom for ever and the app stops answering.
 */
fun org.osmdroid.views.MapView.showWhole(box: BoundingBox, margin: Int) {
    if (width <= 0 || height <= 0) return
    runCatching { zoomToBoundingBox(box, false, minOf(margin, width / 4, height / 4)) }
}
