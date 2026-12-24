package dev.sudopy.signalmap.map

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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.location.DRIVING_MARKER_MAX_AGE_MS
import dev.sudopy.signalmap.location.TravelHeadingTracker
import dev.sudopy.signalmap.location.automaticDrivingHeading
import dev.sudopy.signalmap.location.drivingViewTilt
import dev.sudopy.signalmap.location.followAnimationMs
import dev.sudopy.signalmap.location.followBearing
import dev.sudopy.signalmap.location.headingChangeDegrees
import dev.sudopy.signalmap.location.shouldMoveCamera
import dev.sudopy.signalmap.location.usableCameraFix
import dev.sudopy.signalmap.offline.mapRegionFor
import dev.sudopy.signalmap.ui.GlassActionShape
import dev.sudopy.signalmap.ui.GlassPanel
import dev.sudopy.signalmap.ui.MapBackdrop
import dev.sudopy.signalmap.ui.SignalMapMarker
import dev.sudopy.signalmap.ui.style
import kotlinx.coroutines.delay
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.expressions.Expression.interpolate
import org.maplibre.android.style.expressions.Expression.linear
import org.maplibre.android.style.expressions.Expression.literal
import org.maplibre.android.style.expressions.Expression.stop
import org.maplibre.android.style.expressions.Expression.zoom
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.Property.ICON_ANCHOR_BOTTOM
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import java.io.File
import dev.sudopy.signalmap.ui.SignalMapDimensions as Dimens

internal const val OSM_COPYRIGHT_URL = "https://www.openstreetmap.org/copyright"
internal const val OSM_LIVE_CREDIT = "© OpenStreetMap"

