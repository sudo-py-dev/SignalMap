package dev.sudopy.signalmap.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.data.SurveyPreferences
import dev.sudopy.signalmap.map.OSM_PNG_CREDIT
import kotlin.math.cos

internal data class ImageLayers(
    val grid: Boolean = true,
    val rssi: Boolean = false,
    val coordinates: Boolean = false,
    val statuses: Set<Result> = Result.entries.toSet(),
    val dots: Boolean = true,
    val coverage: Boolean = false,
    val route: Boolean = false,
    val weakAreas: Boolean = false,
    val nearbyStreets: Boolean = false,
    val streetDistances: Boolean = false,
) : java.io.Serializable

/** The grid is on by default only when there is no street map to show the scale. */
internal fun SurveyPreferences.imageLayers(hasMap: Boolean) = ImageLayers(grid = exportGrid ?: !hasMap, rssi = exportRssi)

/** Exported PNG size in pixels: the 1080x1200 layout drawn at [SurveyExport.scale]. */
internal const val SURVEY_IMAGE_WIDTH = 2160

internal const val SURVEY_IMAGE_HEIGHT = 2400

internal data class PlotPoint(val x: Float, val y: Float, val check: Check)

/** Local equirectangular plot of recorded observations; no road data or interpolation. */
internal fun projectChecks(checks: List<Check>): List<PlotPoint> {
    val valid = checks.filter { c -> c.fix?.let { it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0 } == true }
    if (valid.isEmpty()) return emptyList()
    val anchor = requireNotNull(valid.first().fix).longitude
    val latitudes = valid.map { requireNotNull(it.fix).latitude }
    val midLat = latitudes.average()
    val scale = cos(Math.toRadians(midLat)).coerceAtLeast(0.01)
    val xs = valid.map { c -> ((requireNotNull(c.fix).longitude - anchor + 540) % 360 - 180) * scale }
    val centerX = (xs.min() + xs.max()) / 2
    val centerY = (latitudes.min() + latitudes.max()) / 2
    val span = maxOf(xs.max() - xs.min(), latitudes.max() - latitudes.min(), 0.0002)
    return valid.mapIndexed { i, c ->
        PlotPoint(
            ((xs[i] - centerX) / span + 0.5).toFloat(),
            (0.5 - (latitudes[i] - centerY) / span).toFloat(),
            c,
        )
    }
}

internal data class SurveyImageResult(
    val map: Bitmap,
    val streetPages: List<SurveyStreetFooter> = emptyList(),
    val streets: List<NearbySurveyStreet> = emptyList(),
    val streetNote: Int? = null,
)

internal fun renderSurveyExport(
    context: Context,
    rows: List<Check>,
    layers: ImageLayers,
    basemap: SurveyBasemap? = null,
    testRoads: SurveyRoadIndex? = null,
): SurveyImageResult {
    val e = SurveyExport
    val selected = rows.filter { it.result in layers.statuses }
    val plotted = projectChecks(selected)
    val map = RectF(e.margin, e.mapTop, e.width - e.margin, e.mapTop + (e.width - 2 * e.margin) * e.mapAspect)
    val placed = placeChecks(plotted, map, basemap)
    val reach = influenceRadius(placed, e.coverageMinRadius, e.coverageMaxRadius)
    val weak = findWeakAreaDetails(context, rows, layers, placed, map, reach, basemap, testRoads)
    val streetLayout = layoutSurveyStreets(context, weak.streets, layers.streetDistances)
    val bitmap = createBitmap(SURVEY_IMAGE_WIDTH, streetLayout.inline?.imageHeight ?: SURVEY_IMAGE_HEIGHT)
    val canvas = Canvas(bitmap)
    canvas.scale(e.scale, e.scale)
    canvas.drawColor(e.paper.toArgb())
    SurveyPainter(context, canvas, map).apply {
        drawTitle(context.getString(R.string.image_title), context.getString(R.string.image_counts, plotted.size, selected.count { it.fix == null }))
        drawMap(basemap?.bitmap) {
            if (layers.grid) drawGrid()
            if (layers.coverage && placed.isNotEmpty()) drawCoverage(coverageGrid(placed, map.width(), map.height(), e.coverageCell, reach))
            if (layers.route) drawRoute(placed, reach)
            if (layers.dots) drawDots(placed)
            if (layers.weakAreas) drawWeakAreas(weak.areas, weak.labels)
            drawReadings(placed, layers)
            drawCompass()
        }
        drawLegend(plotted, layers)
        // Only when the image really has hand-placed points, and say how many, so the note is never a blanket claim.
        val manual = plotted.count { it.check.fix?.pickedOnMap == true }
        if (manual > 0) drawNote(context.resources.getQuantityString(R.plurals.image_manual_points, manual, manual, plotted.size))
        // The map itself stays unobstructed, and the license address is printed on the export.
        if (basemap != null || weak.labels.any { it != null }) drawCredit(OSM_PNG_CREDIT)
    }
    streetLayout.inline?.draw(canvas)
    return SurveyImageResult(bitmap, streetLayout.pages, weak.streets, weak.streetNote)
}
