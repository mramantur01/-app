@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitView
import com.example.data.model.GeoPoint
import com.example.data.model.KgGeoCatalog
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.ObjCSignatureOverride
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGPointMake
import platform.CoreGraphics.CGRectMake
import platform.CoreLocation.CLLocationCoordinate2D
import platform.CoreLocation.CLLocationCoordinate2DMake
import platform.Foundation.NSSelectorFromString
import platform.MapKit.MKAnnotationProtocol
import platform.MapKit.MKAnnotationView
import platform.MapKit.MKCircle
import platform.MapKit.MKCircleRenderer
import platform.MapKit.MKCoordinateRegionMake
import platform.MapKit.MKCoordinateSpanMake
import platform.MapKit.MKMapView
import platform.MapKit.MKMapViewDelegateProtocol
import platform.MapKit.MKMarkerAnnotationView
import platform.MapKit.MKOverlayProtocol
import platform.MapKit.MKOverlayRenderer
import platform.MapKit.MKPointAnnotation
import platform.MapKit.MKPolyline
import platform.MapKit.MKPolylineRenderer
import platform.MapKit.addOverlay
import platform.MapKit.overlays
import platform.MapKit.removeOverlays
import platform.UIKit.NSTextAlignmentCenter
import platform.UIKit.UIColor
import platform.UIKit.UIEdgeInsetsMake
import platform.UIKit.UIFont
import platform.UIKit.UILabel
import platform.UIKit.UITapGestureRecognizer
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIView
import platform.darwin.NSObject
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

private fun GeoPoint.native(): CValue<CLLocationCoordinate2D> = CLLocationCoordinate2DMake(lat, lng)

/** 0xAARRGGBB, as everywhere in the app. */
private fun uiColor(argb: Int): UIColor = UIColor.colorWithRed(
    red = ((argb shr 16) and 0xFF) / 255.0, green = ((argb shr 8) and 0xFF) / 255.0, blue = (argb and 0xFF) / 255.0, alpha = ((argb ushr 24) and 0xFF) / 255.0
)

/** [above] is the place among the marks, from 0 to 1: of two on one spot the later one lies on top, as on Android. */
private class PinNote(val pin: OsmPin, val above: Float) : MKPointAnnotation()

/** Apple's map that tells when it has got its size on the screen. */
private class SizedMap : MKMapView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)) {
    var sized = false
    var onSized: (() -> Unit)? = null

    override fun layoutSubviews() {
        super.layoutSubviews()
        if (sized || bounds.useContents { size.width < 1.0 || size.height < 1.0 }) return
        sized = true
        onSized?.invoke()
    }
}

/** Apple's map and everything it reports back. */
private class AppleMap : NSObject(), MKMapViewDelegateProtocol {
    val view = SizedMap()
    /** A map without a size forgets the place it is given and stays in the ocean at 0, 0: the last place asked for waits here. */
    private var waiting: ((animated: Boolean) -> Unit)? = null
    private var heading = 0.0
    var onTap: ((GeoPoint) -> Unit)? = null
    var onPin: ((OsmPin) -> Unit)? = null
    var onCenter: ((GeoPoint) -> Unit)? = null
    var onMoving: (() -> Unit)? = null
    var routeColor = 0
    /** How many metres one point of the screen covers now: for the ring in the middle. */
    var metersPerPoint by mutableDoubleStateOf(0.0)

    init {
        view.delegate = this
        view.showsCompass = false
        view.pitchEnabled = false
        view.insetsLayoutMarginsFromSafeArea = false
        view.addGestureRecognizer(UITapGestureRecognizer(target = this, action = NSSelectorFromString("tapped:")))
        view.onSized = {
            waiting?.invoke(false)
            waiting = null
            turn(heading.toFloat())
        }
    }

    private fun move(animated: Boolean, go: (animated: Boolean) -> Unit) {
        if (view.sized) go(animated) else waiting = go
    }

    @ObjCAction
    fun tapped(finger: UITapGestureRecognizer) {
        val at = finger.locationInView(view)
        // A tap on a pin belongs to the pin.
        var under: UIView? = view.hitTest(at, withEvent = null)
        while (under != null) { if (under is MKAnnotationView) return; under = under.superview }
        view.convertPoint(at, toCoordinateFromView = view).useContents { onTap?.invoke(GeoPoint(latitude, longitude)) }
    }

    /** [zoom] as in the street map tiles: each step is twice as close. */
    fun show(center: GeoPoint, zoom: Double, animated: Boolean) = move(animated) { stand(center, zoom, it) }

    /** The part of the map under a card. Apple's name on the map must stay visible above it. */
    fun cardBelow(height: Float) = view.setLayoutMargins(UIEdgeInsetsMake(0.0, 8.0, height.toDouble(), 8.0))

