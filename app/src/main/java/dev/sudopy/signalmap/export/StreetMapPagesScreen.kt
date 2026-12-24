package dev.sudopy.signalmap.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.map.OSM_PNG_CREDIT
import dev.sudopy.signalmap.offline.PublishedMapRegions
import dev.sudopy.signalmap.ui.GlassAction
import dev.sudopy.signalmap.ui.GlassIconButton
import dev.sudopy.signalmap.ui.GlassOutlinedAction
import dev.sudopy.signalmap.ui.GlassToolbar
import dev.sudopy.signalmap.ui.SurveyExport
import dev.sudopy.signalmap.ui.style
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import dev.sudopy.signalmap.ui.SignalMapDimensions as Dimens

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
            detailedStreets = true,
            viewport = page.viewport,
            snapshotScale = scale,
            snapshotWidthUnits = widthUnits,
            snapshotHeightUnits = heightUnits,
            snapshotPaddingUnits = STREET_MAP_SNAPSHOT_PADDING_UNITS,
            snapshotBottomPaddingUnits = STREET_MAP_SNAPSHOT_PADDING_UNITS,
        )
    }
    val bitmap = basemap?.bitmap ?: Bitmap.createBitmap(widthUnits * scale, heightUnits * scale, Bitmap.Config.ARGB_8888)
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
        fun dot(result: Result, x: Float, y: Float) {
            paint.setShadowLayer(e.dotShadowBlur, 0f, e.dotShadowDrop, e.dotShadow.toArgb())
            paint.color = e.dotRing.toArgb()
            canvas.drawCircle(x, y, e.dotRadius + e.dotOutline, paint)
            paint.clearShadowLayer()
            paint.color = result.style.ink.toArgb()
            canvas.drawCircle(x, y, e.dotRadius, paint)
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
            dot(check.result, x, y)
        }
        // North compass inside the map's top corner, over the basemap.
        val northX = if (rtl) e.compassInset + e.compassRadius else widthUnits - e.compassInset - e.compassRadius
        val northY = e.compassInset + e.compassRadius
        paint.color = e.compassFill.toArgb()
        canvas.drawCircle(northX, northY, e.compassRadius, paint)
        paint.color = e.ink.toArgb()
        paint.textSize = e.compassLetterSize
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("N", northX - e.compassLetterShift, northY - e.compassLetterLift, paint)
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
        // Saved images must carry the OSM copyright address; keep it to one
        // small translucent chip in a bottom corner instead of a white band.
        val credit = if (basemap != null) OSM_PNG_CREDIT else context.getString(R.string.street_pages_no_map)
        val dark = layer == MapLayer.DARK && basemap != null
        paint.textSize = e.streetCreditSize
        paint.typeface = Typeface.DEFAULT
        val chipWidth = paint.measureText(credit) + 2 * e.streetCreditPadding
        val chipHeight = e.streetCreditSize + 2 * e.streetCreditPadding
        val chipLeft = if (rtl) widthUnits - e.streetCreditInset - chipWidth else e.streetCreditInset
        val chipTop = heightUnits - e.streetCreditInset - chipHeight
        paint.color = (if (dark) e.streetCreditFillDark else e.streetCreditFill).toArgb()
        canvas.drawRoundRect(chipLeft, chipTop, chipLeft + chipWidth, chipTop + chipHeight, e.streetCreditCorner, e.streetCreditCorner, paint)
        paint.color = (if (dark) e.streetCreditInkDark else e.ink).toArgb()
        canvas.drawText(credit, chipLeft + e.streetCreditPadding, chipTop + e.streetCreditPadding + e.streetCreditSize * 0.8f, paint)
    }
    return StreetPagePreview(bitmap, basemap != null)
}