// A saved image can't link, so OSM's attribution guidelines want the copyright address printed on it.
internal const val OSM_PNG_CREDIT = "$OSM_LIVE_CREDIT · openstreetmap.org/copyright"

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
    northUp: Boolean = false,
    northResetRequest: Int = 0,
    searchTarget: MapName? = null,
    onSearchCentered: () -> Unit = {},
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
    val names by produceState<LiveMapNameIndex?>(null, archive, context) {
        value = if (archive == null) null else MapNames.loadLive(context)
    }
    var tilesReady by remember(view, archive, layer) { mutableStateOf(false) }
    var styleReady by remember(view, archive, layer) { mutableStateOf(false) }
    MapBackdrop(view, tilesReady && !moving, layer)
    DisposableEffect(view, lifecycle) {
        var alive = true
        view.onCreate(null)
        view.getMapAsync { instance ->
            if (!alive) return@getMapAsync
            instance.uiSettings.isLogoEnabled = false
            instance.uiSettings.isAttributionEnabled = false
            instance.uiSettings.isCompassEnabled = false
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
    DisposableEffect(view, map, archive, layer) {
        val instance = map ?: return@DisposableEffect onDispose {}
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
        // Bind renderer callbacks to this style load, not to the lifetime of the MapView.
        // A layer change keeps the view but replaces its Compose readiness state.
        var active = true
        val rendered = MapView.OnDidFinishRenderingFrameListener { fullyRendered, _, _ ->
            if (active && styleReady && fullyRendered && !tilesReady) {
                tilesReady = true
                latestLoaded(true)
            }
        }
        view.addOnDidFinishRenderingFrameListener(rendered)
        instance.setStyle(Style.Builder().fromJson(offlineStyle(context, layer, archive))) {
            if (active) styleReady = true
        }
        onDispose {
            active = false
            view.removeOnDidFinishRenderingFrameListener(rendered)
        }
    }
    LaunchedEffect(map, styleReady, pinned) {
        val style = map?.style?.takeIf { styleReady } ?: return@LaunchedEffect
        Result.entries.forEach { result ->
            val id = "checks-${result.name.lowercase()}"
            style.setPointLayer(id, result.style.ink.toArgb(), zoomScaled(SignalMapMarker.dotRadius), pinned.filter { it.result == result }.mapNotNull { it.fix })
        }
    }
    var previousTarget by remember(view, following, archive, recenterRequest, drivingView, cameraHint != null) { mutableStateOf<GpsFix?>(null) }
    var travelTracker by remember(view, drivingView, live != null) { mutableStateOf(TravelHeadingTracker()) }
    var arrowBearing by remember(view, drivingView, live != null) { mutableStateOf<Double?>(null) }
    var automaticBearing by remember(live) { mutableStateOf(live?.automaticDrivingHeading(SystemClock.elapsedRealtime())) }
    LaunchedEffect(live) {
        if (live != null && automaticBearing != null) {
            delay((live.elapsedMs + DRIVING_MARKER_MAX_AGE_MS - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
            automaticBearing = null
        }
    }
    var roadMatch by remember(view, archive, layer) { mutableStateOf(RoadMatch()) }
    var evaluatedFix by remember(view, archive, layer) { mutableStateOf<GpsFix?>(null) }
    LaunchedEffect(map, tilesReady, archive, live) {
        if (live == null) {
            roadMatch = RoadMatch()
            evaluatedFix = null
            return@LaunchedEffect
        }
        val fix = live
        val instance = map
        val confirmedRoad = roadMatch.candidate?.takeIf { roadMatch.confirmed && fix.elapsedMs - roadMatch.timestamp in 1..ROAD_MATCH_MAX_AGE_MS }
        val course = fix.roadMatchCourse(SystemClock.elapsedRealtime(), evaluatedFix, confirmedRoad)
        val candidate = if (tilesReady && archive != null && instance != null && course != null) {
            uniqueRoadProjection(fix, course, instance.nearbyRoads(fix, view.width, view.height), confirmedRoad)
        } else {
            null
        }
        roadMatch = roadMatch.advance(fix, candidate)
        evaluatedFix = fix
        if (candidate != null) {
            delay((fix.elapsedMs + ROAD_MATCH_MAX_AGE_MS - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
            roadMatch = RoadMatch(fix.elapsedMs)
        }
    }
    val matchedRoad = roadMatch.candidate?.takeIf { roadMatch.confirmed && roadMatch.timestamp == live?.elapsedMs }
    val markerBearing = automaticBearing ?: matchedRoad?.heading
    val centered = following && previousTarget != null && live != null
    LaunchedEffect(map, styleReady, picked) {
        val style = map?.style?.takeIf { styleReady } ?: return@LaunchedEffect
        val id = "picked-point"
        val data = FeatureCollection.fromFeatures(
            listOfNotNull(picked?.let { Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude)) }),
        )
        val source = style.getSourceAs<GeoJsonSource>(id)
        if (source != null) {
            source.setGeoJson(data)
        } else if (picked != null) {
            val marker = requireNotNull(ContextCompat.getDrawable(context, R.drawable.ic_selected_map_point))
            style.addImage(id, marker)
            style.addSource(GeoJsonSource(id, data))
            style.addLayer(SymbolLayer(id, id).withProperties(iconImage(id), iconAnchor(ICON_ANCHOR_BOTTOM), iconAllowOverlap(true)))
        }
    }
    LaunchedEffect(map, northResetRequest, northUp) {
        if (!northUp || northResetRequest == 0) return@LaunchedEffect
        map?.let { instance ->
            val current = instance.cameraPosition
            instance.moveCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(current).bearing(0.0).build()))
        }
    }
    LaunchedEffect(map, styleReady, searchTarget) {
        val instance = map ?: return@LaunchedEffect
        val target = searchTarget ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        val zoom = when {
            archive == null -> 7.0
            target.rank >= 4 -> 17.0
            else -> 13.0
        }
        instance.cancelTransitions()
        instance.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(target.latitude, target.longitude), zoom))
        onSearchCentered()
    }
    LaunchedEffect(map, cameraInitialized, following, cameraHint, archive, recenterRequest, drivingView, northUp) {
        val fix = cameraHint?.takeIf { usableCameraFix(it, SystemClock.elapsedRealtime()) } ?: return@LaunchedEffect
        if (drivingView) travelTracker = travelTracker.advance(fix)
        if (!following || !cameraInitialized) return@LaunchedEffect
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
            val desired = travelTracker.heading ?: arrowBearing
            val bearing = when {
                northUp -> 0.0
                drivingView -> desired ?: current.bearing
                else -> followBearing(previous, fix, current.bearing)
            }
            val tilt = drivingViewTilt(drivingView, archive != null)
            val turned = !northUp && drivingView && desired != null && headingChangeDegrees(arrowBearing ?: current.bearing, bearing) >= 2.0
            if (drivingView && desired != null) arrowBearing = desired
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
                val duration = followAnimationMs(previous, fix)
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
        val liveNames = names
        if (instance != null && tilesReady && (!moving || centered) && liveNames != null) {
            val locations = remember(pinned, picked, live) { pinned.mapNotNull { it.fix } + listOfNotNull(picked, live) }
            val priorityLocations = remember(pinned) { pinned.filter { it.result.promotesLiveLabels() }.mapNotNull { it.fix } }
            Canvas(Modifier.fillMaxSize().testTag("live-map-labels")) {
                // Invalidate only this drawing pass while MapLibre animates.
                cameraFrame
                val projection = instance.projection
                val bounds = projection.visibleRegion.latLngBounds
                fun projectPins(fixes: List<GpsFix>) = fixes.filter {
                    it.latitude in bounds.latitudeSouth..bounds.latitudeNorth && it.longitude in bounds.longitudeWest..bounds.longitudeEast
                }.map {
                    projection.toScreenLocation(LatLng(it.latitude, it.longitude))
                }
                val pins = projectPins(locations)
                val priorityPins = projectPins(priorityLocations)
                drawIntoCanvas {
                    it.nativeCanvas.drawMapNames(
                        liveNames,
                        bounds,
                        layer == MapLayer.DARK,
                        density,
                        pins,
                        priorityPins,
                        size.width,
                        size.height,
                        projection::toScreenLocation,
                    )
                }
            }
        }
        if (live != null && instance != null && styleReady) {
            LiveMapMarker(
                instance,
                live,
                markerBearing,
                drivingView,
                road = matchedRoad,
                gyroAnchorMs = live.elapsedMs.takeIf { automaticBearing != null },
                cameraFrame = { cameraFrame },
            )
        }
    }
}