    /**
     * [center] comes to the middle of the whole map, one point of the screen is one point of the tiles of [zoom].
     * Apple fits a region into the part inside the map's margins, so the region is given for that part.
     */
    private fun stand(center: GeoPoint, zoom: Double, smoothly: Boolean) {
        val (w, h) = view.bounds.useContents { size.width to size.height }
        val (wide, high, lower) = view.layoutMargins.useContents { Triple(w - left - right, h - top - bottom, (top - bottom) / 2) }
        if (wide < 1 || high < 1) return
        val world = 256 * 2.0.pow(zoom)
        val y = 0.5 - ln(tan(PI / 4 + center.lat * PI / 360)) / (2 * PI) + lower / world
        val middle = GeoPoint(atan(sinh(PI * (1 - 2 * y))) * 180 / PI, center.lng)
        val lng = 360.0 * wide / world
        val lat = 360.0 * high / world * cos(middle.lat * PI / 180)
        view.setRegion(MKCoordinateRegionMake(middle.native(), MKCoordinateSpanMake(lat.coerceAtMost(120.0), lng.coerceAtMost(300.0))), smoothly)
    }

    /** The place at this height of the screen, in the middle of the map from side to side; not Apple's region, which knows only the part inside the margins. */
    private fun placeAt(share: Double): GeoPoint {
        val (w, h) = view.bounds.useContents { size.width to size.height }
        return view.convertPoint(CGPointMake(w / 2, h * share), toCoordinateFromView = view).useContents { GeoPoint(latitude, longitude) }
    }

    /** What stands over the map, above and below: everything is shown between them. */
    var above = 0f
    var below = 0f

    /** All points in view; [label] is the street and the minutes above the car. */
    fun fit(points: List<GeoPoint>, label: Boolean) = move(animated = false) {
        val (w, h) = view.bounds.useContents { size.width.toFloat() to size.height.toFloat() }
        val free = above > 0f
        standFor(
            points, w, h, side = if (label) 96f else 48f,
            top = above + if (label) 88f else 58f, bottom = below + if (free) 16f else 58f
        )?.let { stand(it.center, it.zoom, false) }
    }

    /** The point in the middle of the free part of the map. */
    fun showFree(point: GeoPoint, zoom: Double) = move(animated = true) {
        val (w, h) = view.bounds.useContents { size.width.toFloat() to size.height.toFloat() }
        standFor(listOf(point), w, h, side = 0f, top = above, bottom = below, closest = zoom)?.let { s -> stand(s.center, s.zoom, it) }
    }

    fun turn(to: Float?) {
        heading = (to ?: 0f).toDouble()
        // Without a need the camera is not touched: that would stop the map on its way to a new place.
        if (!view.sized || kotlin.math.abs(view.camera.heading - heading) < 0.5) return
        val camera = view.camera.copy() as platform.MapKit.MKMapCamera
        camera.heading = heading
        view.setCamera(camera, animated = true)
    }

    fun draw(pins: List<OsmPin>, route: List<GeoPoint>, heat: List<GeoPoint>) {
        view.removeAnnotations(view.annotations)
        view.removeOverlays(view.overlays)
        heat.forEach { view.addOverlay(MKCircle.circleWithCenterCoordinate(it.native(), radius = 450.0)) }
        if (route.size >= 2) memScoped {
            val points = allocArray<CLLocationCoordinate2D>(route.size)
            route.forEachIndexed { i, p -> points[i].latitude = p.lat; points[i].longitude = p.lng }
            view.addOverlay(MKPolyline.polylineWithCoordinates(points, count = route.size.toULong()))
        }
        pins.forEachIndexed { i, p -> view.addAnnotation(PinNote(p, above = i.toFloat() / pins.size).apply { setCoordinate(p.point.native()); setTitle(p.title) }) }
    }

    override fun mapView(mapView: MKMapView, viewForAnnotation: MKAnnotationProtocol): MKAnnotationView? {
        val note = viewForAnnotation as? PinNote ?: return null
        val pin = note.pin
        val mark = if (pin.small) MKAnnotationView(viewForAnnotation, reuseIdentifier = null).apply {
            setFrame(CGRectMake(0.0, 0.0, 22.0, 22.0))
            backgroundColor = uiColor(pin.color)
            layer.cornerRadius = 11.0
            layer.borderWidth = 3.0
            layer.borderColor = UIColor.whiteColor.CGColor
        } else MKMarkerAnnotationView(viewForAnnotation, reuseIdentifier = null).apply {
            markerTintColor = uiColor(pin.color)
            glyphText = pin.label
            displayPriority = platform.MapKit.MKFeatureDisplayPriorityRequired
            titleVisibility = platform.MapKit.MKFeatureVisibility.MKFeatureVisibilityHidden
        }
        // Apple's usual mark has 500, a chosen one 1000.
        mark.zPriority = 500f + 400f * note.above
        mark.canShowCallout = onPin == null
        pin.bubble?.let { mark.addSubview(bubble(it, mark)) }
        return mark
    }

    /** A white label ("12 мин") above a pin. */
    private fun bubble(text: String, over: UIView): UIView {
        val label = UILabel().apply {
            this.text = text
            font = UIFont.boldSystemFontOfSize(14.0)
            textAlignment = NSTextAlignmentCenter
            textColor = UIColor.colorWithRed(0.12, 0.18, 0.19, 1.0)
            backgroundColor = UIColor.whiteColor
            layer.cornerRadius = 13.0
            clipsToBounds = true
        }
        val width = label.intrinsicContentSize.useContents { width } + 20
        val middle = over.bounds.useContents { size.width } / 2
        label.setFrame(CGRectMake(middle - width / 2, -44.0, width, 26.0))
        return label
    }

