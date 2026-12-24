package dev.sudopy.signalmap.map

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.GpsFix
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
import dev.sudopy.signalmap.ui.MapBackdrop
import dev.sudopy.signalmap.ui.style
import kotlinx.coroutines.delay
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.zoom
import java.io.File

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
                val reach = 18f * view.resources.displayMetrics.density
                val onPicked = latestPicked?.let { instance.projection.isNear(point, it, reach) } == true
                val check = if (onPicked) null else instance.projection.nearestCheck(point, latestPins, reach)
                when {
                    onPicked -> latestClear()
                    check != null -> latestSavedPoint(check)
                    else -> latestPick(point.latitude, point.longitude)
                }
                true
            }
            map = instance
        }
        val observer = view.follow(lifecycle)
        onDispose {
            if (cameraInitialized) map?.cameraPosition?.let(onSaveCamera)
            alive = false
            lifecycle.removeObserver(observer)
            view.close(lifecycle)
        }
    }
    DisposableEffect(view, map, archive, layer) {
        val instance = map ?: return@DisposableEffect onDispose {}
        tilesReady = false
        styleReady = false
        latestLoaded(false)
        if (!cameraInitialized) {
            instance.moveCamera(startCamera(archive, pinned, initialCamera))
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
        style.showChecks(pinned)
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
    val matchedRoad = rememberMatchedRoad(view, map, tilesReady, archive, layer, live)
    val markerBearing = automaticBearing ?: matchedRoad?.heading
    val centered = following && previousTarget != null && live != null
    LaunchedEffect(map, styleReady, picked) {
        val style = map?.style?.takeIf { styleReady } ?: return@LaunchedEffect
        style.showPickedPoint(context, picked)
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
        modifier.onDragStart(view) { latestPan() },
    ) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize().testTag(if (tilesReady) "map-tiles-ready" else "map-tiles-loading"))
        val instance = map
        val liveNames = names
        if (instance != null && tilesReady && (!moving || centered) && liveNames != null) {
            LiveMapLabels(instance, liveNames, layer, pinned, picked, live, cameraFrame = { cameraFrame })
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
