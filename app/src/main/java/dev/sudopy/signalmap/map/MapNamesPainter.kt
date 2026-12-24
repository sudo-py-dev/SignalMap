package dev.sudopy.signalmap.map

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.toArgb
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.ui.style
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import kotlin.math.floor

internal fun Result.promotesLiveLabels(): Boolean = this == Result.WEAK || this == Result.MEDIUM

private data class LiveNameAnchor(val name: MapName, val point: PointF, val pinDistanceSquared: Float)

internal fun Canvas.drawMapNames(
    names: LiveMapNameIndex,
    bounds: LatLngBounds,
    dark: Boolean,
    scale: Float,
    pins: Collection<PointF>,
    priorityPins: Collection<PointF>,
    viewportWidth: Float,
    viewportHeight: Float,
    project: (LatLng) -> PointF,
) {
    val span = bounds.longitudeEast - bounds.longitudeWest
    val placeRank = when {
        span > 1.5 -> 0
        span > 0.45 -> 1
        span > 0.12 -> 2
        else -> 3
    }
    val majorBudget = when {
        span > 0.12 -> 0
        span > 0.08 -> 4
        span > 0.055 -> 7
        span > 0.025 -> 12
        else -> 48
    }
    val localBudget = when {
        span > 0.07 -> 0
        span > 0.05 -> 3
        span > 0.035 -> 6
        span > 0.025 -> 12
        else -> 48
    }
    val prioritize = priorityPins.isNotEmpty() && span <= 0.14
    val radius = 96 * scale
    val radiusSquared = radius * radius
    fun cell(value: Float) = floor(value / radius).toInt()
    val priorityByCell = if (prioritize) priorityPins.groupBy { cell(it.x) to cell(it.y) } else emptyMap()
    val occupied = mutableListOf<RectF>()
    val seen = mutableSetOf<String>()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        strokeJoin = Paint.Join.ROUND
        strokeWidth = MapLabelStyle.liveHalo * scale
    }

    fun anchors(rank: Int, measurePinDistance: Boolean = false) = names.visible(rank, bounds).map { name ->
        val point = project(LatLng(name.latitude, name.longitude))
        var distance = Float.POSITIVE_INFINITY
        if (measurePinDistance) {
            val x = cell(point.x)
            val y = cell(point.y)
            for (row in y - 1..y + 1) {
                for (column in x - 1..x + 1) {
                    for (pin in priorityByCell[column to row].orEmpty()) {
                        val dx = pin.x - point.x
                        val dy = pin.y - point.y
                        distance = minOf(distance, dx * dx + dy * dy)
                    }
                }
            }
        }
        LiveNameAnchor(name, point, distance)
    }

    fun draw(anchors: Sequence<LiveNameAnchor>, budget: Int) {
        var remaining = budget
        for ((name, point) in anchors) {
            if (remaining == 0 || seen.size >= 48) break
            if (name.text in seen) continue
            val street = name.rank >= 4
            paint.typeface = if (street) Typeface.DEFAULT else Typeface.DEFAULT_BOLD
            paint.textSize = (if (street) MapLabelStyle.liveStreetSize else MapLabelStyle.livePlaceSize) * scale
            val halfWidth = paint.measureText(name.text) / 2 + 6 * scale
            val halfHeight = paint.textSize * 0.85f
            val box = RectF(point.x - halfWidth, point.y - halfHeight, point.x + halfWidth, point.y + halfHeight)
            if (box.left < 0 || box.top < 0 || box.right > viewportWidth || box.bottom > viewportHeight) continue
            if (occupied.any { RectF.intersects(it, box) }) continue
            box.inset(-11 * scale, -11 * scale)
            if (pins.any { box.contains(it.x, it.y) }) continue
            occupied.add(box)
            seen.add(name.text)
            remaining--
            val baseline = point.y - (paint.ascent() + paint.descent()) / 2
            paint.style = Paint.Style.STROKE
            paint.color = (if (dark) MapLabelStyle.haloDark else MapLabelStyle.haloLight).toArgb()
            drawText(name.text, point.x, baseline, paint)
            paint.style = Paint.Style.FILL
            paint.color = (if (dark) MapLabelStyle.inkDark else MapLabelStyle.inkLight).toArgb()
            drawText(name.text, point.x, baseline, paint)
        }
    }

    fun nearPins(anchors: Sequence<LiveNameAnchor>) = anchors.filter { it.pinDistanceSquared <= radiusSquared }.sortedBy { it.pinDistanceSquared }

    // Keep broad place context, then give nearby smaller places and important roads first pick.
    for (rank in 0..minOf(placeRank, 1)) draw(anchors(rank), 48)
    if (prioritize) {
        draw(nearPins(anchors(2, true) + anchors(3, true)), 4)
    }
    if (placeRank >= 2) draw(anchors(2), 48)
    if (majorBudget > 0) draw(anchors(4) + anchors(LiveMapNameIndex.ROUTE_REFS), majorBudget)
    if (prioritize) draw(nearPins(anchors(5, true)), if (span > 0.07) 4 else 8)
    if (placeRank >= 3) draw(anchors(3), 48)
    if (localBudget > 0) draw(anchors(5), localBudget)
}
