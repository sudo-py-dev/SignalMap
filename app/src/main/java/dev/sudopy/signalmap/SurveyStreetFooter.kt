package dev.sudopy.signalmap

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import java.text.NumberFormat
import kotlin.math.ceil

/** Appends the optional street rows without changing the map, legend, or credit above them. */
internal class SurveyStreetFooter(context: Context, streets: List<NearbySurveyStreet>, showDistances: Boolean, rtl: Boolean) {
    private val e = SurveyExport
    private val width = (e.width - 2 * e.margin).toInt()
    private val direction = if (rtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR
    private val distanceWidth = 160
    private val columnGap = 24
    private val top = e.height - 12f
    private val heading = layout(context.getString(R.string.image_street_heading), width, 29f, bold = true, lines = 2)
    private val rows = streets.map { street ->
        val nameWidth = if (showDistances) width - distanceWidth - columnGap else width
        val name = layout(street.name, nameWidth, 26f, bold = false, lines = 2)
        val distance = if (showDistances) {
            val number = NumberFormat.getIntegerInstance(context.resources.configuration.locales[0]).format(street.distanceMeters)
            layout(context.getString(R.string.image_street_distance_value, number), distanceWidth, 23f, bold = false, lines = 1, end = true)
        } else {
            null
        }
        name to distance
    }
    private val rowSpacing = 10f
    private val firstRow = top + heading.height + 16f
    private val contentHeight = rows.fold(0f) { height, (name, distance) -> height + maxOf(name.height, distance?.height ?: 0) + rowSpacing }
    val imageHeight = ceil((firstRow + contentHeight + 36f) * e.scale).toInt()

    fun draw(canvas: Canvas, rtl: Boolean) {
        fun drawAt(layout: StaticLayout, x: Float, y: Float) {
            canvas.save()
            canvas.translate(x, y)
            layout.draw(canvas)
            canvas.restore()
        }
        drawAt(heading, e.margin, top)
        var y = firstRow
        for ((name, distance) in rows) {
            drawAt(name, if (rtl) e.width - e.margin - name.width else e.margin, y)
            if (distance != null) drawAt(distance, if (rtl) e.margin else e.width - e.margin - distance.width, y)
            y += maxOf(name.height, distance?.height ?: 0) + rowSpacing
        }
    }

    private fun layout(value: String, width: Int, size: Float, bold: Boolean, lines: Int, end: Boolean = false): StaticLayout {
        // Separate name and distance columns keep mixed-script street names and numerals in reading order.
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            color = (if (end) e.soft else e.ink).toArgb()
        }
        return StaticLayout.Builder.obtain(value, 0, value.length, paint, width)
            .setTextDirection(direction)
            .setAlignment(if (end) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(lines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
    }
}
