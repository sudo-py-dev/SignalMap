package dev.sudopy.signalmap.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.compose.ui.graphics.toArgb
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.map.OSM_PNG_CREDIT
import dev.sudopy.signalmap.ui.SurveyExport
import java.text.NumberFormat
import kotlin.math.ceil

/** Measure the real wrapped text before deciding whether it fits under the legend. */
internal class SurveyStreetFooter(
    context: Context,
    streets: List<NearbySurveyStreet>,
    showDistances: Boolean,
    private val rtl: Boolean,
    private val top: Float,
    companion: Boolean = false,
) {
    private val e = SurveyExport
    private val width = (e.width - 2 * e.margin).toInt()
    private val direction = if (rtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR
    private val distanceWidth = 160
    private val columnGap = 24
    private val heading = layout(context.getString(R.string.image_street_heading), width, 29f, bold = true)
    private val credit = if (companion) layout(OSM_PNG_CREDIT, width, e.footnoteSize, bold = false) else null
    private val numbers = NumberFormat.getIntegerInstance(context.resources.configuration.locales[0])
    private data class Row(val group: StaticLayout?, val name: StaticLayout, val distance: StaticLayout?) {
        val height get() = (group?.height?.plus(4) ?: 0) + maxOf(name.height, distance?.height ?: 0)
    }

    private val hasGroups = companion || streets.map { it.circle }.distinct().size > 1
    private val rows = streets.mapIndexed { index, street ->
        val nameWidth = if (showDistances) width - distanceWidth - columnGap else width
        val name = layout(street.name, nameWidth, 26f, bold = false)
        val distance = if (showDistances) {
            layout(context.getString(R.string.image_street_distance_value, numbers.format(street.distanceMeters)), distanceWidth, 23f, bold = false, end = true)
        } else {
            null
        }
        val group = if (hasGroups && (index == 0 || streets[index - 1].circle != street.circle)) {
            layout(context.getString(R.string.image_street_circle, street.circle), width, 20f, bold = true)
        } else {
            null
        }
        Row(group, name, distance)
    }
    private val rowSpacing = 10f
    private val firstRow = top + heading.height + 16f
    private val contentHeight = rows.fold(0f) { height, row -> height + row.height + rowSpacing }
    private val creditY = firstRow + contentHeight + 14f
    val imageHeight = ceil((if (credit == null) firstRow + contentHeight + 36f else creditY + credit.height + 36f) * e.scale).toInt()

    fun draw(canvas: Canvas) {
        fun drawAt(layout: StaticLayout, x: Float, y: Float) {
            canvas.save()
            canvas.translate(x, y)
            layout.draw(canvas)
            canvas.restore()
        }
        drawAt(heading, e.margin, top)
        var y = firstRow
        for ((group, name, distance) in rows) {
            if (group != null) {
                drawAt(group, e.margin, y)
                y += group.height + 4f
            }
            drawAt(name, if (rtl) e.width - e.margin - name.width else e.margin, y)
            if (distance != null) drawAt(distance, if (rtl) e.margin else e.width - e.margin - distance.width, y)
            y += maxOf(name.height, distance?.height ?: 0) + rowSpacing
        }
        credit?.let { drawAt(it, e.margin, creditY) }
    }

    fun render(): Bitmap {
        val bitmap = Bitmap.createBitmap(SURVEY_IMAGE_WIDTH, imageHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(e.scale, e.scale)
        canvas.drawColor(e.paper.toArgb())
        draw(canvas)
        return bitmap
    }

    private fun layout(value: String, width: Int, size: Float, bold: Boolean, end: Boolean = false): StaticLayout {
        // Separate name and distance columns keep mixed-script street names and numerals in reading order.
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            color = (if (end) e.soft else e.ink).toArgb()
        }
        return StaticLayout.Builder.obtain(value, 0, value.length, paint, width)
            .setTextDirection(direction)
            .setAlignment(if (end) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL)
            .build()
    }
}

internal data class SurveyStreetLayout(val inline: SurveyStreetFooter? = null, val pages: List<SurveyStreetFooter> = emptyList())

internal fun layoutSurveyStreets(context: Context, streets: List<NearbySurveyStreet>, showDistances: Boolean): SurveyStreetLayout {
    if (streets.isEmpty()) return SurveyStreetLayout()
    val rtl = context.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
    val footer = SurveyStreetFooter(context, streets, showDistances, rtl, SurveyExport.height - 12f)
    if (footer.imageHeight <= SURVEY_IMAGE_HEIGHT * 1.25f) return SurveyStreetLayout(inline = footer)
    // Move the whole list off the map if any of it would need cramped or clipped text.
    val pages = mutableListOf<SurveyStreetFooter>()
    var start = 0
    while (start < streets.size) {
        var end = start + 1
        var page = SurveyStreetFooter(context, streets.subList(start, end), showDistances, rtl, 48f, companion = true)
        while (end < streets.size) {
            val longer = SurveyStreetFooter(context, streets.subList(start, end + 1), showDistances, rtl, 48f, companion = true)
            if (longer.imageHeight > SURVEY_IMAGE_HEIGHT) break
            page = longer
            end++
        }
        pages += page
        start = end
    }
    return SurveyStreetLayout(pages = pages)
}
