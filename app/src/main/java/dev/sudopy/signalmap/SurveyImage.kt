package dev.sudopy.signalmap

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
    val rtl = context.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
    fun text(value: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean = false, right: Boolean = rtl) {
        paint.color = color
        paint.textSize = size
        paint.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
        paint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        val available = if (right) x - 32f else 1048f - x
        if (paint.measureText(value) > available) paint.textSize *= available / paint.measureText(value)
        canvas.drawText(value, x, y, paint)
    }
    val ink = Color.rgb(23, 37, 52)
    val soft = Color.rgb(65, 82, 104)
    val start = if (rtl) 1010f else 70f
    text(context.getString(R.string.image_title), start, 100f, 46f, ink, true)
    text(context.getString(R.string.image_disclaimer), start, 152f, 25f, soft)
    paint.color = Color.rgb(232, 240, 250)
    canvas.drawRoundRect(70f, 195f, 1010f, 990f, 28f, 28f, paint)
    canvas.save()
    canvas.clipPath(
        android.graphics.Path().apply {
            addRoundRect(70f, 195f, 1010f, 990f, 28f, 28f, android.graphics.Path.Direction.CW)
        },
    )
    basemap?.let {
        canvas.drawBitmap(it.bitmap, null, android.graphics.Rect(70, 195, 1010, 990), null)
    }
    if (layers.grid) {
        paint.color = Color.argb(125, 151, 174, 195)
        paint.strokeWidth = 2f
        for (line in 0..8) {
            val x = 110f + line * 107.5f
            val y = 230f + line * 90f
            canvas.drawLine(x, 230f, x, 950f, paint)
            canvas.drawLine(110f, y, 970f, y, paint)
        }
    }
    fun marker(result: Result, x: Float, y: Float, radius: Float) {
        paint.color = Color.WHITE
        canvas.drawCircle(x, y, radius + 4f, paint)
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
        paint.color = Color.argb(242, 255, 255, 255)
        canvas.drawRoundRect(left, center - 17f, left + width, center + 17f, 10f, 10f, paint)
        text(value, left + 11f, center + 7f, 20f, ink, true, false)
    }
    val plotted = projectChecks(rows.filter { it.result in layers.statuses })
    plotted.forEach { point ->
        val mapped = basemap?.points?.get(point.check.id)
        val x = mapped?.x?.plus(70f) ?: (180f + point.x * 720f)
        val y = mapped?.y?.plus(195f) ?: (270f + point.y * 650f)
        marker(point.check.result, x, y, 19f)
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
    val direction = if (rtl) -1 else 1
    Result.entries.filter { it in layers.statuses }.forEachIndexed { index, result ->
        val x = start + direction * (18f + index * 308f)
        marker(result, x, 1057f, 18f)
        text(context.getString(result.label), x + direction * 34f, 1067f, 29f, ink, true)
    }
    text(context.getString(R.string.image_counts, plotted.size, rows.count { it.result in layers.statuses && it.fix == null }), start, 1128f, 25f, soft)
    if (basemap != null) {
        // Leave the whole map unobstructed and print the license URL on the export itself.
        text(OSM_PNG_CREDIT, start, 1176f, 20f, ink)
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
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        SignalMapTheme(dark = MaterialTheme.colorScheme.background.luminance() < 0.5f) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))) {
                GlassToolbar(
                    title = { Text(stringResource(R.string.image_title), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                    navigation = {
                        GlassIconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
                        }
                    },
                    actions = {
                        GlassIconButton(onClick = { showLayers = true }) {
                            Icon(Icons.Outlined.Layers, stringResource(R.string.image_layers))
                        }
                        GlassIconButton(onClick = { preview?.let(onShare) }, enabled = canExport) {
                            Icon(Icons.Outlined.Share, stringResource(R.string.share_png))
                        }
                    },
                )
                Box(Modifier.weight(1f).fillMaxWidth().clipToBounds(), contentAlignment = Alignment.Center) {
                    if (preview == null) CircularProgressIndicator(Modifier.size(Dimens.previewProgress)) else SurveyPreview(preview)
                }
                Column(Modifier.fillMaxWidth().padding(Dimens.spaceM), verticalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
                    if (requestedMapFailed) Text(stringResource(R.string.osm_export_fallback))
                    Text(stringResource(R.string.image_privacy), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    GlassAction(
                        onClick = {
                            preview?.let {
                                view.signalHaptic()
                                onExport(it)
                            }
                        },
                        enabled = canExport,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.image_save)) }
                }
            }
        }
        if (showLayers) {
            GlassSheet(onDismiss = { showLayers = false }, expandOnOpen = true) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Dimens.spaceL),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spaceS),
                ) {
                    Text(stringResource(R.string.image_layers), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.image_disclaimer), color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    GlassAction(onClick = { showLayers = false }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.image_preview))
                    }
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
