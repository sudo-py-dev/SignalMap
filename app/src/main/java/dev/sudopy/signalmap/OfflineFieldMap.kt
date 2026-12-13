package dev.sudopy.signalmap

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.IconFactory
import org.maplibre.android.annotations.Marker
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import java.io.File

internal const val OSM_CREDIT = "© OpenStreetMap contributors · openstreetmap.org/copyright"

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
    onPan: () -> Unit,
    onPick: (Double, Double) -> Unit,
    onLoaded: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val uri = LocalUriHandler.current
    val latestPan by rememberUpdatedState(onPan)
    val latestPick by rememberUpdatedState(onPick)
    val latestLoaded by rememberUpdatedState(onLoaded)
    val view = remember(context) {
        MapLibre.getInstance(context.applicationContext)
        MapView(context)
    }
    var map by remember(view) { mutableStateOf<MapLibreMap?>(null) }
    var tilesReady by remember(view, archive, layer) { mutableStateOf(false) }
    var styleReady by remember(view, archive, layer) { mutableStateOf(false) }
    var savedMarkers by remember(view) { mutableStateOf(emptyList<Marker>()) }
    var liveMarker by remember(view) { mutableStateOf<Marker?>(null) }
    var pickedMarker by remember(view) { mutableStateOf<Marker?>(null) }
    val icons = remember(view) {
        IconFactory.getInstance(context).let { factory ->
            (Result.entries.map { it.style.ink.toArgb() } + listOf(0xFF246BCE.toInt(), 0xFF234E91.toInt())).associateWith { color ->
                val bitmap = Bitmap.createBitmap(34, 34, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = android.graphics.Color.WHITE }
                canvas.drawCircle(17f, 17f, 15f, paint)
                paint.color = color
                canvas.drawCircle(17f, 17f, 11f, paint)
                factory.fromBitmap(bitmap)
            }
        }
    }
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
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) latestPan()
            }
            instance.addOnMapClickListener { point ->
                latestPick(point.latitude, point.longitude)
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
        val point = pinned.firstOrNull()?.fix
        if (instance.cameraPosition.zoom < 2 || (archive != null && instance.cameraPosition.zoom < 8)) {
            val center = if (archive == null) LatLng(14.0, 20.0) else point?.let { LatLng(it.latitude, it.longitude) } ?: LatLng(32.85, 35.365)
            instance.moveCamera(CameraUpdateFactory.newLatLngZoom(center, if (archive == null) 1.5 else 9.0))
        }
        instance.setStyle(Style.Builder().fromJson(offlineStyle(context, layer, archive))) {
            styleReady = true
        }
        delay(8_000)
        if (!tilesReady) latestLoaded(false)
    }
    LaunchedEffect(map, styleReady, pinned) {
        val instance = map?.takeIf { styleReady } ?: return@LaunchedEffect
        savedMarkers.forEach { instance.removeAnnotation(it) }
        savedMarkers = pinned.mapNotNull { check ->
            check.fix?.let { fix ->
                instance.addMarker(
                    MarkerOptions().position(LatLng(fix.latitude, fix.longitude))
                        .title(context.getString(check.result.label)).icon(icons.getValue(check.result.style.ink.toArgb())),
                )
            }
        }
    }
    LaunchedEffect(map, styleReady, picked) {
        val instance = map?.takeIf { styleReady } ?: return@LaunchedEffect
        pickedMarker?.let { instance.removeAnnotation(it) }
        pickedMarker = picked?.let {
            instance.addMarker(
                MarkerOptions().position(LatLng(it.latitude, it.longitude))
                    .title(context.getString(R.string.map_point_picked)).icon(icons.getValue(0xFF234E91.toInt())),
            )
        }
    }
    LaunchedEffect(map, styleReady, live) {
        val instance = map?.takeIf { styleReady } ?: return@LaunchedEffect
        liveMarker?.let { instance.removeAnnotation(it) }
        liveMarker = live?.let {
            instance.addMarker(
                MarkerOptions().position(LatLng(it.latitude, it.longitude))
                    .title(context.getString(R.string.map_recenter)).icon(icons.getValue(0xFF246BCE.toInt())),
            )
        }
    }
    var previousTarget by remember(view, following, archive) { mutableStateOf<GpsFix?>(null) }
    LaunchedEffect(map, tilesReady, following, cameraHint) {
        val fix = cameraHint?.takeIf { following && tilesReady && archive != null && usableCameraFix(it, SystemClock.elapsedRealtime()) } ?: return@LaunchedEffect
        if (!shouldMoveCamera(previousTarget, fix)) return@LaunchedEffect
        val target = LatLng(fix.latitude, fix.longitude)
        map?.let {
            val update = CameraUpdateFactory.newLatLngZoom(target, maxOf(it.cameraPosition.zoom, 15.0))
            if (previousTarget == null) it.moveCamera(update) else it.animateCamera(update, 400)
            previousTarget = fix
        }
    }
    Box(modifier) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize().testTag(if (tilesReady) "map-tiles-ready" else "map-tiles-loading"))
        TextButton(onClick = { uri.openUri("https://www.openstreetmap.org/copyright") }, modifier = Modifier.align(Alignment.BottomStart)) {
            Text(OSM_CREDIT)
        }
    }
}
