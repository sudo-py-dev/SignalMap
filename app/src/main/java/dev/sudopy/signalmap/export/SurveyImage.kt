package dev.sudopy.signalmap.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.Gradient
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.data.signalLabel
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.map.MapNames
import dev.sudopy.signalmap.map.OSM_PNG_CREDIT
import dev.sudopy.signalmap.offline.OfflineRegionBounds
import dev.sudopy.signalmap.offline.PublishedMapRegions
import dev.sudopy.signalmap.ui.GlassAction
import dev.sudopy.signalmap.ui.GlassIconButton
import dev.sudopy.signalmap.ui.GlassOutlinedAction
import dev.sudopy.signalmap.ui.GlassPanel
import dev.sudopy.signalmap.ui.GlassToggleRow
import dev.sudopy.signalmap.ui.GlassToolbar
import dev.sudopy.signalmap.ui.SurveyExport
import dev.sudopy.signalmap.ui.signalHaptic
import dev.sudopy.signalmap.ui.style
import dev.sudopy.signalmap.ui.topScrollFade
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.cos
import dev.sudopy.signalmap.ui.SignalMapDimensions as Dimens

internal data class ImageLayers(
    val grid: Boolean = true,
    val rssi: Boolean = false,
    val coordinates: Boolean = false,
    val statuses: Set<Result> = Result.entries.toSet(),
    val dots: Boolean = true,
    val coverage: Boolean = false,
    val route: Boolean = false,
    val weakAreas: Boolean = false,
    val nearbyStreets: Boolean = false,
    val streetDistances: Boolean = false,
)

/** Exported PNG size in pixels: the 1080x1200 layout drawn at [SurveyExport.scale]. */
internal const val SURVEY_IMAGE_WIDTH = 2160
internal const val SURVEY_IMAGE_HEIGHT = 2400

internal data class PlotPoint(val x: Float, val y: Float, val check: Check)

/** Local equirectangular plot of recorded observations; no road data or interpolation. */
internal fun projectChecks(checks: List<Check>): List<PlotPoint> {
    val valid = checks.filter { c -> c.fix?.let { it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0 } == true }
    if (valid.isEmpty()) return emptyList()
    val anchor = requireNotNull(valid.first().fix).longitude
    val latitudes = valid.map { requireNotNull(it.fix).latitude }
    val midLat = latitudes.average()
    val scale = cos(Math.toRadians(midLat)).coerceAtLeast(0.01)
    val xs = valid.map { c -> ((requireNotNull(c.fix).longitude - anchor + 540) % 360 - 180) * scale }
    val centerX = (xs.min() + xs.max()) / 2
    val centerY = (latitudes.min() + latitudes.max()) / 2
    val span = maxOf(xs.max() - xs.min(), latitudes.max() - latitudes.min(), 0.0002)
    return valid.mapIndexed { i, c ->
        PlotPoint(
            ((xs[i] - centerX) / span + 0.5).toFloat(),
            (0.5 - (latitudes[i] - centerY) / span).toFloat(),
            c,
        )
    }
}

internal data class SurveyImageResult(
    val map: Bitmap,
    val streetPages: List<SurveyStreetFooter> = emptyList(),
    val streets: List<NearbySurveyStreet> = emptyList(),
    val streetNote: Int? = null,
)

internal fun renderSurveyImage(context: Context, rows: List<Check>, layers: ImageLayers, basemap: SurveyBasemap? = null): Bitmap = renderSurveyExport(context, rows, layers, basemap).map

