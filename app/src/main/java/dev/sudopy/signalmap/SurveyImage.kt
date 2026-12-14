package dev.sudopy.signalmap

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.cos
import dev.sudopy.signalmap.SignalMapDimensions as Dimens

internal data class ImageLayers(val grid: Boolean = true, val rssi: Boolean = false, val coordinates: Boolean = false, val statuses: Set<Result> = Result.entries.toSet())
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

internal fun renderSurveyImage(context: Context, rows: List<Check>, layers: ImageLayers, basemap: SurveyBasemap? = null): Bitmap {
    val bitmap = Bitmap.createBitmap(1080, 1200, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    canvas.drawColor(Color.WHITE)
    fun glass(left: Float, top: Float, right: Float, bottom: Float, radius: Float) {
        paint.color = Color.WHITE
        paint.shader = LinearGradient(
            left,
            top,
            right,
            bottom,
            Color.argb(245, 255, 255, 255),
            Color.argb(198, 237, 244, 252),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint)
        paint.shader = null
        paint.color = Color.argb(210, 255, 255, 255)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint)
        paint.style = Paint.Style.FILL
    }
    val rtl = context.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
    fun text(
        value: String,
        x: Float,
        y: Float,
        size: Float,
        color: Int,
        bold: Boolean = false,
        right: Boolean = rtl,
        maxWidth: Float = if (right) x - 32f else 1048f - x,
    ) {
        paint.color = color
        paint.textSize = size
        paint.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
        paint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        val width = paint.measureText(value)
        if (width > maxWidth) paint.textSize *= maxWidth / width
        canvas.drawText(value, x, y, paint)
    }
    val ink = Color.rgb(23, 37, 52)
    val soft = Color.rgb(65, 82, 104)
    val surface = Color.rgb(242, 246, 249)
    val rule = Color.rgb(220, 228, 235)
    val start = if (rtl) 1040f else 40f
    val selected = rows.filter { it.result in layers.statuses }
    val plotted = projectChecks(selected)
    text(context.getString(R.string.image_title), start, 69f, 44f, ink, true, maxWidth = 900f)
    text(
        context.getString(R.string.image_counts, plotted.size, selected.count { it.fix == null }),
        start,
        105f,
        24f,
        soft,
        maxWidth = 900f,
    )
    val north = if (rtl) 72f else 1008f
    paint.color = surface
    canvas.drawCircle(north, 76f, 32f, paint)
    text("N", north - 7f, 72f, 19f, ink, true, false)
    paint.color = ink
    canvas.drawPath(
        android.graphics.Path().apply {
            moveTo(north, 77f)
            lineTo(north + 11f, 99f)
            lineTo(north, 94f)
            lineTo(north - 11f, 99f)
            close()
        },
        paint,
    )
    // Scale the snapshot, projected pins and annotations in one coordinate space.
    canvas.save()
    canvas.translate(40f, 143f)
    canvas.scale(1000f / 940f, 1000f / 940f)
    canvas.translate(-70f, -195f)
    paint.color = surface
    canvas.drawRoundRect(70f, 195f, 1010f, 990f, 28f, 28f, paint)
    canvas.clipPath(
        android.graphics.Path().apply {
            addRoundRect(70f, 195f, 1010f, 990f, 28f, 28f, android.graphics.Path.Direction.CW)
        },
    )
    basemap?.let {
        canvas.drawBitmap(it.bitmap, null, android.graphics.Rect(70, 195, 1010, 990), Paint(Paint.FILTER_BITMAP_FLAG))
    }
    if (layers.grid) {
        paint.color = Color.argb(55, 139, 161, 182)
        paint.strokeWidth = 1f
        for (line in -5..5) {
            val x = 540f + line * 90f
            val y = 592.5f + line * 90f
            canvas.drawLine(x, 195f, x, 990f, paint)
            canvas.drawLine(70f, y, 1010f, y, paint)
        }
    }
    fun marker(result: Result, x: Float, y: Float, radius: Float) {
        paint.color = Color.WHITE
        canvas.drawCircle(x, y, radius + 2f, paint)
        paint.color = result.style.ink.toArgb()
        canvas.drawCircle(x, y, radius, paint)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = radius * 1.35f
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.color = Color.WHITE
        canvas.drawText(result.style.glyph, x, y - (paint.ascent() + paint.descent()) / 2, paint)
    }
    fun annotation(value: String, x: Float, y: Float) {
        paint.textSize = 20f
        paint.typeface = Typeface.DEFAULT_BOLD
        val width = paint.measureText(value) + 22f
        val left = (if (x > 540f) x - width - 30f else x + 30f).coerceIn(80f, 1000f - width)
        val center = y.coerceIn(220f, 963f)
        glass(left, center - 17f, left + width, center + 17f, 12f)
        text(value, left + 11f, center + 7f, 20f, ink, true, false)
    }
    val markerRadius = if (plotted.size >= 40) 11f else 17f
    plotted.forEach { point ->
        val mapped = basemap?.points?.get(point.check.id)
        val x = mapped?.x?.plus(70f) ?: (180f + point.x * 720f)
        val y = mapped?.y?.plus(195f) ?: (270f + point.y * 650f)
        marker(point.check.result, x, y, markerRadius)
        val signal = if (layers.rssi) point.check.signalLabel(context) else null
        signal?.let { annotation(it, x, y) }
        if (layers.coordinates) {
            point.check.fix?.let {
                annotation(
                    context.getString(R.string.image_coordinates, it.latitude, it.longitude),
                    x,
                    if (signal == null) {
                        y
                    } else if (y > 900f) {
                        y - 40f
                    } else {
                        y + 40f
                    },
                )
            }
        }
    }
    canvas.restore()
    paint.color = rule
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 2f
    canvas.drawRoundRect(40f, 143f, 1040f, 143f + 795f * 1000f / 940f, 30f, 30f, paint)
    paint.style = Paint.Style.FILL
    val direction = if (rtl) -1 else 1
    val counts = plotted.groupingBy { it.check.result }.eachCount()
    val numbers = java.text.NumberFormat.getIntegerInstance(context.resources.configuration.locales[0])
    val statuses = Result.entries.filter { it in layers.statuses }
    statuses.forEachIndexed { index, result ->
        val width = 1000f / statuses.size
        val edge = start + direction * index * width
        val otherEdge = edge + direction * width
        val left = minOf(edge, otherEdge)
        val right = maxOf(edge, otherEdge)
        val center = (left + right) / 2f
        paint.color = surface
        canvas.drawRoundRect(left + 4f, 1007f, right - 4f, 1090f, 16f, 16f, paint)
        val count = numbers.format(counts[result] ?: 0)
        val label = context.getString(result.label)
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = 30f
        val countWidth = paint.measureText(count)
        val x = center - direction * (10f + countWidth / 2f)
        marker(result, x, 1033f, 12f)
        text(count, x + direction * 22f, 1044f, 30f, ink, true)
        paint.typeface = Typeface.DEFAULT
        paint.textSize = 23f
        val labelWidth = minOf(paint.measureText(label), width - 32f)
        text(label, center - direction * labelWidth / 2f, 1076f, 23f, soft, maxWidth = width - 32f)
    }
    val hasManualPoints = plotted.any { it.check.fix?.pickedOnMap == true }
    if (hasManualPoints || basemap != null) {
        paint.color = rule
        paint.strokeWidth = 2f
        canvas.drawLine(40f, 1110f, 1040f, 1110f, paint)
    }
    if (hasManualPoints) {
        text(context.getString(R.string.image_manual_points_note), start, 1142f, 23f, soft)
    }
    if (basemap != null) {
        // Leave the whole map unobstructed and print the license URL on the export itself.
        text(OSM_PNG_CREDIT, start, if (hasManualPoints) 1176f else 1142f, 18f, soft)
    }
    return bitmap
}

