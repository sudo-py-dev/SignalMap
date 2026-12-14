package dev.sudopy.signalmap

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface

/** A static, full-width PNG has room for smaller street names than the phone's live map. */
internal fun maxSurveyLabelRank(longitudeSpan: Double): Int = when {
    longitudeSpan > 1.5 -> 0
    longitudeSpan > 0.45 -> 1
    longitudeSpan > 0.24 -> 2
    longitudeSpan > 0.14 -> 3
    longitudeSpan > 0.065 -> 4
    else -> 5
}

internal fun Canvas.drawSurveyMapNames(anchors: List<Pair<MapName, PointF>>, layer: MapLayer, pins: Collection<PointF>) {
    val dark = layer == MapLayer.DARK
    val occupied = mutableListOf<RectF>()
    val seen = mutableSetOf<String>()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 3f
    }
    val halo = if (dark) Color.rgb(25, 33, 46) else Color.WHITE
    val ink = if (dark) Color.rgb(245, 247, 251) else Color.rgb(45, 57, 73)
    for ((name, point) in anchors) {
        if (name.text in seen) continue
        paint.textSize = when (name.rank) {
            5 -> 16f
            4 -> 18f
            else -> 22f
        }
        paint.typeface = if (name.rank < 4) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        val baseline = point.y - (paint.ascent() + paint.descent()) / 2
        val halfWidth = paint.measureText(name.text) / 2 + 5f
        val box = RectF(point.x - halfWidth, baseline + paint.ascent() - 3f, point.x + halfWidth, baseline + paint.descent() + 3f)
        // Leave clear space at the rounded clip and around the 23 px marker, without wasting the whole pin area.
        if (box.left < 12f || box.top < 12f || box.right > width - 12f || box.bottom > height - 12f) continue
        if (occupied.any { RectF.intersects(it, box) }) continue
        if (pins.any { pin ->
                val dx = pin.x - pin.x.coerceIn(box.left, box.right)
                val dy = pin.y - pin.y.coerceIn(box.top, box.bottom)
                dx * dx + dy * dy < 26f * 26f
            }
        ) {
            continue
        }
        paint.style = Paint.Style.STROKE
        paint.color = halo
        drawText(name.text, point.x, baseline, paint)
        paint.style = Paint.Style.FILL
        paint.color = ink
        drawText(name.text, point.x, baseline, paint)
        occupied.add(box)
        seen.add(name.text)
    }
}
