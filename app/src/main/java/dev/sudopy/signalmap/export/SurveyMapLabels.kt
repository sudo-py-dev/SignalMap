package dev.sudopy.signalmap.export

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.toArgb
import dev.sudopy.signalmap.map.MapLabelStyle
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.map.MapName
import dev.sudopy.signalmap.ui.style

private const val LABEL_INSET = 12f

/** A static, full-width PNG has room for smaller street names than the phone's live map. */
internal fun maxSurveyLabelRank(longitudeSpan: Double): Int = when {
    longitudeSpan > 1.5 -> 0
    longitudeSpan > 0.45 -> 1
    longitudeSpan > 0.24 -> 2
    longitudeSpan > 0.14 -> 3
    longitudeSpan > 0.065 -> 4
    else -> 5
}

internal fun Canvas.drawSurveyMapNames(
    anchors: List<Pair<MapName, PointF>>,
    layer: MapLayer,
    pins: Collection<PointF>,
    areaWidth: Float,
    areaHeight: Float,
    detailedStreets: Boolean = false,
) {
    val dark = layer == MapLayer.DARK
    val occupied = mutableListOf<RectF>()
    val seen = mutableSetOf<String>()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        strokeJoin = Paint.Join.ROUND
        strokeWidth = MapLabelStyle.surveyHalo
    }
    val halo = (if (dark) MapLabelStyle.haloDark else MapLabelStyle.haloLight).toArgb()
    val ink = (if (dark) MapLabelStyle.inkDark else MapLabelStyle.inkLight).toArgb()
    fun box(name: MapName, point: PointF): RectF {
        paint.textSize = when (name.rank) {
            5 -> if (detailedStreets) MapLabelStyle.surveyDetailStreetSize else MapLabelStyle.surveyStreetSize
            4 -> if (detailedStreets) MapLabelStyle.surveyDetailStreetSize else MapLabelStyle.surveyDistrictSize
            else -> MapLabelStyle.surveyPlaceSize
        }
        paint.typeface = if (detailedStreets || name.rank < 4) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        val halfWidth = paint.measureText(name.text) / 2 + 5f
        val halfHeight = (paint.descent() - paint.ascent()) / 2 + 3f
        return RectF(point.x - halfWidth, point.y - halfHeight, point.x + halfWidth, point.y + halfHeight)
    }
    fun print(name: MapName, box: RectF) {
        val baseline = box.centerY() - (paint.ascent() + paint.descent()) / 2
        paint.style = Paint.Style.STROKE
        paint.color = halo
        drawText(name.text, box.centerX(), baseline, paint)
        paint.style = Paint.Style.FILL
        paint.color = ink
        drawText(name.text, box.centerX(), baseline, paint)
        occupied.add(box)
        seen.add(name.text)
    }
    for ((name, point) in anchors) {
        if (name.text in seen) continue
        val box = box(name, point)
        // Leave clear space at the rounded clip and around the small marker, without wasting the whole pin area.
        if (box.left < LABEL_INSET || box.top < LABEL_INSET || box.right > areaWidth - LABEL_INSET || box.bottom > areaHeight - LABEL_INSET) continue
        if (occupied.any { RectF.intersects(it, box) }) continue
        // On a wide street page a name anchored near its own check must still
        // print, so only the dot itself (radius 7 plus outline) is kept clear.
        val pinClearance = if (detailedStreets) 10f else 16f
        if (pins.any { pin ->
                val dx = pin.x - pin.x.coerceIn(box.left, box.right)
                val dy = pin.y - pin.y.coerceIn(box.top, box.bottom)
                dx * dx + dy * dy < pinClearance * pinClearance
            }
        ) {
            continue
        }
        print(name, box)
    }
    // A street page always gets a name. Without a free place, the one nearest to a check moves in from the edge.
    val (name, point) = anchors.firstOrNull().takeIf { detailedStreets && seen.isEmpty() } ?: return
    val box = box(name, point)
    box.offset(
        maxOf(LABEL_INSET - box.left, minOf(0f, areaWidth - LABEL_INSET - box.right)),
        maxOf(LABEL_INSET - box.top, minOf(0f, areaHeight - LABEL_INSET - box.bottom)),
    )
    print(name, box)
}
