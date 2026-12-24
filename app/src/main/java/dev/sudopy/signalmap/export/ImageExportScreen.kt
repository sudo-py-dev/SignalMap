package dev.sudopy.signalmap.export

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.GlassAction
import dev.sudopy.signalmap.ui.GlassIconButton
import dev.sudopy.signalmap.ui.GlassOutlinedAction
import dev.sudopy.signalmap.ui.GlassToolbar
import dev.sudopy.signalmap.ui.signalHaptic
import dev.sudopy.signalmap.ui.style
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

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
    var layers by rememberSaveable { mutableStateOf(initialLayers) }
    var mapOption by rememberSaveable { mutableStateOf(archive != null) }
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
    var showLayers by rememberSaveable { mutableStateOf(false) }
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
            ImageLayerOptions(
                layers,
                onLayers = { layers = it },
                streetMap = mapOption.takeIf { archive != null },
                onStreetMap = { mapOption = it },
                onDone = { showLayers = false },
                modifier = Modifier.weight(1f),
            )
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
                        Text(stringResource(if (streetPage >= 0) R.string.image_export else R.string.image_layers), textAlign = TextAlign.Center)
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