@Composable
internal fun StreetMapPagesScreen(rows: List<Check>, active: File?, directory: File, layer: MapLayer, onBack: () -> Unit, onMaps: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val archives = remember(active, directory) {
        PublishedMapRegions.mapNotNull { region -> region.installedFile(directory)?.let { region to it } }
            .sortedByDescending { (_, file) -> file == active }.toMap()
    }
    val plan = remember(rows, archives) { streetMapPlan(rows, archives.keys.toList()) }
    val pages = plan.pages
    var pageNumber by rememberSaveable { mutableIntStateOf(0) }
    val page = pages.getOrNull(pageNumber)
    var preview by remember(plan, pageNumber, layer) { mutableStateOf<StreetPagePreview?>(null) }
    var previewFailed by remember(plan, pageNumber, layer) { mutableStateOf(false) }
    var savedCount by remember { mutableIntStateOf(0) }
    var waitingForFolder by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }
    var completed by remember { mutableStateOf(false) }

    LaunchedEffect(plan, pageNumber, context, layer) {
        if (page == null) return@LaunchedEffect
        try {
            preview = renderStreetPage(context, page, page.region?.let(archives::get), layer)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            previewFailed = true
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        waitingForFolder = false
        if (tree != null && !saving && pages.isNotEmpty()) {
            savedCount = 0
            saveFailed = false
            completed = false
            saving = true
            scope.launch {
                val created = mutableListOf<android.net.Uri>()
                try {
                    val resolver = context.contentResolver
                    val folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                    fun createPng(name: String): android.net.Uri {
                        val file = requireNotNull(DocumentsContract.createDocument(resolver, folder, "image/png", name))
                        created.add(file)
                        return file
                    }
                    withContext(Dispatchers.IO) {
                        val combined = createPng(STREET_MAP_STACK_FILENAME)
                        requireNotNull(resolver.openOutputStream(combined)).buffered().use { output ->
                            StreetMapStackPng(output, pages.map { it.imageSize() }).use { stack ->
                                for ((index, item) in pages.withIndex()) {
                                    val bitmap = withContext(Dispatchers.Main) {
                                        renderStreetPage(context, item, item.region?.let(archives::get), layer).map
                                    }
                                    try {
                                        val file = createPng(streetMapPageFilename(index + 1, pages.size))
                                        requireNotNull(resolver.openOutputStream(file)).buffered().use {
                                            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                                        }
                                        stack.append(bitmap)
                                    } finally {
                                        bitmap.recycle()
                                    }
                                    savedCount++
                                }
                                stack.finish()
                            }
                        }
                    }
                    savedCount++
                    completed = true
                } catch (error: Exception) {
                    // Delete only outputs newly created by this attempt, never existing files in the chosen folder.
                    withContext(NonCancellable + Dispatchers.IO) {
                        created.forEach { runCatching { DocumentsContract.deleteDocument(context.contentResolver, it) } }
                    }
                    if (error is CancellationException) throw error
                    saveFailed = true
                } finally {
                    saving = false
                }
            }
        }
    }
    BackHandler { if (!saving) onBack() }

    val missingPages = pages.count { it.region == null }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))) {
        GlassToolbar(
            title = { Text(stringResource(R.string.street_pages_export), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigation = {
                GlassIconButton(onClick = onBack, enabled = !saving) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
                }
            },
        )
        // Summary and page number each get their own full-width line. In one
        // row the two long texts collide in RTL (and at large font scales);
        // stacked start-aligned lines can only wrap, never overlap.
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceS),
            verticalArrangement = Arrangement.spacedBy(Dimens.spaceXs),
        ) {
            Text(stringResource(R.string.street_pages_summary, pages.size, plan.mapped), Modifier.fillMaxWidth())
            if (pages.size > 1) {
                Text(stringResource(R.string.street_pages_number, pageNumber + 1, pages.size), Modifier.fillMaxWidth())
            }
        }
        // The preview box takes the page's own aspect, so the map fills it
        // edge to edge with no letterbox square around it.
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBounds(), contentAlignment = Alignment.Center) {
            val visible = preview
            when {
                page == null -> Text(stringResource(R.string.street_pages_empty))

                previewFailed -> Text(stringResource(R.string.image_error))

                visible == null -> CircularProgressIndicator(Modifier.size(Dimens.previewProgress))

                else -> {
                    val aspect = visible.map.width.toFloat() / visible.map.height
                    val previewWidth = minOf(maxWidth, maxHeight * aspect)
                    Box(Modifier.size(previewWidth, previewWidth / aspect)) {
                        SurveyPreview(visible.map)
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceM), verticalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
            if (pages.size > 1) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
                    GlassOutlinedAction(onClick = { pageNumber-- }, enabled = pageNumber > 0 && !saving, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.image_street_previous))
                    }
                    GlassOutlinedAction(onClick = { pageNumber++ }, enabled = pageNumber < pages.lastIndex && !saving, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.image_street_next))
                    }
                }
            }
            if (plan.unmapped > 0) Text(stringResource(R.string.street_pages_unmapped, plan.unmapped), style = MaterialTheme.typography.bodySmall)
            if (missingPages > 0) {
                Text(stringResource(R.string.street_pages_uncovered, missingPages), style = MaterialTheme.typography.bodySmall)
                GlassOutlinedAction(onClick = onMaps, enabled = !saving, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.osm_offline_maps)) }
            } else if (preview?.hasBasemap == false) {
                Text(stringResource(R.string.street_pages_no_map), style = MaterialTheme.typography.bodySmall)
            }
            if (saveFailed) Text(stringResource(R.string.street_pages_failed), color = MaterialTheme.colorScheme.error)
            if (completed) Text(stringResource(R.string.street_pages_saved, savedCount))
            Text(stringResource(R.string.image_privacy), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            GlassAction(onClick = {
                try {
                    waitingForFolder = true
                    picker.launch(null)
                } catch (_: Exception) {
                    waitingForFolder = false
                    saveFailed = true
                }
            }, enabled = preview != null && !waitingForFolder && !saving, modifier = Modifier.fillMaxWidth()) {
                Text(if (saving) stringResource(R.string.street_pages_saving, savedCount, pages.size + 1) else stringResource(R.string.street_pages_save, pages.size + 1))
            }
        }
    }
}
