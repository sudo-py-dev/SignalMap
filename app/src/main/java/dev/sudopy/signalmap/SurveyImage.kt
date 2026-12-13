package dev.sudopy.signalmap

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

internal fun renderSurveyImage(context: Context, rows: List<Check>, layers: ImageLayers): Bitmap {
    val bitmap = Bitmap.createBitmap(1080, 1200, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    canvas.drawColor(Color.rgb(248, 251, 255))
    val rtl = context.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
    fun text(value: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean = false, right: Boolean = rtl) {
        paint.color = color
        paint.textSize = size
        paint.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
        paint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        canvas.drawText(value, x, y, paint)
    }
    val ink = Color.rgb(23, 37, 52)
    val soft = Color.rgb(65, 82, 104)
    val start = if (rtl) 1010f else 70f
    text(context.getString(R.string.image_title), start, 100f, 46f, ink, true)
    text(context.getString(R.string.image_disclaimer), start, 152f, 25f, soft)
    paint.color = Color.rgb(232, 240, 250)
    canvas.drawRoundRect(70f, 195f, 1010f, 990f, 28f, 28f, paint)
    if (layers.grid) {
        paint.color = Color.rgb(203, 219, 237)
        paint.strokeWidth = 2f
        for (line in 0..8) {
            val x = 110f + line * 107.5f
            val y = 230f + line * 90f
            canvas.drawLine(x, 230f, x, 950f, paint)
            canvas.drawLine(110f, y, 970f, y, paint)
        }
    }
    val plotted = projectChecks(rows.filter { it.result in layers.statuses })
    plotted.forEach { point ->
        val x = 180f + point.x * 720f
        val y = 270f + point.y * 650f
        val style = point.check.result.style
        paint.color = Color.WHITE
        canvas.drawCircle(x, y, 22f, paint)
        paint.color = style.ink.toArgb()
        canvas.drawCircle(x, y, 18f, paint)
        text(style.glyph, x - 8f, y + 8f, 22f, Color.WHITE, true, false)
        if (layers.rssi) point.check.rssiDbm?.let { text(context.getString(R.string.rssi_value, it), if (x > 700f) x - 28f else x + 28f, y + 6f, 20f, ink, right = x > 700f) }
        if (layers.coordinates) {
            point.check.fix?.let {
                text(
                    context.getString(R.string.image_coordinates, it.latitude, it.longitude),
                    x,
                    y + 45f,
                    18f,
                    ink,
                    right = x > 700f,
                )
            }
        }
    }
    text(
        Result.entries.filter { it in layers.statuses }.joinToString("   •   ") { result ->
            "${result.style.glyph} ${context.getString(result.label)}"
        },
        start,
        1070f,
        29f,
        ink,
        true,
    )
    text(context.getString(R.string.image_counts, plotted.size, rows.count { it.result in layers.statuses && it.fix == null }), start, 1128f, 25f, soft)
    return bitmap
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImageExportSheet(rows: List<Check>, onDismiss: () -> Unit, onExport: (Bitmap) -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    var layers by remember { mutableStateOf(ImageLayers()) }
    var rendered by remember(rows, context) { mutableStateOf<Pair<ImageLayers, Bitmap>?>(null) }
    val requestedLayers = layers
    val preview = rendered?.takeIf { it.first == requestedLayers }?.second
    LaunchedEffect(rows, layers, context) {
        val bitmap = withContext(Dispatchers.Default) { renderSurveyImage(context, rows, requestedLayers) }
        rendered = requestedLayers to bitmap
    }
    GlassSheet(onDismiss = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Dimens.spaceL),
            verticalArrangement = Arrangement.spacedBy(Dimens.spaceS),
        ) {
            Text(stringResource(R.string.image_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.image_disclaimer), color = MaterialTheme.colorScheme.onSurfaceVariant)
            GlassPanel(Modifier.fillMaxWidth(), GlassControlShape) {
                Box(Modifier.fillMaxWidth().height(Dimens.previewHeight).padding(Dimens.spaceS), contentAlignment = Alignment.Center) {
                    if (preview != null) {
                        Image(preview.asImageBitmap(), stringResource(R.string.image_preview), Modifier.clip(GlassControlShape))
                    } else {
                        CircularProgressIndicator(Modifier.size(Dimens.previewProgress))
                    }
                }
            }
            GlassPanel(Modifier.fillMaxWidth(), GlassControlShape) {
                Column {
                    Result.entries.forEach { result ->
                        LayerToggle(result.label, result in layers.statuses) { enabled ->
                            layers = layers.copy(statuses = if (enabled) layers.statuses + result else layers.statuses - result)
                        }
                    }
                    HorizontalDivider(Modifier.padding(horizontal = Dimens.spaceL))
                    LayerToggle(R.string.image_grid, layers.grid) { layers = layers.copy(grid = it) }
                    LayerToggle(R.string.image_rssi, layers.rssi) { layers = layers.copy(rssi = it) }
                    LayerToggle(R.string.image_coordinate_layer, layers.coordinates) { layers = layers.copy(coordinates = it) }
                }
            }
            Text(
                stringResource(R.string.image_privacy),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            Button(
                onClick = {
                    preview?.let {
                        view.signalHaptic()
                        onExport(it)
                    }
                },
                enabled = preview != null && rows.any { it.fix != null && it.result in layers.statuses },
                shape = GlassActionShape,
                modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.primaryControl),
            ) {
                Text(stringResource(R.string.image_save))
            }
        }
    }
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
        Switch(checked, onCheckedChange = null)
    }
}
