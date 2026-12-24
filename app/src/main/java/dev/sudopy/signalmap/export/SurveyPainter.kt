package dev.sudopy.signalmap.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.withClip
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.check.text
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.data.signalLabel
import dev.sudopy.signalmap.ui.style
import java.text.NumberFormat

/** Draws one survey image. Every size is in the 1080 wide layout units of [SurveyExport]. */
internal class SurveyPainter(private val context: Context, private val canvas: Canvas, private val map: RectF) {
    private val e = SurveyExport
    private val rtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val ink = e.ink.toArgb()
    private val soft = e.soft.toArgb()
    private val start = if (rtl) e.width - e.margin else e.margin
    private val direction = if (rtl) -1f else 1f

    fun drawTitle(title: String, counts: String) {
        text(title, start, e.titleBaseline, e.titleSize, ink, true)
        text(counts, start, e.subtitleBaseline, e.subtitleSize, soft)
    }

    /** Runs [content] clipped to the rounded map frame, over the street map when there is one. */
    fun drawMap(basemap: Bitmap?, content: SurveyPainter.() -> Unit) {
        canvas.withClip(Path().apply { addRoundRect(map, e.mapCorner, e.mapCorner, Path.Direction.CW) }) {
            paint.color = e.mapFallback.toArgb()
            drawRect(map, paint)
            basemap?.let { drawBitmap(it, null, map, Paint(Paint.FILTER_BITMAP_FLAG)) }
            content()
        }
    }

    fun drawGrid() {
        paint.color = e.grid.toArgb()
        paint.strokeWidth = e.gridStroke
        val step = map.width() / e.gridCells
        for (line in 1 until e.gridCells) {
            canvas.drawLine(map.left + line * step, map.top, map.left + line * step, map.bottom, paint)
        }
        var y = map.top + step
        while (y < map.bottom) {
            canvas.drawLine(map.left, y, map.right, y, paint)
            y += step
        }
    }

    fun drawCoverage(grid: CoverageGrid) = canvas.drawCoverage(map, grid)

    /** Joins checks in the order they were made. */
    fun drawRoute(placed: List<PlacedCheck>, reach: Float) {
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        val segments = routeSegments(placed, e.routeMaxGapMs, reach * 2)
        // A white casing under the colored line keeps it readable on any street map.
        line.color = e.dotRing.toArgb()
        line.strokeWidth = e.routeStroke + 2 * e.routeCasing
        segments.forEach { canvas.drawLine(map.left + it.from.x, map.top + it.from.y, map.left + it.to.x, map.top + it.to.y, line) }
        line.strokeWidth = e.routeStroke
        segments.forEach {
            line.color = it.result.style.ink.toArgb()
            canvas.drawLine(map.left + it.from.x, map.top + it.from.y, map.left + it.to.x, map.top + it.to.y, line)
        }
    }

    fun drawDots(placed: List<PlacedCheck>) = placed.forEach {
        canvas.drawResultDot(paint, it.check.result, map.left + it.x, map.top + it.y, e.dotRadius, elevated = true)
    }

