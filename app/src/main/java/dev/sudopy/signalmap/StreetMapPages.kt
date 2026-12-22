package dev.sudopy.signalmap

import kotlin.math.ceil
import kotlin.math.floor

// One printed street-detail tile, with geographic proportions suited to the bundled maps.
private const val PANE_WIDTH = 0.006
private const val PANE_HEIGHT = 0.0045
private const val EDGE_OVERLAP = 0.12
private const val MAX_STREET_PAGES = 400

internal data class StreetMapPage(val rows: List<Check>, val core: OfflineRegionBounds, val viewport: OfflineRegionBounds, val region: MapRegion?)

internal data class StreetMapPlan(val pages: List<StreetMapPage>, val unmapped: Int, val areaTooLarge: Boolean = false) {
    val mapped get() = pages.sumOf { it.rows.size }
}

private fun OfflineRegionBounds.covers(other: OfflineRegionBounds): Boolean = west <= other.west && south <= other.south && east >= other.east && north >= other.north

/** The core rectangles tile the complete survey envelope. Overlap is rendering context, not a second copy of a dot. */
internal fun streetMapPlan(rows: List<Check>, regions: List<MapRegion>): StreetMapPlan {
    val positioned = rows.mapNotNull { row ->
        val fix = row.fix ?: return@mapNotNull null
        if (fix.latitude in -90.0..90.0 && fix.longitude in -180.0..180.0) row to fix else null
    }
    val unmapped = rows.size - positioned.size
    if (positioned.isEmpty()) return StreetMapPlan(emptyList(), unmapped)
    val minLat = positioned.minOf { it.second.latitude }
    val maxLat = positioned.maxOf { it.second.latitude }
    val minLon = positioned.minOf { it.second.longitude }
    val maxLon = positioned.maxOf { it.second.longitude }
    fun count(span: Double, step: Double) = ceil(span / step).toInt().coerceAtLeast(1)
    // Slightly wider street-detail pages keep moderately large surveys practical without lowering text size.
    val scale = listOf(1.0, 1.5, 2.0).firstOrNull {
        count(maxLat - minLat, PANE_HEIGHT * it).toLong() * count(maxLon - minLon, PANE_WIDTH * it) <= MAX_STREET_PAGES
    } ?: return StreetMapPlan(emptyList(), unmapped, areaTooLarge = true)
    val dx = PANE_WIDTH * scale
    val dy = PANE_HEIGHT * scale
    val nx = count(maxLon - minLon, dx)
    val ny = count(maxLat - minLat, dy)
    val west = ((minLon + maxLon - nx * dx) / 2).coerceIn(-180.0, 180.0 - nx * dx)
    val south = ((minLat + maxLat - ny * dy) / 2).coerceIn(-90.0, 90.0 - ny * dy)
    val buckets = Array(nx * ny) { mutableListOf<Check>() }
    positioned.forEach { (row, fix) ->
        val x = floor((fix.longitude - west) / dx).toInt().coerceIn(0, nx - 1)
        val y = floor((fix.latitude - south) / dy).toInt().coerceIn(0, ny - 1)
        buckets[y * nx + x].add(row)
    }
    val pages = buildList {
        for (y in ny - 1 downTo 0) {
            for (x in 0 until nx) {
                val core = OfflineRegionBounds(west + x * dx, south + y * dy, west + (x + 1) * dx, south + (y + 1) * dy)
                val viewport = OfflineRegionBounds(
                    (core.west - dx * EDGE_OVERLAP).coerceAtLeast(-180.0),
                    (core.south - dy * EDGE_OVERLAP).coerceAtLeast(-90.0),
                    (core.east + dx * EDGE_OVERLAP).coerceAtMost(180.0),
                    (core.north + dy * EDGE_OVERLAP).coerceAtMost(90.0),
                )
                val region = regions.firstOrNull { it.bounds.covers(viewport) } ?: regions.firstOrNull { it.bounds.covers(core) }
                add(StreetMapPage(buckets[y * nx + x], core, viewport, region))
            }
        }
    }
    return StreetMapPlan(pages, unmapped)
}

internal fun streetMapPageFilename(number: Int, total: Int): String = "SignalMap-street-map-${number.toString().padStart(total.toString().length.coerceAtLeast(2), '0')}.png"
