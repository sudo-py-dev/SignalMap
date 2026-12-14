package dev.sudopy.signalmap

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PointF
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.Style
import org.maplibre.android.snapshotter.MapSnapshotter
import java.io.File
import kotlin.coroutines.resume

internal data class SurveyBasemap(val bitmap: Bitmap, val points: Map<Long, PointF>, val radiusPixels: Float)

/** North-up export from the active installed area only. Uncovered checks keep the plain plot fallback. */
internal suspend fun snapshotSurveyBasemap(context: Context, archive: File, layer: MapLayer, rows: List<Check>): SurveyBasemap? {
    val located = rows.mapNotNull { check -> check.fix?.let { check.id to LatLng(it.latitude, it.longitude) } }
    val bounds = mapRegionFor(archive)?.bounds ?: return null
    if (located.isEmpty() || located.any { (_, p) -> !bounds.includes(p.latitude, p.longitude) }) return null
    val north = located.maxOf { it.second.latitude }
    val south = located.minOf { it.second.latitude }
    val east = located.maxOf { it.second.longitude }
    val west = located.minOf { it.second.longitude }
    val pad = maxOf(maxOf(north - south, east - west) * 0.15, 0.002)
    val names = MapNames.load(context)
    val box = LatLngBounds.from(north + pad, east + pad, south - pad, west - pad)
    return withTimeoutOrNull(10_000) {
        suspendCancellableCoroutine { continuation ->
            MapLibre.getInstance(context.applicationContext)
            val options = MapSnapshotter.Options(940, 795)
                .withStyleBuilder(Style.Builder().fromJson(offlineStyle(context, layer, archive)))
                .withRegion(box)
                .withPadding(40, 40, 40, 55)
                .withLogo(false)
                .withAttribution(false)
            val snapshotter = MapSnapshotter(context, options)
            continuation.invokeOnCancellation { android.os.Handler(android.os.Looper.getMainLooper()).post { snapshotter.cancel() } }
            snapshotter.start({ snapshot ->
                if (continuation.isActive) {
                    val points = located.associate { (id, point) -> id to snapshot.pixelForLatLng(point) }
                    val bitmap = snapshot.bitmap.copy(Bitmap.Config.ARGB_8888, true)
                    android.graphics.Canvas(bitmap).drawMapNames(names, box, layer == MapLayer.DARK, 1.8f, points.values, snapshot::pixelForLatLng)
                    val center = box.center
                    val offset = LatLng(center.latitude + COVERAGE_RADIUS_M / 111195.0, center.longitude)
                    val radius = kotlin.math.abs(snapshot.pixelForLatLng(offset).y - snapshot.pixelForLatLng(center).y)
                    continuation.resume(SurveyBasemap(bitmap, points, radius))
                }
            }, { if (continuation.isActive) continuation.resume(null) })
        }
    }
}
