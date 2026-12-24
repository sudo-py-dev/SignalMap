package dev.sudopy.signalmap.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.map.close
import dev.sudopy.signalmap.ui.style

/** The result dot used on every exported image, with a white ring so it reads on any map. */
internal fun Canvas.drawResultDot(paint: Paint, result: Result, x: Float, y: Float, radius: Float, glyph: Boolean = false, elevated: Boolean = false) {
    val e = SurveyExport
    if (elevated) paint.setShadowLayer(e.dotShadowBlur, 0f, e.dotShadowDrop, e.dotShadow.toArgb())
    paint.color = e.dotRing.toArgb()
    drawCircle(x, y, radius + e.dotOutline, paint)
    paint.clearShadowLayer()
    paint.color = result.style.ink.toArgb()
    drawCircle(x, y, radius, paint)
    if (glyph) {
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = radius * e.glyphRatio
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.color = e.dotRing.toArgb()
        drawText(result.style.glyph, x, y - (paint.ascent() + paint.descent()) / 2, paint)
    }
}

/** A small north arrow centered on [x], [y]. */
internal fun Canvas.drawCompass(paint: Paint, x: Float, y: Float) {
    val e = SurveyExport
    paint.color = e.compassFill.toArgb()
    drawCircle(x, y, e.compassRadius, paint)
    paint.color = e.ink.toArgb()
    paint.textSize = e.compassLetterSize
    paint.typeface = Typeface.DEFAULT_BOLD
    paint.textAlign = Paint.Align.LEFT
    drawText("N", x - e.compassLetterShift, y - e.compassLetterLift, paint)
    drawPath(
        Path().apply {
            moveTo(x, y - e.compassArrowTop)
            lineTo(x + e.compassArrowHalf, y + e.compassArrowBottom)
            lineTo(x, y + e.compassArrowNotch)
            lineTo(x - e.compassArrowHalf, y + e.compassArrowBottom)
            close()
        },
        paint,
    )
}

/**
 * Paints the estimated signal as a soft color wash: each cell takes the color between the result colors that
 * matches its score, and fades out where no check is near. Drawn small and scaled up with filtering, so the
 * cells blend smoothly instead of showing blocks.
 */
internal fun Canvas.drawCoverage(map: RectF, grid: CoverageGrid) {
    val e = SurveyExport
    val stops = listOf(Result.NO_CONTACT, Result.WEAK, Result.MEDIUM, Result.GOOD).map { it.style.ink }
    val pixels = IntArray(grid.columns * grid.rows) { i ->
        val strength = grid.strength[i]
        if (strength <= 0f) {
            0
        } else {
            val s = grid.score[i].coerceIn(0f, 3f)
            val low = s.toInt().coerceAtMost(2)
            lerp(stops[low], stops[low + 1], s - low).copy(alpha = e.coverageAlpha * strength).toArgb()
        }
    }
    val wash = Bitmap.createBitmap(pixels, grid.columns, grid.rows, Bitmap.Config.ARGB_8888)
    val right = map.left + grid.columns * e.coverageCell
    val bottom = map.top + grid.rows * e.coverageCell
    drawBitmap(wash, null, RectF(map.left, map.top, right, bottom), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    wash.recycle()
}
