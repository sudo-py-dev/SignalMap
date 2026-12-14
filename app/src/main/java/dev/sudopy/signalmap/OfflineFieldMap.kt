package dev.sudopy.signalmap

import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import java.io.File
import dev.sudopy.signalmap.SignalMapDimensions as Dimens

internal const val OSM_COPYRIGHT_URL = "https://www.openstreetmap.org/copyright"
internal const val OSM_LIVE_CREDIT = "© OpenStreetMap"
internal const val OSM_PNG_CREDIT = "© OpenStreetMap contributors · $OSM_COPYRIGHT_URL"

internal fun offlineStyle(context: Context, layer: MapLayer, file: File?): String {
    val style = JSONObject(context.assets.open(layer.styleAsset).bufferedReader().use { it.readText() })
    if (file == null) {
        val background = style.getJSONArray("layers").getJSONObject(0)
        val water = style.getJSONArray("layers").getJSONObject(2).getJSONObject("paint").getString("fill-color")
        val land = background.getJSONObject("paint").getString("background-color")
        background.getJSONObject("paint").put("background-color", water)
        style.put("sources", JSONObject().put("world", JSONObject().put("type", "geojson").put("data", "asset://osm/world-overview.geojson")))
        style.put(
            "layers",
            org.json.JSONArray().put(background).put(
                JSONObject().put("id", "world-land").put("type", "fill").put("source", "world")
                    .put("paint", JSONObject().put("fill-color", land)),
            ),
        )
        return style.toString()
    }
    style.getJSONObject("sources").getJSONObject("osm").put("url", "pmtiles://${file.toURI().toASCIIString().replaceFirst("file:/", "file:///")}")
    return style.toString()
}

@Composable
internal fun OfflineFieldMap(
    archive: File?,
    layer: MapLayer,
    pinned: List<Check>,
    picked: GpsFix?,
    live: GpsFix?,
    cameraHint: GpsFix?,
    following: Boolean,
    recenterRequest: Int,
    onPan: () -> Unit,
    onPick: (Double, Double) -> Unit,
    onLoaded: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onSavedPoint: (Check) -> Unit,
    onClearPick: () -> Unit,
    initialCamera: CameraPosition? = null,
    onSaveCamera: (CameraPosition) -> Unit = {},
    onRecentered: (Int) -> Unit = {},
    drivingView: Boolean = false,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latestPan by rememberUpdatedState(onPan)
    val latestPick by rememberUpdatedState(onPick)
    val latestPins by rememberUpdatedState(pinned)
    val latestPicked by rememberUpdatedState(picked)
    val latestClear by rememberUpdatedState(onClearPick)
    val latestSavedPoint by rememberUpdatedState(onSavedPoint)
    val latestLoaded by rememberUpdatedState(onLoaded)
    val latestRecentered by rememberUpdatedState(onRecentered)
    val view = remember(context) {
        MapLibre.getInstance(context.applicationContext)
        MapView(context)
    }
    var map by remember(view) { mutableStateOf<MapLibreMap?>(null) }
    var cameraInitialized by remember(view) { mutableStateOf(false) }
    var moving by remember(view) { mutableStateOf(false) }
    var cameraFrame by remember(view) { mutableIntStateOf(0) }
    val names by produceState(emptyList<MapName>(), archive, context) {
        value = if (archive == null) emptyList() else MapNames.load(context)
    }
    var tilesReady by remember(view, archive, layer) { mutableStateOf(false) }
    var styleReady by remember(view, archive, layer) { mutableStateOf(false) }
    MapBackdrop(view, tilesReady && !moving, layer)
    DisposableEffect(view, lifecycle) {
        var alive = true
        view.onCreate(null)
        view.addOnDidFinishRenderingMapListener { fullyRendered ->
            if (alive && styleReady && fullyRendered && !tilesReady) {
                tilesReady = true
                latestLoaded(true)
            }
        }
        view.getMapAsync { instance ->
            if (!alive) return@getMapAsync
            instance.uiSettings.isLogoEnabled = false
            instance.uiSettings.isAttributionEnabled = false
            instance.addOnCameraMoveStartedListener { reason ->
                moving = true
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) latestPan()
            }
            instance.addOnCameraIdleListener { moving = false }
            instance.addOnCameraMoveListener { cameraFrame++ }
            instance.addOnMapClickListener { point ->
                val projection = instance.projection
                val tap = projection.toScreenLocation(point)
                var distance = 18f * view.resources.displayMetrics.density
                latestPicked?.let { fix ->
                    val chosen = projection.toScreenLocation(LatLng(fix.latitude, fix.longitude))
                    if (kotlin.math.hypot(chosen.x - tap.x, chosen.y - tap.y) < distance) {
                        latestClear()
                        return@addOnMapClickListener true
                    }
                }
                var hit: Check? = null
                for (check in latestPins) {
                    val fix = check.fix ?: continue
                    val pin = projection.toScreenLocation(LatLng(fix.latitude, fix.longitude))
                    val delta = kotlin.math.hypot(pin.x - tap.x, pin.y - tap.y)
                    if (delta < distance) {
                        hit = check
                        distance = delta
                    }
                }
                if (hit != null) latestSavedPoint(hit) else latestPick(point.latitude, point.longitude)
                true
            }
            map = instance
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            if (cameraInitialized) map?.cameraPosition?.let(onSaveCamera)
            alive = false
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) view.onStop()
            view.onDestroy()
        }
    }
    LaunchedEffect(map, archive, layer) {
        val instance = map ?: return@LaunchedEffect
        tilesReady = false
        styleReady = false
        latestLoaded(false)
        val region = mapRegionFor(archive)
        val point = pinned.firstNotNullOfOrNull { check -> check.fix?.takeIf { region?.bounds?.includes(it.latitude, it.longitude) == true } }
        if (!cameraInitialized) {
            val update = if (initialCamera != null) {
                CameraUpdateFactory.newCameraPosition(initialCamera)
            } else {
                val center = if (archive == null) LatLng(14.0, 20.0) else point?.let { LatLng(it.latitude, it.longitude) } ?: LatLng(region?.centerLatitude ?: 31.4, region?.centerLongitude ?: 35.0)
                CameraUpdateFactory.newLatLngZoom(center, if (archive == null) 1.5 else 9.0)
            }
            instance.moveCamera(update)
            cameraInitialized = true
        }
        instance.setStyle(Style.Builder().fromJson(offlineStyle(context, layer, archive))) {
            styleReady = true
        }
        delay(8_000)
        if (!tilesReady) latestLoaded(false)
    }
    LaunchedEffect(map, styleReady, pinned) {
        val style = map?.style?.takeIf { styleReady } ?: return@LaunchedEffect
        Result.entries.forEach { result ->
            val id = "checks-${result.name.lowercase()}"
            style.setPointLayer(id, result.style.ink.toArgb(), 7f, pinned.filter { it.result == result }.mapNotNull { it.fix })
        }
    }
    var previousTarget by remember(view, following, archive, recenterRequest, drivingView) { mutableStateOf<GpsFix?>(null) }
    var travelTracker by remember(view, following, drivingView) { mutableStateOf(TravelHeadingTracker()) }
    var arrowBearing by remember(view, drivingView) { mutableStateOf<Double?>(null) }
    var automaticBearing by remember(live) { mutableStateOf(live?.automaticDrivingHeading(SystemClock.elapsedRealtime())) }
    LaunchedEffect(live) {
        if (live != null && automaticBearing != null) {
            delay((live.elapsedMs + DRIVING_MARKER_MAX_AGE_MS - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
            automaticBearing = null
        }
    }
    val markerBearing = arrowBearing?.takeIf { drivingView && following } ?: automaticBearing
    val centered = following && previousTarget != null && live != null
    LaunchedEffect(map, styleReady, picked, live, markerBearing != null) {
        val style = map?.style?.takeIf { styleReady } ?: return@LaunchedEffect
        style.setPointLayer("picked-point", 0xFF234E91.toInt(), 8f, listOfNotNull(picked))
        val locations = if (markerBearing == null) listOfNotNull(live) else emptyList()
        style.setPointLayer("live-position", 0xFF007AFF.toInt(), 8f, locations, stroke = 3f)
    }
    LaunchedEffect(map, cameraInitialized, following, cameraHint, archive, recenterRequest, drivingView) {
        val fix = cameraHint?.takeIf { following && cameraInitialized && usableCameraFix(it, SystemClock.elapsedRealtime()) } ?: return@LaunchedEffect
        val target = LatLng(fix.latitude, fix.longitude)
        map?.let {
            if (archive != null && mapRegionFor(archive)?.bounds?.includes(fix.latitude, fix.longitude) != true) {
                previousTarget = null
                return@let
            }
            val zoom = if (archive != null) maxOf(it.cameraPosition.zoom, 15.0) else 4.0
            val previous = previousTarget
            val current = it.cameraPosition
            if (previous != null && fix.elapsedMs <= previous.elapsedMs) return@let
            if (drivingView) travelTracker = travelTracker.advance(fix)
            val desired = travelTracker.heading ?: arrowBearing
            val bearing = if (drivingView) desired ?: current.bearing else followBearing(previous, fix, current.bearing)
            val tilt = drivingViewTilt(drivingView, archive != null)
            val turned = drivingView && desired != null && headingChangeDegrees(arrowBearing ?: current.bearing, bearing) >= 3.0
            if (drivingView && desired != null) arrowBearing = bearing
            if (!shouldMoveCamera(previous, fix) && !turned) return@let
            val position = CameraPosition.Builder(current).target(target).zoom(zoom).bearing(bearing).tilt(tilt).build()
            val update = CameraUpdateFactory.newCameraPosition(position)
            if (previous == null) {
                it.moveCamera(update)
                val actual = it.cameraPosition.target
                if (actual != null && kotlin.math.abs(actual.latitude - fix.latitude) < 0.00001 &&
                    kotlin.math.abs(actual.longitude - fix.longitude) < 0.00001
                ) {
                    latestRecentered(recenterRequest)
                }
            } else {
                val duration = (fix.elapsedMs - previous.elapsedMs).coerceIn(250, 1100).toInt()
                it.easeCamera(update, duration, false)
            }
            previousTarget = fix
        }
    }
    // Observe without consuming touches. MapLibre can already be animating when a drag begins.
    Box(
        modifier.pointerInput(view) {
            awaitEachGesture {
                val start = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                while (true) {
                    val touches = awaitPointerEvent(PointerEventPass.Initial).changes
                    val finger = touches.firstOrNull { it.id == start.id && it.pressed } ?: break
                    if (touches.size > 1 || (finger.position - start.position).getDistance() > viewConfiguration.touchSlop) {
                        latestPan()
                        break
                    }
                }
            }
        },
    ) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize().testTag(if (tilesReady) "map-tiles-ready" else "map-tiles-loading"))
        val instance = map
        if (instance != null && tilesReady && (!moving || centered) && names.isNotEmpty()) {
            val nearby = remember(names, previousTarget?.latitude?.times(100)?.toInt(), previousTarget?.longitude?.times(100)?.toInt(), centered) {
                val fix = previousTarget
                if (!centered || fix == null) {
                    names
                } else {
                    names.filter {
                        kotlin.math.abs(it.latitude - fix.latitude) < 0.06 && kotlin.math.abs(it.longitude - fix.longitude) < 0.06
                    }
                }
            }
            val locations = remember(pinned, picked, live) { pinned.mapNotNull { it.fix } + listOfNotNull(picked, live) }
            Canvas(Modifier.fillMaxSize()) {
                // Invalidate only this drawing pass while MapLibre animates.
                cameraFrame
                val projection = instance.projection
                val bounds = projection.visibleRegion.latLngBounds
                val pins = locations.filter {
                    it.latitude in bounds.latitudeSouth..bounds.latitudeNorth && it.longitude in bounds.longitudeWest..bounds.longitudeEast
                }.map {
                    projection.toScreenLocation(LatLng(it.latitude, it.longitude))
                }
                drawIntoCanvas {
                    it.nativeCanvas.drawMapNames(nearby, bounds, layer == MapLayer.DARK, density, pins, projection::toScreenLocation)
                }
            }
        }
        if (live != null && instance != null && styleReady) {
            Canvas(Modifier.fillMaxSize()) {
                cameraFrame
                val projection = instance.projection
                val point = projection.toScreenLocation(LatLng(live.latitude, live.longitude))
                val metersPerPixel = projection.getMetersPerPixelAtLatitude(live.latitude)
                val radius = (live.accuracyM / metersPerPixel).toFloat()
                val anchor = androidx.compose.ui.geometry.Offset(point.x, point.y)
                drawCircle(Color(0x402798FF), maxOf(19f * density, radius), anchor)
                markerBearing?.let { heading ->
                    rotate((heading - instance.cameraPosition.bearing).toFloat(), anchor) {
                        val arrow = Path().apply {
                            moveTo(anchor.x, anchor.y - 15.dp.toPx())
                            lineTo(anchor.x + 10.dp.toPx(), anchor.y + 10.dp.toPx())
                            lineTo(anchor.x, anchor.y + 5.dp.toPx())
                            lineTo(anchor.x - 10.dp.toPx(), anchor.y + 10.dp.toPx())
                            close()
                        }
                        drawPath(arrow, Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                        drawPath(arrow, Color(0xFF007AFF))
                    }
                }
            }
        }
    }
}

