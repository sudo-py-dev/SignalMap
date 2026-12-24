package dev.sudopy.signalmap.export

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.offline.PublishedMapRegions
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.GlassAction
import dev.sudopy.signalmap.ui.GlassIconButton
import dev.sudopy.signalmap.ui.GlassOutlinedAction
import dev.sudopy.signalmap.ui.GlassToolbar
import dev.sudopy.signalmap.ui.isLargeText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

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
                try {
                    saveStreetPages(context, tree, pages, archives, layer) { savedCount++ }
                    savedCount++
                    completed = true
                } catch (error: Exception) {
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
    val largeText = isLargeText()
    val fullPage = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
    // Big text leaves no room for the picture, so then the whole page scrolls.
    Column(if (largeText) fullPage.verticalScroll(rememberScrollState()) else fullPage) {
        GlassToolbar(
            title = { Text(stringResource(R.string.street_pages_export)) },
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
        BoxWithConstraints((if (largeText) Modifier.height(Dimens.sheetMaxHeight) else Modifier.weight(1f)).fillMaxWidth().clipToBounds(), contentAlignment = Alignment.Center) {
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
