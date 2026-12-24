package dev.sudopy.signalmap.export

import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.map.MapName
import dev.sudopy.signalmap.map.mercatorDegrees
import dev.sudopy.signalmap.offline.MapRegion
import dev.sudopy.signalmap.offline.OfflineRegionBounds
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

// Minimum images, map only: a street page is a full-bleed map with no white
// frame, title band or legend burned into the PNG. The canvas aspect follows
// the cluster's bounding box (clamped), and the whole pixel budget of the old
// 3240x3600 page is spent on map, so one page covers more ground at the same
// map zoom (about 15) and the same 72 px street labels.
internal const val STREET_MAP_IMAGE_SCALE = 3f
internal const val STREET_MAP_SNAPSHOT_PADDING_UNITS = 24

// Canvas budget in layout units, drawn at STREET_MAP_IMAGE_SCALE: the same
// area as the old 1080x1200 page (about 47 MB as a bitmap), with no side over
// 1536 units (4608 px) so elongated clusters still fit one image.
private const val MAX_CANVAS_UNITS = 1536
private const val CANVAS_AREA_UNITS = 1080.0 * 1200.0
private const val MIN_CANVAS_ASPECT = 0.4
private const val MAX_CANVAS_ASPECT = 2.5

// Zoom floor in layout units per degree of longitude (Mercator degrees for
// latitude). This is the old page's widest fit: 860 usable units over a
// 0.0569 degree span, which is map zoom about 15, where minor streets are
// drawn. A group that would need a smaller value splits into more pages
// instead of shrinking street names.
private const val MIN_UNITS_PER_DEGREE = 15114.0
private const val MAX_SPAN_DEGREES = (MAX_CANVAS_UNITS - 2 * STREET_MAP_SNAPSHOT_PADDING_UNITS) / MIN_UNITS_PER_DEGREE

// Safety bound only, so a huge survey still splits; the zoom floor above is
// what normally decides the page count, not the number of checks.
private const val MAX_CHECKS_PER_PAGE = 500
private const val MIN_VIEW_WIDTH = 0.0018
private const val MIN_VIEW_HEIGHT = 0.0014
private const val LABEL_MARGIN = 0.00045

internal data class StreetMapPage(
    val rows: List<Check>,
    val pointBounds: OfflineRegionBounds,
    val viewport: OfflineRegionBounds,
    val region: MapRegion?,
    val streetNames: List<MapName> = emptyList(),
)

internal data class StreetMapPlan(val pages: List<StreetMapPage>, val unmapped: Int) {
    val mapped get() = pages.sumOf { it.rows.size }
}

/** Physical PNG size of a street page; the aspect follows the cluster, so pages differ. */
internal data class StreetMapPageSize(val width: Int, val height: Int)

private fun canvasUnitsForAspect(aspect: Double): Pair<Int, Int> {
    val clamped = aspect.coerceIn(MIN_CANVAS_ASPECT, MAX_CANVAS_ASPECT)
    var width = sqrt(CANVAS_AREA_UNITS * clamped)
    var height = CANVAS_AREA_UNITS / width
    if (width > MAX_CANVAS_UNITS) {
        width = MAX_CANVAS_UNITS.toDouble()
        height = width / clamped
    }
    if (height > MAX_CANVAS_UNITS) {
        height = MAX_CANVAS_UNITS.toDouble()
        width = height * clamped
    }
    var widthUnits = width.roundToInt()
    var heightUnits = height.roundToInt()
    // Rounding both sides up must not spend more than the pixel budget.
    while (widthUnits.toDouble() * heightUnits > CANVAS_AREA_UNITS) {
        if (widthUnits >= heightUnits) widthUnits-- else heightUnits--
    }
    return widthUnits to heightUnits
}

/** Layout-unit canvas for a page viewport: full budget, aspect from the cluster bounds. */
internal fun streetMapCanvasUnits(viewport: OfflineRegionBounds): Pair<Int, Int> {
    val widthDegrees = viewport.east - viewport.west
    val heightDegrees = mercatorDegrees(viewport.north) - mercatorDegrees(viewport.south)
    return canvasUnitsForAspect(widthDegrees / heightDegrees)
}

internal fun StreetMapPage.imageSize(): StreetMapPageSize {
    val (widthUnits, heightUnits) = streetMapCanvasUnits(viewport)
    val scale = STREET_MAP_IMAGE_SCALE.toInt()
    return StreetMapPageSize(widthUnits * scale, heightUnits * scale)
}

/** Map zoom of a page in layout units per degree; pages are planned to stay at or above the floor. */
internal fun streetMapUnitsPerDegree(viewport: OfflineRegionBounds): Double {
    val (widthUnits, heightUnits) = streetMapCanvasUnits(viewport)
    val usableWidth = widthUnits - 2 * STREET_MAP_SNAPSHOT_PADDING_UNITS
    val usableHeight = heightUnits - 2 * STREET_MAP_SNAPSHOT_PADDING_UNITS
    return minOf(
        usableWidth / (viewport.east - viewport.west),
        usableHeight / (mercatorDegrees(viewport.north) - mercatorDegrees(viewport.south)),
    )
}

