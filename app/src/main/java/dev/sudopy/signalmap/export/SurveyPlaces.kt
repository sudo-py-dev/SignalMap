package dev.sudopy.signalmap.export

import android.content.Context
import android.graphics.RectF
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.map.MapNames
import dev.sudopy.signalmap.offline.PublishedMapRegions
import java.io.IOException

/** Every check in map units, so all layers of one image share the same positions. */
internal fun placeChecks(plotted: List<PlotPoint>, map: RectF, basemap: SurveyBasemap?): List<PlacedCheck> {
    val e = SurveyExport
    return plotted.map { point ->
        val mapped = basemap?.points?.get(point.check.id)
        val x = if (basemap != null && mapped != null) {
            mapped.x * map.width() / basemap.bitmap.width
        } else {
            map.width() * (e.fallbackX + e.fallbackSpanX * point.x)
        }
        val y = if (basemap != null && mapped != null) {
            mapped.y * map.height() / basemap.bitmap.height
        } else {
            map.height() * (e.fallbackY + e.fallbackSpanY * point.y)
        }
        PlacedCheck(x, y, point.check)
    }
}

/** The weak areas of one image with the street or place name for each. */
internal data class WeakAreaDetails(
    val areas: List<WeakArea>,
    val labels: List<String?>,
)

internal fun findWeakAreaDetails(
    context: Context,
    rows: List<Check>,
    layers: ImageLayers,
    placed: List<PlacedCheck>,
    map: RectF,
    reach: Float,
    basemap: SurveyBasemap?,
): WeakAreaDetails {
    val areas = if (layers.weakAreas) weakAreas(placed, link = reach, padding = SurveyExport.weakAreaPadding) else emptyList()
    val labelPoints = if (layers.weakAreas) {
        areas.map { area -> basemap?.streetPointAt(area.x, area.y, map.width(), map.height()) ?: area.checkCenter() }
    } else {
        emptyList()
    }
    val windows = labelPoints.filterNotNull().filter { point ->
        PublishedMapRegions.any { it.bounds.includes(point.latitude, point.longitude) }
    }.map(::weakAreaStreetWindow)
    val streets = if (windows.isNotEmpty()) {
        try {
            loadNamedStreets(context, windows.asSequence().flatMap { it.tiles() }.toSet())
        } catch (_: IOException) {
            null
        }
    } else {
        null
    }
    val cityNames by lazy {
        try {
            MapNames.loadFromAssets(context).filter { it.rank <= 1 }
        } catch (_: IOException) {
            emptyList()
        }
    }
    val labels = labelPoints.map { point -> point?.let { streets?.nearest(weakAreaStreetWindow(it)) ?: nearestWeakAreaCity(it, cityNames) } }
    return WeakAreaDetails(areas, labels)
}