    override fun mapView(mapView: MKMapView, rendererForOverlay: MKOverlayProtocol): MKOverlayRenderer = when (rendererForOverlay) {
        is MKPolyline -> MKPolylineRenderer(rendererForOverlay).apply {
            strokeColor = uiColor(routeColor)
            lineWidth = 5.0
            lineCap = platform.CoreGraphics.CGLineCap.kCGLineCapRound
        }
        is MKCircle -> MKCircleRenderer(rendererForOverlay).apply {
            fillColor = uiColor(0x40FF6D00)
            strokeColor = uiColor(0x80FF6D00.toInt())
            lineWidth = 1.0
        }
        else -> MKOverlayRenderer(rendererForOverlay)
    }

    override fun mapView(mapView: MKMapView, didSelectAnnotationView: MKAnnotationView) {
        val pin = (didSelectAnnotationView.annotation as? PinNote)?.pin ?: return
        val tell = onPin ?: return
        mapView.deselectAnnotation(didSelectAnnotationView.annotation, animated = false)
        tell(pin)
    }

    @ObjCSignatureOverride
    override fun mapView(mapView: MKMapView, regionWillChangeAnimated: Boolean) {
        if (view.sized) onMoving?.invoke()
    }

    @ObjCSignatureOverride
    override fun mapView(mapView: MKMapView, regionDidChangeAnimated: Boolean) {
        if (!view.sized) return
        val height = view.bounds.useContents { size.height }
        if (height > 1.0) metersPerPoint = KgGeoCatalog.straightKm(placeAt(0.25), placeAt(0.75)) * 1000 / (height / 2)
        onCenter?.invoke(placeAt(0.5))
    }
}

@Composable
actual fun OsmMapLayer(
    center: GeoPoint,
    centerKey: String,
    pins: List<OsmPin>,
    route: List<GeoPoint>,
    routeColor: Int,
    darkTheme: Boolean,
    fitTo: List<GeoPoint>,
    onTap: ((GeoPoint) -> Unit)?,
    modifier: Modifier,
    zoom: Double,
    recenterZoom: Double,
    onCenterChanged: ((GeoPoint) -> Unit)?,
    heat: List<GeoPoint>,
    follow: GeoPoint?,
    bottomCovered: Boolean,
    creditBottom: Dp,
    coveredTop: Dp,
    centerRingKm: Int,
    recenterTick: Int,
    heading: Float?,
    recenterTo: GeoPoint?,
    onPinClick: ((OsmPin) -> Unit)?,
    onMoving: (() -> Unit)?
) {
    val map = remember { AppleMap().apply { show(center, zoom, animated = false) } }
    map.onTap = onTap
    map.onPin = onPinClick
    map.onCenter = onCenterChanged
    map.onMoving = onMoving
    map.routeColor = routeColor

    // With a route to show, the fit below decides the view; do not jump to the city center.
    LaunchedEffect(centerKey) { if (fitTo.size < 2) map.show(center, zoom, animated = true) }
    LaunchedEffect(centerRingKm) { if (centerRingKm > 0) map.show(center, ringZoom(centerRingKm), animated = true) }
    LaunchedEffect(heading) { map.turn(heading) }
    // The pin of the place picker stands in the very middle: only a map with a row above has a free part of its own.
    map.cardBelow(creditBottom.value)
    map.above = coveredTop.value
    map.below = if (coveredTop.value > 0f) creditBottom.value else 0f
    LaunchedEffect(recenterTick) { if (recenterTick > 0 && recenterTo != null) map.showFree(recenterTo, recenterZoom) }
    LaunchedEffect(follow, coveredTop, creditBottom) { if (follow != null) map.showFree(follow, 16.5) }
    val label = pins.any { it.bubble != null }
    LaunchedEffect(fitTo, label, map.above, map.below) { if (follow == null && fitTo.size >= 2) map.fit(fitTo, label) }
    LaunchedEffect(pins, route, heat, routeColor) { map.draw(pins, route, heat) }

    Box(modifier.clipToBounds()) {
        UIKitView(factory = { map.view }, modifier = Modifier.fillMaxSize(), update = { v ->
            v.overrideUserInterfaceStyle = if (darkTheme) UIUserInterfaceStyle.UIUserInterfaceStyleDark else UIUserInterfaceStyle.UIUserInterfaceStyleLight
        })
        if (centerRingKm > 0 && map.metersPerPoint > 0) Canvas(Modifier.fillMaxSize()) {
            val r = (centerRingKm * 1000 / map.metersPerPoint).dp.toPx()
            drawCircle(Color(0x2E2F7A5B), r)
            drawCircle(Color(0xFF2F7A5B), r, style = Stroke(2.dp.toPx()))
        }
    }
}
