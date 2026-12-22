package dev.sudopy.signalmap

import android.content.Context
import android.graphics.Bitmap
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import dev.sudopy.signalmap.SignalMapDimensions as Dimens

internal data class StreetPagePreview(val map: Bitmap, val hasBasemap: Boolean)

internal suspend fun renderStreetPage(context: Context, page: StreetMapPage, archive: File?, layer: MapLayer, number: Int, total: Int): StreetPagePreview {
    val basemap = archive?.let {
        snapshotSurveyBasemap(
            context,
            it,
            layer,
            page.rows,
            detailedStreets = true,
            viewport = page.viewport,
            snapshotScale = STREET_MAP_IMAGE_SCALE.toInt(),
        )
    }
    val title = context.getString(R.string.street_pages_number, number, total)
    val footer = if (basemap == null) context.getString(R.string.street_pages_no_map) else null
    val bitmap = try {
        withContext(Dispatchers.Default) {
            renderSurveyExport(
                context,
                page.rows,
                ImageLayers(grid = false),
                basemap,
                customTitle = title,
                customNote = footer,
                fixedPlotBounds = page.viewport,
                exportScale = STREET_MAP_IMAGE_SCALE,
            ).map
        }
    } finally {
        basemap?.bitmap?.recycle()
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
            preview = renderStreetPage(context, page, page.region?.let(archives::get), layer, pageNumber + 1, pages.size)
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
                            StreetMapStackPng(output, pages.size).use { stack ->
                                for ((index, item) in pages.withIndex()) {
                                    val bitmap = withContext(Dispatchers.Main) {
                                        renderStreetPage(context, item, item.region?.let(archives::get), layer, index + 1, pages.size).map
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
        Text(stringResource(R.string.street_pages_summary, pages.size, plan.mapped), Modifier.padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceS))
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds(), contentAlignment = Alignment.Center) {
            val visible = preview
            when {
                page == null -> Text(stringResource(R.string.street_pages_empty))
                previewFailed -> Text(stringResource(R.string.image_error))
                visible == null -> CircularProgressIndicator(Modifier.size(Dimens.previewProgress))
                else -> SurveyPreview(visible.map)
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
