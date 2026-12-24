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

/** The weak areas of one image with the street or place name for each, and the unlabeled streets near them. */
internal data class WeakAreaDetails(
    val areas: List<WeakArea>,
    val labels: List<String?>,
    val streets: List<NearbySurveyStreet>,
    val streetNote: Int?,
)

internal fun findWeakAreaDetails(
    context: Context,
    rows: List<Check>,
    layers: ImageLayers,
    placed: List<PlacedCheck>,
    map: RectF,
    reach: Float,
    basemap: SurveyBasemap?,
    testRoads: SurveyRoadIndex?,
): WeakAreaDetails {
    val areas = if (layers.weakAreas || layers.nearbyStreets) weakAreas(placed, link = reach, padding = SurveyExport.weakAreaPadding) else emptyList()
    val circles = if (layers.nearbyStreets && basemap != null) {
        areas.mapIndexedNotNull { index, area ->
            val center = basemap.streetPointAt(area.x, area.y, map.width(), map.height()) ?: return@mapIndexedNotNull null
            val fixes = area.checks.mapNotNull { it.fix?.streetPoint() }.distinct()
            if (fixes.size < 2) return@mapIndexedNotNull null
            val radius = fixes.maxOf { it.distanceTo(center) }
            SurveyStreetCircle(index + 1, center, radius, area.checks)
        }
    } else {
        emptyList()
    }
    val labelPoints = if (layers.weakAreas) {
        areas.map { area -> basemap?.streetPointAt(area.x, area.y, map.width(), map.height()) ?: area.checkCenter() }
    } else {
        emptyList()
    }
    val windows = buildList {
        if (circles.isNotEmpty()) addAll(surveyStreetWindows(circles, rows))
        labelPoints.filterNotNull().filter { point ->
            PublishedMapRegions.any { it.bounds.includes(point.latitude, point.longitude) }
        }.mapTo(this, ::weakAreaStreetWindow)
    }
    val roads = if (windows.isNotEmpty()) {
        try {
            testRoads ?: loadSurveyRoadIndex(context, windows)
        } catch (_: IOException) {
            null
        }
    } else {
        null
    }
    val streets = if (roads != null && basemap != null) streetsAtWeakCircles(circles, rows, roads, basemap.printedNames) else emptyList()
    val streetNote = when {
        !layers.nearbyStreets || streets.isNotEmpty() -> null
        basemap == null -> R.string.image_street_map_required
        circles.isEmpty() -> R.string.image_street_no_circles
        roads == null -> R.string.image_street_index_unavailable
        else -> R.string.image_street_none
    }
    val cityNames by lazy {
        try {
            MapNames.loadFromAssets(context).filter { it.rank <= 1 }
        } catch (_: IOException) {
            emptyList()
        }
    }
    val labels = labelPoints.map { point -> point?.let { roads?.nearestWeakAreaStreet(it) ?: nearestWeakAreaCity(it, cityNames) } }
    return WeakAreaDetails(areas, labels, streets, streetNote)
}