internal fun renderSurveyExport(
    context: Context,
    rows: List<Check>,
    layers: ImageLayers,
    basemap: SurveyBasemap? = null,
    testRoads: SurveyRoadIndex? = null,
    customTitle: String? = null,
    customNote: String? = null,
    fixedPlotBounds: OfflineRegionBounds? = null,
    exportScale: Float = SurveyExport.scale,
): SurveyImageResult {
    val e = SurveyExport
    val rtl = context.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
    val selected = rows.filter { it.result in layers.statuses }
    val plotted = projectChecks(selected)
    val map = RectF(e.margin, e.mapTop, e.width - e.margin, e.mapTop + (e.width - 2 * e.margin) * e.mapAspect)
    // Every check in map-local units first, so all layers share the same positions.
    val placed = plotted.map { point ->
        val mapped = basemap?.points?.get(point.check.id)
        val x = if (basemap != null && mapped != null) {
            mapped.x * map.width() / basemap.bitmap.width
        } else if (fixedPlotBounds != null) {
            val longitude = requireNotNull(point.check.fix).longitude
            map.width() * ((longitude - fixedPlotBounds.west) / (fixedPlotBounds.east - fixedPlotBounds.west)).toFloat()
        } else {
            map.width() * (e.fallbackX + e.fallbackSpanX * point.x)
        }
        val y = if (basemap != null && mapped != null) {
            mapped.y * map.height() / basemap.bitmap.height
        } else if (fixedPlotBounds != null) {
            val latitude = requireNotNull(point.check.fix).latitude
            map.height() * ((fixedPlotBounds.north - latitude) / (fixedPlotBounds.north - fixedPlotBounds.south)).toFloat()
        } else {
            map.height() * (e.fallbackY + e.fallbackSpanY * point.y)
        }
        PlacedCheck(x, y, point.check)
    }
    val reach = influenceRadius(placed, e.coverageMinRadius, e.coverageMaxRadius)
    val areas = if (layers.weakAreas || layers.nearbyStreets) weakAreas(placed, link = reach, padding = e.weakAreaPadding) else emptyList()
    val circles = if (layers.nearbyStreets && basemap != null) {
        areas.mapIndexedNotNull { index, area ->
            val center = basemap.streetPointAt(area.x, area.y, map.width(), map.height()) ?: return@mapIndexedNotNull null
            val fixes = area.checks.mapNotNull { it.fix?.streetPoint() }.distinct()
            if (fixes.size < 2) return@mapIndexedNotNull null
            val radius = fixes.maxOf { it.distanceTo(center) }
            SurveyStreetCircle(index + 1, center, radius, area.checks)
        }
    } else {
        emptyList()
    }
    val labelPoints = if (layers.weakAreas) {
        areas.map { area -> basemap?.streetPointAt(area.x, area.y, map.width(), map.height()) ?: area.checkCenter() }
    } else {
        emptyList()
    }
    val windows = buildList {
        if (circles.isNotEmpty()) addAll(surveyStreetWindows(circles, rows))
        labelPoints.filterNotNull().filter { point ->
            PublishedMapRegions.any { it.bounds.includes(point.latitude, point.longitude) }
        }.mapTo(this, ::weakAreaStreetWindow)
    }
    val roads = if (windows.isNotEmpty()) {
        try {
            testRoads ?: loadSurveyRoadIndex(context, windows)
        } catch (_: IOException) {
            null
        }
    } else {
        null
    }
    val streets = if (roads != null && basemap != null) streetsAtWeakCircles(circles, rows, roads, basemap.printedNames) else emptyList()
    val streetNote = when {
        !layers.nearbyStreets || streets.isNotEmpty() -> null
        basemap == null -> R.string.image_street_map_required
        circles.isEmpty() -> R.string.image_street_no_circles
        roads == null -> R.string.image_street_index_unavailable
        else -> R.string.image_street_none
    }
    val cityNames by lazy {
        try {
            MapNames.loadFromAssets(context).filter { it.rank <= 1 }
        } catch (_: IOException) {
            emptyList()
        }
    }
    val areaLabels = labelPoints.map { point -> point?.let { roads?.nearestWeakAreaStreet(it) ?: nearestWeakAreaCity(it, cityNames) } }
    val streetLayout = layoutSurveyStreets(context, streets, layers.streetDistances)
    // A larger exportScale draws the same layout on a bigger canvas, so text and
    // street labels keep their pixel size while the map covers more ground.
    // The inline street footer is laid out for the standard scale only.
    val imageWidth = (e.width * exportScale).toInt()
    val imageHeight = if (exportScale == e.scale) {
        streetLayout.inline?.imageHeight ?: SURVEY_IMAGE_HEIGHT
    } else {
        (e.height * exportScale).toInt()
    }
    val bitmap = Bitmap.createBitmap(imageWidth, imageHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.scale(exportScale, exportScale)
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    canvas.drawColor(e.paper.toArgb())
    fun text(value: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean = false, right: Boolean = rtl) {
        paint.color = color
        paint.textSize = size
        paint.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
        paint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        val available = if (right) x - e.margin else e.width - e.margin - x
        if (paint.measureText(value) > available) paint.textSize *= available / paint.measureText(value)
        canvas.drawText(value, x, y, paint)
    }
    val ink = e.ink.toArgb()
    val soft = e.soft.toArgb()
    val start = if (rtl) e.width - e.margin else e.margin
    val direction = if (rtl) -1f else 1f
    text(customTitle ?: context.getString(R.string.image_title), start, e.titleBaseline, e.titleSize, ink, true)
    text(context.getString(R.string.image_counts, plotted.size, selected.count { it.fix == null }), start, e.subtitleBaseline, e.subtitleSize, soft)
    canvas.save()
    canvas.clipPath(android.graphics.Path().apply { addRoundRect(map, e.mapCorner, e.mapCorner, android.graphics.Path.Direction.CW) })
    paint.color = e.mapFallback.toArgb()
    canvas.drawRect(map, paint)
    basemap?.let {
        canvas.drawBitmap(it.bitmap, null, map, Paint(Paint.FILTER_BITMAP_FLAG))
    }
    if (layers.grid) {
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
    fun dot(result: Result, x: Float, y: Float, radius: Float, glyph: Boolean, elevated: Boolean = false) {
        if (elevated) paint.setShadowLayer(e.dotShadowBlur, 0f, e.dotShadowDrop, e.dotShadow.toArgb())
        paint.color = e.dotRing.toArgb()
        canvas.drawCircle(x, y, radius + e.dotOutline, paint)
        paint.clearShadowLayer()
        paint.color = result.style.ink.toArgb()
        canvas.drawCircle(x, y, radius, paint)
        if (glyph) {
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = radius * e.glyphRatio
            paint.typeface = Typeface.DEFAULT_BOLD
            paint.color = e.dotRing.toArgb()
            canvas.drawText(result.style.glyph, x, y - (paint.ascent() + paint.descent()) / 2, paint)
        }
    }
    fun annotation(value: String, x: Float, y: Float) {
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
    if (layers.coverage && placed.isNotEmpty()) drawCoverage(canvas, map, coverageGrid(placed, map.width(), map.height(), e.coverageCell, reach))
    if (layers.route) {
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
    if (layers.dots) placed.forEach { dot(it.check.result, map.left + it.x, map.top + it.y, e.dotRadius, glyph = false, elevated = true) }
    if (layers.weakAreas) {
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = e.weakAreaStroke
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(e.weakAreaDash, e.weakAreaDash * 0.6f), 0f)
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
    // North compass sits inside the map's top corner, over the basemap.
    val northX = if (rtl) map.left + e.compassInset + e.compassRadius else map.right - e.compassInset - e.compassRadius
    val northY = map.top + e.compassInset + e.compassRadius
    paint.color = e.compassFill.toArgb()
    canvas.drawCircle(northX, northY, e.compassRadius, paint)
    text("N", northX - e.compassLetterShift, northY - e.compassLetterLift, e.compassLetterSize, ink, true, false)
    paint.color = ink
    canvas.drawPath(
        android.graphics.Path().apply {
            moveTo(northX, northY - e.compassArrowTop)
            lineTo(northX + e.compassArrowHalf, northY + e.compassArrowBottom)
            lineTo(northX, northY + e.compassArrowNotch)
            lineTo(northX - e.compassArrowHalf, northY + e.compassArrowBottom)
            close()
        },
        paint,
    )
    canvas.restore()
    val counts = plotted.groupingBy { it.check.result }.eachCount()
    val numbers = java.text.NumberFormat.getIntegerInstance(context.resources.configuration.locales[0])
    val statuses = Result.entries.filter { it in layers.statuses }

    // One compact, centered legend row: dot, label and count per status.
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
        dot(item.result, dotX, e.legendCenterY, e.legendDot * shrink - e.dotOutline, glyph = true)
        val labelX = cursor + direction * (2 * e.legendDot + e.legendGap) * shrink
        text(item.label, labelX, e.legendCenterY + e.legendSize * 0.35f, e.legendSize * shrink, soft)
        val countX = labelX + direction * (item.labelWidth + e.legendGap) * shrink
        text(item.count, countX, e.legendCenterY + e.legendSize * 0.35f, e.legendSize * shrink, ink, true)
        cursor += direction * (w + e.legendSpacing * shrink)
    }
    // Only when the image really has hand-placed points, and say how many, so the note is never a blanket claim.
    val manual = plotted.count { it.check.fix?.pickedOnMap == true }
    if (manual > 0) {
        text(context.resources.getQuantityString(R.plurals.image_manual_points, manual, manual, plotted.size), start, e.noteBaseline, e.footnoteSize, soft)
    }
    if (basemap != null || areaLabels.any { it != null }) {
        // Leave the whole map unobstructed and print the license URL on the export itself.
        text(OSM_PNG_CREDIT, start, e.creditBaseline, e.footnoteSize, soft)
    } else if (customNote != null) {
        text(customNote, start, e.creditBaseline, e.footnoteSize, soft)
    }
    streetLayout.inline?.draw(canvas)
    return SurveyImageResult(bitmap, streetLayout.pages, streets, streetNote)
}

/**
 * Paints the estimated signal as a soft color wash: each cell takes the color between the result colors that
 * matches its score, and fades out where no check is near. Drawn small and scaled up with filtering, so the
 * cells blend smoothly instead of showing blocks.
 */
private fun drawCoverage(canvas: Canvas, map: RectF, grid: CoverageGrid) {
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
    canvas.drawBitmap(wash, null, RectF(map.left, map.top, right, bottom), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    wash.recycle()
}

private data class RenderedSurvey(val layers: ImageLayers, val export: SurveyImageResult, val hasBasemap: Boolean)

@Composable
internal fun ImageExportScreen(
    rows: List<Check>,
    onDismiss: () -> Unit,
    archive: File? = null,
    mapLayer: MapLayer = MapLayer.STREET,
    sharing: Boolean = false,
    saving: Boolean = false,
    saveFailed: Boolean = false,
    initialLayers: ImageLayers = ImageLayers(grid = archive == null),
    onShare: (Bitmap) -> Unit,
    onShareStreet: (Bitmap, Int) -> Unit = { bitmap, _ -> onShare(bitmap) },
    onExportStreet: ((Bitmap, Int) -> Unit)? = null,
    onExport: (Bitmap) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    var layers by remember { mutableStateOf(initialLayers) }
    var mapOption by remember { mutableStateOf(archive != null) }
    var rendered by remember(rows, context, archive, mapLayer, mapOption) { mutableStateOf<RenderedSurvey?>(null) }
    val requestedLayers = layers
    val current = rendered?.takeIf { it.layers == requestedLayers }
    val pages = current?.export?.streetPages.orEmpty()
    var streetPage by remember(current) { mutableIntStateOf(-1) }
    var streetBitmap by remember(current, streetPage) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(current, streetPage) {
        streetBitmap = withContext(Dispatchers.Default) { pages.getOrNull(streetPage)?.render() }
    }
    val preview = if (streetPage >= 0) streetBitmap else current?.export?.map
    val canExport = preview != null && !sharing && rows.any { it.fix != null && it.result in layers.statuses }
    var background by remember(rows, layers.statuses, context, archive, mapLayer, mapOption) {
        mutableStateOf<SurveyBasemap?>(null)
    }
    var backgroundLoaded by remember(rows, layers.statuses, context, archive, mapLayer, mapOption) { mutableStateOf(false) }
    LaunchedEffect(rows, layers, context, archive, mapLayer, mapOption) {
        if (!backgroundLoaded) {
            background = if (mapOption && archive != null) {
                snapshotSurveyBasemap(context, archive, mapLayer, rows.filter { it.result in requestedLayers.statuses })
            } else {
                null
            }
            backgroundLoaded = true
        }
        val map = background
        rendered = withContext(if (requestedLayers.nearbyStreets || requestedLayers.weakAreas) Dispatchers.IO else Dispatchers.Default) {
            RenderedSurvey(requestedLayers, renderSurveyExport(context, rows, requestedLayers, map), map != null)
        }
    }
    var showLayers by remember { mutableStateOf(false) }
    val back = {
        when {
            showLayers -> showLayers = false
            streetPage >= 0 -> streetPage = -1
            else -> onDismiss()
        }
    }
    BackHandler(onBack = back)
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))) {
        GlassToolbar(
            title = {
                Text(
                    when {
                        showLayers -> stringResource(R.string.image_layers)
                        streetPage >= 0 -> stringResource(R.string.image_street_page, streetPage + 1, pages.size)
                        else -> stringResource(R.string.image_export)
                    },
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            },
            navigation = {
                GlassIconButton(onClick = back) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
                }
            },
            actions = {
                if (!showLayers) {
                    GlassIconButton(onClick = {
                        preview?.let { if (streetPage >= 0) onShareStreet(it, streetPage + 1) else onShare(it) }
                    }, enabled = canExport) {
                        Icon(Icons.Outlined.Share, stringResource(R.string.share_png))
                    }
                }
            },
        )
        if (showLayers) {
            val scroll = rememberScrollState()
            Column(
                Modifier.weight(1f).fillMaxWidth().topScrollFade { scroll.value }.verticalScroll(scroll).padding(Dimens.spaceL),
                verticalArrangement = Arrangement.spacedBy(Dimens.spaceS),
            ) {
                LayerSection(stringResource(R.string.image_section_signal)) {
                    GlassToggleRow(Icons.Outlined.Circle, stringResource(R.string.image_dots), layers.dots) { layers = layers.copy(dots = it) }
                    GlassToggleRow(Icons.Outlined.Gradient, stringResource(R.string.image_coverage), layers.coverage, hint = stringResource(R.string.image_coverage_hint)) {
                        layers = layers.copy(coverage = it)
                    }
                    GlassToggleRow(Icons.Outlined.Route, stringResource(R.string.image_route), layers.route, hint = stringResource(R.string.image_route_hint)) {
                        layers = layers.copy(route = it)
                    }
                    GlassToggleRow(Icons.Outlined.TrackChanges, stringResource(R.string.image_weak_areas), layers.weakAreas, hint = stringResource(R.string.image_weak_areas_hint)) {
                        layers = layers.copy(weakAreas = it)
                    }
                }
                LayerSection(stringResource(R.string.image_section_checks)) {
                    Result.entries.forEach { result ->
                        GlassToggleRow(null, stringResource(result.label), result in layers.statuses) { enabled ->
                            layers = layers.copy(statuses = if (enabled) layers.statuses + result else layers.statuses - result)
                        }
                    }
                }
                LayerSection(stringResource(R.string.image_section_details)) {
                    if (archive != null) GlassToggleRow(null, stringResource(R.string.osm_export_layer), mapOption) { mapOption = it }
                    GlassToggleRow(null, stringResource(R.string.image_grid), layers.grid) { layers = layers.copy(grid = it) }
                    GlassToggleRow(null, stringResource(R.string.image_rssi), layers.rssi) { layers = layers.copy(rssi = it) }
                    GlassToggleRow(null, stringResource(R.string.image_coordinate_layer), layers.coordinates) { layers = layers.copy(coordinates = it) }
                    GlassToggleRow(null, stringResource(R.string.image_nearby_streets), layers.nearbyStreets, hint = stringResource(R.string.image_street_hint)) {
                        layers = layers.copy(nearbyStreets = it)
                    }
                    if (layers.nearbyStreets) {
                        GlassToggleRow(null, stringResource(R.string.image_street_distances), layers.streetDistances) { layers = layers.copy(streetDistances = it) }
                    }
                }
            }
            GlassAction(
                onClick = { showLayers = false },
                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceM),
            ) { Text(stringResource(R.string.image_show)) }
        } else {
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds(), contentAlignment = Alignment.Center) {
                if (preview == null) CircularProgressIndicator(Modifier.size(Dimens.previewProgress)) else SurveyPreview(preview)
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceM), verticalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
                if (mapOption && current?.hasBasemap == false) Text(stringResource(R.string.osm_export_fallback))
                if (streetPage < 0) {
                    current?.export?.streetNote?.let {
                        Text(stringResource(it), style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (pages.isNotEmpty() && streetPage < 0) {
                    GlassOutlinedAction(onClick = { streetPage = 0 }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.image_street_open))
                    }
                }
                if (streetPage >= 0 && pages.size > 1) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
                        GlassOutlinedAction(onClick = { streetPage-- }, modifier = Modifier.weight(1f), enabled = streetPage > 0) {
                            Text(stringResource(R.string.image_street_previous))
                        }
                        GlassOutlinedAction(onClick = { streetPage++ }, modifier = Modifier.weight(1f), enabled = streetPage < pages.lastIndex) {
                            Text(stringResource(R.string.image_street_next))
                        }
                    }
                }
                if (saveFailed) Text(stringResource(R.string.image_error), color = MaterialTheme.colorScheme.error)
                Text(stringResource(R.string.image_privacy), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassOutlinedAction(onClick = {
                        if (streetPage >= 0) streetPage = -1 else showLayers = true
                    }, modifier = Modifier.weight(1f)) {
                        if (streetPage < 0) {
                            Icon(Icons.Outlined.Tune, null, Modifier.size(Dimens.selectionIcon))
                            Spacer(Modifier.width(Dimens.spaceS))
                        }
                        Text(stringResource(if (streetPage >= 0) R.string.image_export else R.string.image_layers), maxLines = 1)
                    }
                    GlassAction(
                        onClick = {
                            preview?.let {
                                view.signalHaptic()
                                if (streetPage >= 0 && onExportStreet != null) onExportStreet(it, streetPage + 1) else onExport(it)
                            }
                        },
                        enabled = canExport && !saving,
                        modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.image_save)) }
                }
            }
        }
    }
}