private fun fitsAtZoomFloor(widthDegrees: Double, heightDegrees: Double): Boolean {
    val (widthUnits, heightUnits) = canvasUnitsForAspect(widthDegrees / heightDegrees)
    return widthDegrees * MIN_UNITS_PER_DEGREE <= widthUnits - 2 * STREET_MAP_SNAPSHOT_PADDING_UNITS &&
        heightDegrees * MIN_UNITS_PER_DEGREE <= heightUnits - 2 * STREET_MAP_SNAPSHOT_PADDING_UNITS
}

/** Largest span on one axis that still fits at the zoom floor beside [otherDegrees], or 0 if that side alone is too big. */
private fun axisSpanCap(otherDegrees: Double, longitudeAxis: Boolean): Double {
    fun fits(span: Double) = if (longitudeAxis) fitsAtZoomFloor(span, otherDegrees) else fitsAtZoomFloor(otherDegrees, span)
    if (!fits(0.0001)) return 0.0
    var low = 0.0
    var high = MAX_SPAN_DEGREES
    repeat(40) {
        val mid = (low + high) / 2
        if (fits(mid)) low = mid else high = mid
    }
    return low
}

/** This page view and wider ones around it, as long as street names stay readable and the map has the area. */
internal fun StreetMapPage.widerViews(): Sequence<OfflineRegionBounds> = generateSequence(viewport) { view ->
    val x = (view.east - view.west) / 4
    val y = (view.north - view.south) / 4
    OfflineRegionBounds(view.west - x, view.south - y, view.east + x, view.north + y).takeIf {
        fitsAtZoomFloor(it.east - it.west, mercatorDegrees(it.north) - mercatorDegrees(it.south)) && region?.bounds?.covers(it) == true
    }
}

private fun OfflineRegionBounds.covers(other: OfflineRegionBounds): Boolean = west <= other.west && south <= other.south && east >= other.east && north >= other.north

private fun viewportFor(points: OfflineRegionBounds): OfflineRegionBounds {
    val xPad = maxOf(LABEL_MARGIN, (MIN_VIEW_WIDTH - (points.east - points.west)) / 2)
    val yPad = maxOf(LABEL_MARGIN, (MIN_VIEW_HEIGHT - (points.north - points.south)) / 2)
    return OfflineRegionBounds(points.west - xPad, points.south - yPad, points.east + xPad, points.north + yPad)
}

/** Partition the checks themselves, then give each occupied cluster a padded full-bleed view. */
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
        val viewport = viewportFor(points)
        val widthDegrees = viewport.east - viewport.west
        val heightDegrees = mercatorDegrees(viewport.north) - mercatorDegrees(viewport.south)
        val tooBig = !fitsAtZoomFloor(widthDegrees, heightDegrees) || group.size > MAX_CHECKS_PER_PAGE
        // Split along the longer side in Mercator degrees, so a tall cluster
        // is never cut across its short side into thin fragments.
        val splitLongitude = widthDegrees >= heightDegrees
        fun axis(fix: GpsFix): Double = if (splitLongitude) fix.longitude else fix.latitude
        val ordered = group.sortedBy { axis(it.second) }
        // Split only at a real gap, so checks at the same coordinates stay together.
        val gaps = (1 until ordered.size).filter { axis(ordered[it - 1].second) < axis(ordered[it].second) }
        if (tooBig && gaps.isNotEmpty()) {
            val axisSpan = axis(ordered.last().second) - axis(ordered.first().second)
            val widestGap = gaps.maxBy { axis(ordered[it].second) - axis(ordered[it - 1].second) }
            val split = if (axis(ordered[widestGap].second) - axis(ordered[widestGap - 1].second) >= axisSpan / 5) {
                // A real separation between clusters: never export the empty land between them.
                widestGap
            } else {
                // Fill one page to the largest span that fits at the zoom floor
                // beside the other side, instead of halving into half-empty pages.
                // When the other side alone is too big, cut a full-width strip and
                // let the next split divide it along the other axis.
                val spanDegrees = if (splitLongitude) widthDegrees else heightDegrees
                val cap = axisSpanCap(if (splitLongitude) heightDegrees else widthDegrees, splitLongitude)
                    .takeIf { it > 0 } ?: MAX_SPAN_DEGREES
                val target = if (spanDegrees <= 2 * cap) minOf(cap, spanDegrees / 2) else cap
                val midLatitude = (points.south + points.north) / 2
                val degreesPerAxisUnit = if (splitLongitude) 1.0 else 1.0 / cos(Math.toRadians(midLatitude))
                val fill = gaps.lastOrNull {
                    it <= MAX_CHECKS_PER_PAGE &&
                        (axis(ordered[it - 1].second) - axis(ordered.first().second)) * degreesPerAxisUnit <= target
                }
                fill ?: gaps[gaps.size / 2]
            }
            pending.add(ordered.subList(0, split))
            pending.add(ordered.subList(split, ordered.size))
        } else {
            val region = regions.firstOrNull { it.bounds.covers(viewport) } ?: regions.firstOrNull { it.bounds.covers(points) }
            pages.add(StreetMapPage(group.map { it.first }.sortedBy { it.checkedAtMs }, points, viewport, region))
        }
    }
    return StreetMapPlan(pages.sortedWith(compareByDescending<StreetMapPage> { it.pointBounds.north }.thenBy { it.pointBounds.west }), unmapped)
}

internal fun streetMapPageFilename(number: Int, total: Int): String = "SignalMap-street-map-${number.toString().padStart(total.toString().length.coerceAtLeast(2), '0')}.png"
