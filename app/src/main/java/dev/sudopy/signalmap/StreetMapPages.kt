package dev.sudopy.signalmap

// Minimum images: one page covers a whole survey area, roughly 5.3 km x 5.0 km
// at latitude 32. Street names stay readable because the page is rendered on a
// larger canvas (see below), not by zooming the same canvas out: at the widest
// span the map zoom is still about 15, minor streets are drawn, and detailed
// street labels are 72 px tall in the PNG (they were 56 px on the smaller page).
private const val MAX_GROUP_WIDTH = 0.056
private const val MAX_GROUP_HEIGHT = 0.045

// Safety bound only, so a huge survey still splits; the span above is what
// normally decides the page count, not the number of checks.
private const val MAX_CHECKS_PER_PAGE = 500

// Street pages use the 1080x1200 export layout at 3x instead of 2x, so the
// wider span keeps the same street-name size in pixels. 3240x3600 stays below
// common 4096 px bitmap/texture limits; one page bitmap is about 47 MB.
internal const val STREET_MAP_IMAGE_SCALE = 3f
internal const val STREET_MAP_IMAGE_WIDTH = 3240
internal const val STREET_MAP_IMAGE_HEIGHT = 3600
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
        // Split only at a real gap, so checks at the same coordinates stay together.
        // A group over the cap with no gap on the split axis stays one page.
        val gaps = (1 until ordered.size).filter { axis(ordered[it - 1].second) < axis(ordered[it].second) }
        val tooBig = width > MAX_GROUP_WIDTH || height > MAX_GROUP_HEIGHT || group.size > MAX_CHECKS_PER_PAGE
        if (tooBig && gaps.isNotEmpty()) {
            val axisSpan = if (splitLongitude) width else height
            val axisCap = if (splitLongitude) MAX_GROUP_WIDTH else MAX_GROUP_HEIGHT
            val widestGap = gaps.maxBy { axis(ordered[it].second) - axis(ordered[it - 1].second) }
            val split = if (axis(ordered[widestGap].second) - axis(ordered[widestGap - 1].second) >= axisSpan / 5) {
                // A real separation between clusters: never export the empty land between them.
                widestGap
            } else {
                // Uniform spread: fill one page to the span cap instead of halving,
                // which would leave every page half empty and double the images.
                val fill = gaps.lastOrNull { axis(ordered[it - 1].second) - axis(ordered.first().second) <= axisCap }
                if (fill == null || fill >= ordered.size - 1) gaps[gaps.size / 2] else fill
            }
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