@Composable
private fun LayerSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(
        title,
        Modifier.padding(start = Dimens.spaceL, end = Dimens.spaceL, top = Dimens.spaceS),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelLarge,
    )
    GlassPanel(Modifier.fillMaxWidth()) { Column(content = content) }
}

@Composable
internal fun SurveyPreview(bitmap: Bitmap) {
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }
    Image(
        bitmap.asImageBitmap(),
        stringResource(R.string.image_preview),
        Modifier.fillMaxSize().pointerInput(bitmap) {
            detectTransformGestures { centroid, pan, zoom, _ ->
                val next = (scale * zoom).coerceIn(1f, 5f)
                val focus = centroid - Offset(size.width / 2f, size.height / 2f)
                val target = focus + (offset - focus) * (next / scale) + pan
                val fit = minOf(size.width.toFloat() / bitmap.width, size.height.toFloat() / bitmap.height)
                val x = maxOf(0f, (bitmap.width * fit * next - size.width) / 2)
                val y = maxOf(0f, (bitmap.height * fit * next - size.height) / 2)
                scale = next
                offset = Offset(target.x.coerceIn(-x, x), target.y.coerceIn(-y, y))
            }
        }.graphicsLayer {
            scaleX = scale
            scaleY = scale
            translationX = offset.x
            translationY = offset.y
        },
    )
}
