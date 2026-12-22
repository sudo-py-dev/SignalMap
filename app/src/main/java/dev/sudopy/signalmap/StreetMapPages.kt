package dev.sudopy.signalmap

// Village scale, like the live map at a readable zoom: many checks per page, not one crop per check.
// At latitude 32 this span is roughly 1.5 km x 1.4 km; the 2160px-wide export keeps street names readable.
private const val MAX_GROUP_WIDTH = 0.016
private const val MAX_GROUP_HEIGHT = 0.013
// A page denser than this splits even inside the span, so labels stay readable in a dense survey.
private const val MAX_CHECKS_PER_PAGE = 40
private const val MIN_VIEW_WIDTH = 0.0018
private const val MIN_VIEW_HEIGHT = 0.0014
private const val LABEL_MARGIN = 0.00045

internal data class StreetMapPage(val rows: List<Check>, val pointBounds: OfflineRegionBounds, val viewport: OfflineRegionBounds, val region: MapRegion?)

internal data class StreetMapPlan(val pages: List<StreetMapPage>, val unmapped: Int) {
    val mapped get() = pages.sumOf { it.rows.size }
}

private fun OfflineRegionBounds.covers(other: OfflineRegionBounds): Boolean = west <= other.west && south <= other.south && east >= other.east && north >= other.north

/** Partition the checks themselves, then give each occupied cluster a padded view. No intermediate empty land is exported. */
internal fun streetMapPlan(rows: List<Check>, regions: List<MapRegion>): StreetMapPlan {
    val positioned = rows.mapNotNull { row ->
        val fix = row.fix ?: return@mapNotNull null
        if (fix.latitude in -90.0..90.0 && fix.longitude in -180.0..180.0) row to fix else null
    }
    val unmapped = rows.size - positioned.size
    if (positioned.isEmpty()) return StreetMapPlan(emptyList(), unmapped)
    val pending = ArrayDeque(listOf(positioned))
    val pages = mutableListOf<StreetMapPage>()
    while (pending.isNotEmpty()) {
        val group = pending.removeLast()
        val points = OfflineRegionBounds(
            group.minOf { it.second.longitude },
            group.minOf { it.second.latitude },
            group.maxOf { it.second.longitude },
            group.maxOf { it.second.latitude },
        )
        val width = points.east - points.west
        val height = points.north - points.south
        val splitLongitude = width / MAX_GROUP_WIDTH >= height / MAX_GROUP_HEIGHT
        fun axis(fix: GpsFix): Double = if (splitLongitude) fix.longitude else fix.latitude
        val ordered = group.sortedBy { axis(it.second) }
        // Split only at a real gap, so checks at the same coordinates stay on the same page.
        // A group over the per-page cap but with no gap on the split axis (all one fix) stays one page.
        val gaps = (1 until ordered.size).filter { axis(ordered[it - 1].second) < axis(ordered[it].second) }
        if ((width > MAX_GROUP_WIDTH || height > MAX_GROUP_HEIGHT || group.size > MAX_CHECKS_PER_PAGE) && gaps.isNotEmpty()) {
            // Keep large groups balanced by distinct positions, even if many checks share one fix.
            val trim = if (gaps.size > 32) gaps.size / 4 else 0
            val split = gaps.subList(trim, gaps.size - trim).maxWithOrNull(
                compareBy<Int> { axis(ordered[it].second) - axis(ordered[it - 1].second) }
                    .thenBy { -kotlin.math.abs(it - ordered.size / 2) },
            ) ?: error("Cannot split a spread group of checks")
            pending.add(ordered.subList(0, split))
            pending.add(ordered.subList(split, ordered.size))
        } else {
            val xPad = maxOf(LABEL_MARGIN, (MIN_VIEW_WIDTH - width) / 2)
            val yPad = maxOf(LABEL_MARGIN, (MIN_VIEW_HEIGHT - height) / 2)
            val viewport = OfflineRegionBounds(points.west - xPad, points.south - yPad, points.east + xPad, points.north + yPad)
            val region = regions.firstOrNull { it.bounds.covers(viewport) } ?: regions.firstOrNull { it.bounds.covers(points) }
            pages.add(StreetMapPage(group.map { it.first }.sortedBy { it.checkedAtMs }, points, viewport, region))
        }
    }
    return StreetMapPlan(pages.sortedWith(compareByDescending<StreetMapPage> { it.pointBounds.north }.thenBy { it.pointBounds.west }), unmapped)
}

internal fun streetMapPageFilename(number: Int, total: Int): String = "SignalMap-street-map-${number.toString().padStart(total.toString().length.coerceAtLeast(2), '0')}.png"