@Composable
internal fun LiveMapAttribution(modifier: Modifier = Modifier) {
    val uri = LocalUriHandler.current
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.sizeIn(minWidth = Dimens.touchTarget, minHeight = Dimens.touchTarget)
            .clickable(role = Role.Button) { uri.openUri(OSM_COPYRIGHT_URL) },
        contentAlignment = Alignment.CenterStart,
    ) {
        // A solid neutral surface keeps the credit readable on every map layer.
        Surface(shape = GlassActionShape, color = colors.surface, contentColor = colors.onSurface) {
            Text(
                OSM_LIVE_CREDIT,
                Modifier.padding(horizontal = Dimens.spaceS, vertical = Dimens.spaceXs),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

private fun Style.setPointLayer(id: String, color: Int, radius: Float, locations: List<GpsFix>, stroke: Float = 2f) {
    val data = FeatureCollection.fromFeatures(locations.map { fix -> Feature.fromGeometry(Point.fromLngLat(fix.longitude, fix.latitude)) })
    val existing = getSourceAs<GeoJsonSource>(id)
    if (existing != null) {
        existing.setGeoJson(data)
        return
    }
    addSource(GeoJsonSource(id, data))
    addLayer(CircleLayer(id, id).withProperties(circleColor(color), circleRadius(radius), circleStrokeColor(0xFFFFFFFF.toInt()), circleStrokeWidth(stroke)))
}