@Composable
internal fun ImageExportScreen(
    rows: List<Check>,
    onDismiss: () -> Unit,
    archive: File? = null,
    mapLayer: MapLayer = MapLayer.STREET,
    sharing: Boolean = false,
    saving: Boolean = false,
    saveFailed: Boolean = false,
    onShare: (Bitmap) -> Unit,
    onExport: (Bitmap) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    var layers by remember { mutableStateOf(ImageLayers(grid = archive == null)) }
    var mapOption by remember { mutableStateOf(archive != null) }
    var requestedMapFailed by remember { mutableStateOf(false) }
    var rendered by remember(rows, context, archive, mapLayer, mapOption) { mutableStateOf<Pair<ImageLayers, Bitmap>?>(null) }
    val requestedLayers = layers
    val preview = rendered?.takeIf { it.first == requestedLayers }?.second
    val canExport = preview != null && !sharing && rows.any { it.fix != null && it.result in layers.statuses }
    var background by remember(rows, layers.statuses, context, archive, mapLayer, mapOption) {
        mutableStateOf<SurveyBasemap?>(null)
    }
    LaunchedEffect(rows, layers, context, archive, mapLayer, mapOption) {
        val map = background ?: if (mapOption && archive != null) {
            snapshotSurveyBasemap(context, archive, mapLayer, rows.filter { it.result in requestedLayers.statuses })
        } else {
            null
        }
        background = map
        requestedMapFailed = mapOption && map == null
        val bitmap = withContext(Dispatchers.Default) { renderSurveyImage(context, rows, requestedLayers, map) }
        rendered = requestedLayers to bitmap
    }
    var showLayers by remember { mutableStateOf(false) }
    val back = { if (showLayers) showLayers = false else onDismiss() }
    BackHandler(onBack = back)
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))) {
        GlassToolbar(
            title = {
                Text(
                    stringResource(if (showLayers) R.string.image_layers else R.string.image_title),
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
                    GlassIconButton(onClick = { preview?.let(onShare) }, enabled = canExport) {
                        Icon(Icons.Outlined.Share, stringResource(R.string.share_png))
                    }
                }
            },
        )
        if (showLayers) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Dimens.spaceL),
                verticalArrangement = Arrangement.spacedBy(Dimens.spaceS),
            ) {
                GlassPanel(Modifier.fillMaxWidth(), GlassControlShape) {
                    Column {
                        Result.entries.forEach { result ->
                            LayerToggle(result.label, result in layers.statuses) { enabled ->
                                layers = layers.copy(statuses = if (enabled) layers.statuses + result else layers.statuses - result)
                            }
                        }
                        GlassDivider(Modifier.padding(horizontal = Dimens.spaceL))
                        if (archive != null) LayerToggle(R.string.osm_export_layer, mapOption) { mapOption = it }
                        LayerToggle(R.string.image_grid, layers.grid) { layers = layers.copy(grid = it) }
                        LayerToggle(R.string.image_rssi, layers.rssi) { layers = layers.copy(rssi = it) }
                        LayerToggle(R.string.image_coordinate_layer, layers.coordinates) { layers = layers.copy(coordinates = it) }
                    }
                }
            }
            GlassAction(
                onClick = { showLayers = false },
                modifier = Modifier.fillMaxWidth().padding(Dimens.spaceM),
            ) { Text(stringResource(R.string.image_preview)) }
        } else {
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds(), contentAlignment = Alignment.Center) {
                if (preview == null) CircularProgressIndicator(Modifier.size(Dimens.previewProgress)) else SurveyPreview(preview)
            }
            Column(Modifier.fillMaxWidth().padding(Dimens.spaceM), verticalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
                if (requestedMapFailed) Text(stringResource(R.string.osm_export_fallback))
                if (saveFailed) Text(stringResource(R.string.image_error), color = MaterialTheme.colorScheme.error)
                Text(stringResource(R.string.image_privacy), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassTextAction(onClick = { showLayers = true }) { Text(stringResource(R.string.image_layers)) }
                    GlassAction(
                        onClick = {
                            preview?.let {
                                view.signalHaptic()
                                onExport(it)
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
private fun SurveyPreview(bitmap: Bitmap) {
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

@Composable private fun LayerToggle(label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    val view = LocalView.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.touchTarget)
            .toggleable(checked, role = Role.Switch, onValueChange = {
                view.signalToggle(it)
                onChange(it)
            }).padding(horizontal = Dimens.spaceL),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), Modifier.weight(1f))
        GlassSwitchMark(checked)
    }
}