    fun drawWeakAreas(areas: List<WeakArea>, areaLabels: List<String?>) {
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = e.weakAreaStroke
            pathEffect = DashPathEffect(floatArrayOf(e.weakAreaDash, e.weakAreaDash * 0.6f), 0f)
        }
        areas.forEach { area ->
            ring.color = Result.WEAK.style.ink.toArgb()
            canvas.drawCircle(map.left + area.x, map.top + area.y, area.radius, ring)
        }
        areas.forEachIndexed { index, area ->
            annotation(
                areaLabels[index] ?: context.getString(R.string.image_weak_area_name_unavailable),
                map.left + area.x + area.radius,
                map.top + area.y - area.radius,
            )
        }
    }

    fun drawReadings(placed: List<PlacedCheck>, layers: ImageLayers) {
        placed.forEach { point ->
            val x = map.left + point.x
            val y = map.top + point.y
            val signal = if (layers.rssi) point.check.signalLabel(context) else null
            signal?.let { annotation(it, x, y) }
            if (layers.coordinates) {
                point.check.fix?.let {
                    annotation(
                        context.getString(R.string.image_coordinates, it.latitude, it.longitude),
                        x,
                        if (signal == null) {
                            y
                        } else if (y > map.bottom - e.annotationStack) {
                            y - e.annotationStack
                        } else {
                            y + e.annotationStack
                        },
                    )
                }
            }
        }
    }

    /** North sits inside the top corner of the map. */
    fun drawCompass() {
        val x = if (rtl) map.left + e.compassInset + e.compassRadius else map.right - e.compassInset - e.compassRadius
        canvas.drawCompass(paint, x, map.top + e.compassInset + e.compassRadius)
    }

    /** One compact, centered legend row: dot, label and count per result. */
    fun drawLegend(plotted: List<PlotPoint>, layers: ImageLayers) {
        val counts = plotted.groupingBy { it.check.result }.eachCount()
        val numbers = NumberFormat.getIntegerInstance(context.resources.configuration.locales[0])
        val statuses = Result.entries.filter { it in layers.statuses }

        class LegendItem(val result: Result, val label: String, val count: String, val labelWidth: Float, val countWidth: Float) {
            val width get() = 2 * e.legendDot + e.legendGap + labelWidth + e.legendGap + countWidth
        }
        val items = statuses.map { result ->
            val label = context.getString(result.label)
            val count = numbers.format(counts[result] ?: 0)
            paint.typeface = Typeface.DEFAULT
            paint.textSize = e.legendSize
            val labelWidth = paint.measureText(label)
            paint.typeface = Typeface.DEFAULT_BOLD
            val countWidth = paint.measureText(count)
            LegendItem(result, label, count, labelWidth, countWidth)
        }
        val total = items.sumOf { it.width.toDouble() }.toFloat() + e.legendSpacing * (items.size - 1).coerceAtLeast(0)
        val legendMax = e.width - 2 * e.margin
        val shrink = if (total > legendMax) legendMax / total else 1f
        var cursor = e.width / 2 - direction * total * shrink / 2
        items.forEach { item ->
            val w = item.width * shrink
            val dotX = cursor + direction * e.legendDot * shrink
            canvas.drawResultDot(paint, item.result, dotX, e.legendCenterY, e.legendDot * shrink - e.dotOutline, glyph = true)
            val labelX = cursor + direction * (2 * e.legendDot + e.legendGap) * shrink
            text(item.label, labelX, e.legendCenterY + e.legendSize * 0.35f, e.legendSize * shrink, soft)
            val countX = labelX + direction * (item.labelWidth + e.legendGap) * shrink
            text(item.count, countX, e.legendCenterY + e.legendSize * 0.35f, e.legendSize * shrink, ink, true)
            cursor += direction * (w + e.legendSpacing * shrink)
        }
    }

    fun drawNote(value: String) = text(value, start, e.noteBaseline, e.footnoteSize, soft)

    fun drawCredit(value: String) = text(value, start, e.creditBaseline, e.footnoteSize, soft)

    private fun annotation(value: String, x: Float, y: Float) {
        paint.textSize = e.annotationSize
        paint.typeface = Typeface.DEFAULT_BOLD
        val maxTextWidth = map.width() - 2 * (e.annotationInset + e.annotationPadding)
        val label = TextUtils.ellipsize(value, paint, maxTextWidth, TextUtils.TruncateAt.END).toString()
        val width = paint.measureText(label) + 2 * e.annotationPadding
        val minLeft = map.left + e.annotationInset
        val maxLeft = (map.right - e.annotationInset - width).coerceAtLeast(minLeft)
        val left = (if (x > map.centerX()) x - width - e.annotationGap else x + e.annotationGap).coerceIn(minLeft, maxLeft)
        val center = y.coerceIn(map.top + e.annotationInset, map.bottom - e.annotationInset)
        paint.color = e.annotationFill.toArgb()
        canvas.drawRoundRect(left, center - e.annotationHeight / 2, left + width, center + e.annotationHeight / 2, e.annotationCorner, e.annotationCorner, paint)
        text(label, left + e.annotationPadding, center + e.annotationSize * 0.35f, e.annotationSize, ink, true, false)
    }

    private fun text(value: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean = false, right: Boolean = rtl) {
        paint.color = color
        paint.textSize = size
        paint.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
        paint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        val available = if (right) x - e.margin else e.width - e.margin - x
        if (paint.measureText(value) > available) paint.textSize *= available / paint.measureText(value)
        canvas.drawText(value, x, y, paint)
    }
}
