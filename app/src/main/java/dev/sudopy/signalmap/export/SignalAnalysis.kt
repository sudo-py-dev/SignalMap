package dev.sudopy.signalmap.export

import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.Result
import kotlin.math.ceil
import kotlin.math.hypot

/** A check placed on the image, in image units. */
internal data class PlacedCheck(val x: Float, val y: Float, val check: Check)

/** Signal score used for estimates: 3 good, 2 medium, 1 weak, 0 no contact. */
internal val Result.score: Float
    get() = when (this) {
        Result.GOOD -> 3f
        Result.MEDIUM -> 2f
        Result.WEAK -> 1f
        Result.NO_CONTACT -> 0f
    }

/**
 * How far one check's reading is trusted: three times the typical (median) gap between neighbouring checks,
 * kept within [min]..[max], so dense drives get fine detail and sparse ones still connect.
 */
internal fun influenceRadius(points: List<PlacedCheck>, min: Float, max: Float): Float {
    if (points.size < 2) return max
    val nearest = points.indices.map { i ->
        var best = Float.MAX_VALUE
        for (j in points.indices) {
            if (i != j) best = minOf(best, hypot(points[i].x - points[j].x, points[i].y - points[j].y))
        }
        best
    }.sorted()
    return (nearest[nearest.size / 2] * 3f).coerceIn(min, max)
}

/** Estimated score and how much to trust it (0..1) per cell, row by row. */
internal class CoverageGrid(val columns: Int, val rows: Int, val score: FloatArray, val strength: FloatArray)

/**
 * Inverse-distance-weighted estimate of the signal around the checks, on a [width] x [height] area split in
 * [cell]-sized cells. Trust is full near a check and fades to zero at [radius] from the nearest one, so the
 * estimate never paints places nobody checked.
 */
internal fun coverageGrid(points: List<PlacedCheck>, width: Float, height: Float, cell: Float, radius: Float): CoverageGrid {
    val columns = ceil(width / cell).toInt().coerceAtLeast(1)
    val rows = ceil(height / cell).toInt().coerceAtLeast(1)
    val score = FloatArray(columns * rows)
    val strength = FloatArray(columns * rows)
    val soften = cell * cell
    for (row in 0 until rows) {
        val cy = (row + 0.5f) * cell
        for (column in 0 until columns) {
            val cx = (column + 0.5f) * cell
            var weights = 0f
            var sum = 0f
            var nearest = Float.MAX_VALUE
            for (p in points) {
                val d = hypot(p.x - cx, p.y - cy)
                if (d < radius) {
                    val w = 1f / (d * d + soften)
                    weights += w
                    sum += w * p.check.result.score
                    nearest = minOf(nearest, d)
                }
            }
            val i = row * columns + column
            if (weights > 0f) {
                score[i] = sum / weights
                val half = radius / 2
                strength[i] = 1f - ((nearest - half) / half).coerceIn(0f, 1f)
            }
        }
    }
    return CoverageGrid(columns, rows, score, strength)
}

/** One piece of the route between two checks made one after the other. */
internal data class RouteSegment(val from: PlacedCheck, val to: PlacedCheck) {
    /** The weaker end decides the color, so a drop in signal is never hidden. */
    val result: Result get() = if (from.check.result.score <= to.check.result.score) from.check.result else to.check.result
}

/**
 * Joins GPS checks in the order they were made. Spots picked on the map are left out (nobody drove there),
 * and a long pause or a long jump starts a new line instead of drawing across unchecked ground.
 */
internal fun routeSegments(points: List<PlacedCheck>, maxGapMs: Long, maxJump: Float): List<RouteSegment> = points
    .filter { it.check.fix?.pickedOnMap != true }
    .sortedBy { it.check.checkedAtMs }
    .zipWithNext()
    .filter { (a, b) ->
        b.check.checkedAtMs - a.check.checkedAtMs <= maxGapMs && hypot(b.x - a.x, b.y - a.y) <= maxJump
    }
    .map { (a, b) -> RouteSegment(a, b) }

/** A place where weak or no-contact checks gather. */
internal data class WeakArea(val x: Float, val y: Float, val radius: Float, val checks: List<Check>) {
    val count get() = checks.size
}

/**
 * Groups weak and no-contact checks that lie within [link] of each other (chained), and returns each group of
 * at least [minChecks] as a circle around it. One bad reading alone is not called an area.
 */
internal fun weakAreas(points: List<PlacedCheck>, link: Float, padding: Float, minChecks: Int = 2): List<WeakArea> {
    val weak = points.filter { it.check.result.score <= Result.WEAK.score }
    val seen = BooleanArray(weak.size)
    val areas = mutableListOf<WeakArea>()
    for (start in weak.indices) {
        if (seen[start]) continue
        seen[start] = true
        val group = mutableListOf(start)
        var next = 0
        while (next < group.size) {
            val p = weak[group[next++]]
            for (j in weak.indices) {
                if (!seen[j] && hypot(weak[j].x - p.x, weak[j].y - p.y) <= link) {
                    seen[j] = true
                    group += j
                }
            }
        }
        if (group.size < minChecks) continue
        val cx = group.map { weak[it].x }.average().toFloat()
        val cy = group.map { weak[it].y }.average().toFloat()
        val reach = group.maxOf { hypot(weak[it].x - cx, weak[it].y - cy) }
        areas += WeakArea(cx, cy, reach + padding, group.map { weak[it].check })
    }
    return areas.sortedByDescending { it.count }
}