@Composable
internal fun LiveMapAttribution(modifier: Modifier = Modifier) {
    val uri = LocalUriHandler.current
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.sizeIn(minWidth = Dimens.touchTarget, minHeight = Dimens.touchTarget).testTag("live-map-attribution")
            .clickable(role = Role.Button) { uri.openUri(OSM_COPYRIGHT_URL) },
        contentAlignment = Alignment.CenterStart,
    ) {
        // The same frosted glass and rim as the other map controls, so the credit reads on every map layer.
        GlassPanel(shape = GlassActionShape, overContent = true) {
            Text(
                OSM_LIVE_CREDIT,
                Modifier.padding(horizontal = Dimens.spaceS, vertical = Dimens.spaceXs),
                color = colors.onSurface,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

/** A size that follows the map zoom: fixed before the first stop and after the last, linear between stops. */
private fun zoomScaled(stops: List<Pair<Float, Float>>): Expression = interpolate(linear(), zoom(), *stops.map { (zoom, size) -> stop(zoom, literal(size)) }.toTypedArray())

private fun Style.setPointLayer(id: String, color: Int, radius: Expression, locations: List<GpsFix>, outline: Expression = zoomScaled(SignalMapMarker.dotOutline)) {
    val data = FeatureCollection.fromFeatures(locations.map { fix -> Feature.fromGeometry(Point.fromLngLat(fix.longitude, fix.latitude)) })
    val existing = getSourceAs<GeoJsonSource>(id)
    if (existing != null) {
        existing.setGeoJson(data)
        return
    }
    addSource(GeoJsonSource(id, data))
    addLayer(CircleLayer(id, id).withProperties(circleColor(color), circleRadius(radius), circleStrokeColor(SignalMapMarker.rim.toArgb()), circleStrokeWidth(outline)))
}
