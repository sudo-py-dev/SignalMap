package dev.sudopy.signalmap.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.map.OSM_PNG_CREDIT
import dev.sudopy.signalmap.map.mercatorDegrees
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal data class StreetPagePreview(val map: Bitmap, val hasBasemap: Boolean)

/**
 * One street page: the map itself, full-bleed. No white frame, title band or
 * legend is burned into the PNG; counts and page numbers live in the export
 * screen. Only the check dots, a small compass and a translucent credit chip
 * sit over the map.
 */
internal suspend fun renderStreetPage(context: Context, page: StreetMapPage, archive: File?, layer: MapLayer): StreetPagePreview {
    val (widthUnits, heightUnits) = streetMapCanvasUnits(page.viewport)
    val scale = STREET_MAP_IMAGE_SCALE.toInt()
    val basemap = archive?.let {
        snapshotSurveyBasemap(
            context,
            it,
            layer,
            page.rows,
            streetNames = page.streetNames,
            viewport = page.viewport,
            snapshotScale = scale,
            snapshotWidthUnits = widthUnits,
            snapshotHeightUnits = heightUnits,
            snapshotPaddingUnits = STREET_MAP_SNAPSHOT_PADDING_UNITS,
            snapshotBottomPaddingUnits = STREET_MAP_SNAPSHOT_PADDING_UNITS,
        )
    }
    val bitmap = basemap?.bitmap ?: createBitmap(widthUnits * scale, heightUnits * scale)
    withContext(Dispatchers.Default) {
        val e = SurveyExport
        val rtl = context.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
        val canvas = Canvas(bitmap)
        canvas.scale(STREET_MAP_IMAGE_SCALE, STREET_MAP_IMAGE_SCALE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (basemap == null) {
            paint.color = e.mapFallback.toArgb()
            canvas.drawRect(0f, 0f, widthUnits.toFloat(), heightUnits.toFloat(), paint)
        }
        val north = mercatorDegrees(page.viewport.north)
        val south = mercatorDegrees(page.viewport.south)
        for (check in page.rows) {
            val fix = check.fix ?: continue
            val mapped = basemap?.points?.get(check.id)
            val x = if (mapped != null) {
                mapped.x / STREET_MAP_IMAGE_SCALE
            } else {
                widthUnits * ((fix.longitude - page.viewport.west) / (page.viewport.east - page.viewport.west)).toFloat()
            }
            val y = if (mapped != null) {
                mapped.y / STREET_MAP_IMAGE_SCALE
            } else {
                heightUnits * ((north - mercatorDegrees(fix.latitude)) / (north - south)).toFloat()
            }
            canvas.drawResultDot(paint, check.result, x, y, e.dotRadius, elevated = true)
        }
        // North compass inside the map's top corner, over the basemap.
        val northX = if (rtl) e.compassInset + e.compassRadius else widthUnits - e.compassInset - e.compassRadius
        canvas.drawCompass(paint, northX, e.compassInset + e.compassRadius)
        canvas.drawCredit(paint, context, basemap != null, layer, widthUnits, heightUnits, rtl)
    }
    return StreetPagePreview(bitmap, basemap != null)
}

/** Saved images must carry the OSM copyright address: one small translucent chip in a bottom corner. */
private fun Canvas.drawCredit(paint: Paint, context: Context, hasMap: Boolean, layer: MapLayer, widthUnits: Int, heightUnits: Int, rtl: Boolean) {
    val e = SurveyExport
    val credit = if (hasMap) OSM_PNG_CREDIT else context.getString(R.string.street_pages_no_map)
    val dark = layer == MapLayer.DARK && hasMap
    paint.textSize = e.streetCreditSize
    paint.typeface = Typeface.DEFAULT
    val chipWidth = paint.measureText(credit) + 2 * e.streetCreditPadding
    val chipHeight = e.streetCreditSize + 2 * e.streetCreditPadding
    val chipLeft = if (rtl) widthUnits - e.streetCreditInset - chipWidth else e.streetCreditInset
    val chipTop = heightUnits - e.streetCreditInset - chipHeight
    paint.color = (if (dark) e.streetCreditFillDark else e.streetCreditFill).toArgb()
    drawRoundRect(chipLeft, chipTop, chipLeft + chipWidth, chipTop + chipHeight, e.streetCreditCorner, e.streetCreditCorner, paint)
    paint.color = (if (dark) e.streetCreditInkDark else e.ink).toArgb()
    drawText(credit, chipLeft + e.streetCreditPadding, chipTop + e.streetCreditPadding + e.streetCreditSize * 0.8f, paint)
}
