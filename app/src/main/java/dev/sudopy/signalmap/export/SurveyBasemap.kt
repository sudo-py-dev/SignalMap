package dev.sudopy.signalmap.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PointF
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.map.MapName
import dev.sudopy.signalmap.map.MapNames
import dev.sudopy.signalmap.map.offlineStyle
import dev.sudopy.signalmap.offline.OfflineRegionBounds
import dev.sudopy.signalmap.offline.mapRegionFor
import dev.sudopy.signalmap.ui.MapLabelStyle
import dev.sudopy.signalmap.ui.SurveyExport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.Style
import org.maplibre.android.snapshotter.MapSnapshot
import org.maplibre.android.snapshotter.MapSnapshotter
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.atan
import kotlin.math.ln
import kotlin.math.sinh
import kotlin.math.tan

// The snapshot is rendered at the export scale so the PNG map stays sharp; coordinates stay in snapshot pixels.
// Street pages pass a larger scale, which keeps street labels the same pixel size over a wider span.
private val SNAPSHOT_SCALE = SurveyExport.scale.toInt()

internal data class SurveyBasemap(
    val bitmap: Bitmap,
    val points: Map<Long, PointF>,
    val visible: LatLngBounds? = null,
    val covered: LatLngBounds? = null,
    val printedNames: Set<String> = emptySet(),
)

/** North-up MapLibre image: longitude is linear and latitude follows Web Mercator. */
internal fun SurveyBasemap.streetPointAt(x: Float, y: Float, width: Float, height: Float): StreetPoint? {
    val bounds = visible ?: return null
    fun mercator(latitude: Double) = ln(tan(Math.PI / 4 + Math.toRadians(latitude) / 2))
    val north = mercator(bounds.latitudeNorth)
    val south = mercator(bounds.latitudeSouth)
    val latitude = Math.toDegrees(atan(sinh(north + (south - north) * (y / height))))
    val longitude = bounds.longitudeWest + (bounds.longitudeEast - bounds.longitudeWest) * (x / width)
    val coverage = covered ?: return null
    if (latitude !in coverage.latitudeSouth..coverage.latitudeNorth || longitude !in coverage.longitudeWest..coverage.longitudeEast) return null
    return StreetPoint(latitude, longitude)
}

/** Rank of named main roads (motorway to tertiary) in names.bin; see map-data/make-labels.py. */
private const val MAIN_ROAD_RANK = 4

private fun squaredDegrees(dLat: Double, dLon: Double) = dLat * dLat + dLon * dLon

/** North-up export from the active installed area only. Uncovered checks keep the plain plot fallback. */
internal suspend fun snapshotSurveyBasemap(
    context: Context,
    archive: File,
    layer: MapLayer,
    rows: List<Check>,
    detailedStreets: Boolean = false,
    viewport: OfflineRegionBounds? = null,
    snapshotScale: Int = SNAPSHOT_SCALE,
    // Street pages pass their full-bleed canvas size and a small padding, so
    // the map fills the whole PNG; the survey export keeps its framed layout.
    snapshotWidthUnits: Int = 940,
    snapshotHeightUnits: Int = 795,
    snapshotPaddingUnits: Int = 40,
    snapshotBottomPaddingUnits: Int = 55,
): SurveyBasemap? {
    val located = rows.mapNotNull { check -> check.fix?.let { check.id to LatLng(it.latitude, it.longitude) } }
    val bounds = mapRegionFor(archive)?.bounds ?: return null
    if ((located.isEmpty() && viewport == null) || located.any { (_, p) -> !bounds.includes(p.latitude, p.longitude) }) return null
    val north = viewport?.north ?: located.maxOf { it.second.latitude }
    val south = viewport?.south ?: located.minOf { it.second.latitude }
    val east = viewport?.east ?: located.maxOf { it.second.longitude }
    val west = viewport?.west ?: located.minOf { it.second.longitude }
    val pad = if (viewport == null) maxOf(maxOf(north - south, east - west) * 0.15, 0.002) else 0.0
    val names = MapNames.load(context)
    val box = LatLngBounds.from(north + pad, east + pad, south - pad, west - pad)
    val snapshot = withTimeoutOrNull(if (detailedStreets) 20_000 else 10_000) {
        suspendCancellableCoroutine<MapSnapshot?> { continuation ->
            MapLibre.getInstance(context.applicationContext)
            val options = MapSnapshotter.Options(snapshotWidthUnits * snapshotScale, snapshotHeightUnits * snapshotScale)
                .withStyleBuilder(Style.Builder().fromJson(offlineStyle(context, layer, archive)))
                .withRegion(box)
                .withPadding(
                    snapshotPaddingUnits * snapshotScale,
                    snapshotPaddingUnits * snapshotScale,
                    snapshotPaddingUnits * snapshotScale,
                    snapshotBottomPaddingUnits * snapshotScale,
                )
                .withLogo(false)
                .withAttribution(false)
            val snapshotter = MapSnapshotter(context, options)
            continuation.invokeOnCancellation { android.os.Handler(android.os.Looper.getMainLooper()).post { snapshotter.cancel() } }
            snapshotter.start({ snapshot ->
                if (continuation.isActive) continuation.resume(snapshot)
            }, { if (continuation.isActive) continuation.resume(null) })
        }
    } ?: return null
    val points = located.associate { (id, point) -> id to snapshot.pixelForLatLng(point) }
    val topLeft = snapshot.latLngForPixel(PointF(0f, 0f))
    val bottomRight = snapshot.latLngForPixel(PointF(snapshot.bitmap.width.toFloat(), snapshot.bitmap.height.toFloat()))
    val visible = LatLngBounds.from(topLeft.latitude, bottomRight.longitude, bottomRight.latitude, topLeft.longitude)
    // Restrict labels to installed coverage, not to the smaller rectangle used to fit the pins.
    val covered = LatLngBounds.from(
        minOf(visible.latitudeNorth, bounds.north),
        minOf(visible.longitudeEast, bounds.east),
        maxOf(visible.latitudeSouth, bounds.south),
        maxOf(visible.longitudeWest, bounds.west),
    )
    // Street pages exist to show street names, so minor streets (rank 5) are
    // always candidates there; collision layout decides what actually prints.
    val maxRank = if (detailedStreets) 5 else maxSurveyLabelRank(visible.longitudeEast - visible.longitudeWest)
    val inside = names.filter { it.latitude in covered.latitudeSouth..covered.latitudeNorth && it.longitude in covered.longitudeWest..covered.longitudeEast }
    // Places first so they win any overlap. On wide areas, add the names of the main roads closest to the checks,
    // a limited number, so the image reads like a road map without filling up with text.
    val mainRoads = if (maxRank >= MAIN_ROAD_RANK) {
        emptyList()
    } else {
        inside.asSequence().filter { it.rank == MAIN_ROAD_RANK }
            .sortedBy { road -> located.minOf { (_, p) -> squaredDegrees(road.latitude - p.latitude, road.longitude - p.longitude) } }
            .distinctBy { it.text }
            .take(MapLabelStyle.surveyMainRoadLimit)
            .toList()
    }
    val labels = (inside.filter { it.rank <= maxRank } + mainRoads).let { visibleNames ->
        if (!detailedStreets || located.isEmpty()) {
            visibleNames
        } else {
            // One page now covers several villages, so names compete for space.
            // Streets nearest a check print first; empty land loses its labels
            // before a surveyed street does.
            visibleNames.sortedWith(
                compareBy<MapName> { it.rank < MAIN_ROAD_RANK }
                    .thenBy { name ->
                        located.minOf { (_, p) -> squaredDegrees(name.latitude - p.latitude, name.longitude - p.longitude) }
                    },
            )
        }
    }
    val anchors = labels.map { it to snapshot.pixelForLatLng(LatLng(it.latitude, it.longitude)) }
    val k = snapshotScale.toFloat()
    return withContext(Dispatchers.Default) {
        val image = snapshot.bitmap.copy(Bitmap.Config.ARGB_8888, true)
        // Labels are laid out in 1x units and drawn at the snapshot's pixel density.
        val canvas = Canvas(image)
        canvas.scale(k, k)
        val printed = canvas.drawSurveyMapNames(
            anchors.map { (name, pixel) -> name to PointF(pixel.x / k, pixel.y / k) },
            layer,
            points.values.map { PointF(it.x / k, it.y / k) },
            image.width / k,
            image.height / k,
            detailedStreets,
        )
        SurveyBasemap(image, points, visible, covered, printed.flatMap { listOf(it.text) + it.aliases.split('\t') }.filter { it.isNotBlank() }.map(::streetNameKey).toSet())
    }
}
