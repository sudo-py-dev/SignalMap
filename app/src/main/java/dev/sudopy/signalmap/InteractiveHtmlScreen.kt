package dev.sudopy.signalmap

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat
import dev.sudopy.signalmap.SignalMapDimensions as Dimens

private data class HtmlPreview(val layers: HtmlLayers, val rows: List<Check>, val result: HtmlPreviewResult)

private sealed interface HtmlPreviewResult {
    data class Ready(val bytes: ByteArray) : HtmlPreviewResult
    data object NoChecks : HtmlPreviewResult
    data object TooLarge : HtmlPreviewResult
    data object MissingMap : HtmlPreviewResult
    data object NoStreets : HtmlPreviewResult
    data object Failed : HtmlPreviewResult
}

private suspend fun loadInteractiveHtml(
    context: Context,
    rows: List<Check>,
    layers: HtmlLayers,
    active: File?,
    directory: File,
): HtmlPreviewResult = withContext(Dispatchers.IO) {
    try {
        val selection = selectHtmlSurvey(rows, layers) ?: return@withContext HtmlPreviewResult.NoChecks
        val installed = listOfNotNull(active) + PublishedMapRegions.mapNotNull { it.installedFile(directory) }
        val archive = installed.distinct().firstOrNull { mapRegionFor(it)?.let { region -> htmlRegionCovers(region, selection.crop) } == true }
            ?: return@withContext HtmlPreviewResult.MissingMap
        val roads = readHtmlRoads(archive, selection.crop)
        val names = htmlNames(MapNames.load(context), selection.crop)
        if (roads.isEmpty() && names.isEmpty()) return@withContext HtmlPreviewResult.NoStreets
        val locale = context.resources.configuration.locales[0]
        val count = selection.rows.size
        val words = HtmlWords(
            title = context.getString(R.string.image_title),
            counts = context.getString(R.string.html_checks_count, count),
            static = context.getString(R.string.html_static),
            zoomIn = context.getString(R.string.html_zoom_in),
            zoomOut = context.getString(R.string.html_zoom_out),
            reset = context.getString(R.string.html_reset),
            weak = context.getString(R.string.image_weak_areas),
            statuses = Result.entries.associateWith { context.getString(it.label) },
            language = locale.toLanguageTag(),
            rtl = android.text.TextUtils.getLayoutDirectionFromLocale(locale) == android.view.View.LAYOUT_DIRECTION_RTL,
        )
        val template = context.assets.open("html/survey-map.html").bufferedReader().use { it.readText() }
        HtmlPreviewResult.Ready(renderInteractiveHtml(template, selection, roads, names, layers, words))
    } catch (_: HtmlAreaTooLarge) {
        HtmlPreviewResult.TooLarge
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        HtmlPreviewResult.Failed
    }
}

@Composable
internal fun InteractiveHtmlScreen(
    rows: List<Check>,
    active: File?,
    directory: File,
    saving: Boolean,
    sharing: Boolean,
    saveFailed: Boolean,
    onBack: () -> Unit,
    onPng: () -> Unit,
    onMaps: () -> Unit,
    onSave: (ByteArray) -> Unit,
    onShare: (ByteArray) -> Unit,
) {
    val context = LocalContext.current
    var layers by remember { mutableStateOf(HtmlLayers()) }
    var showLayers by remember { mutableStateOf(false) }
    var showAreas by remember { mutableStateOf(false) }
    var areaLevel by remember { mutableIntStateOf(0) }
    var selectedArea by remember { mutableStateOf<List<Check>?>(null) }
    val source = selectedArea ?: rows
    var rendered by remember(active, directory, context) { mutableStateOf<HtmlPreview?>(null) }
    LaunchedEffect(source, layers, context, active, directory) {
        rendered = HtmlPreview(layers, source, loadInteractiveHtml(context, source, layers, active, directory))
    }
    val current = rendered?.takeIf { it.layers == layers && it.rows == source }?.result
    val bytes = (current as? HtmlPreviewResult.Ready)?.bytes
    val goBack = {
        when {
            showLayers -> showLayers = false
            showAreas -> showAreas = false
            else -> onBack()
        }
    }
    BackHandler(onBack = goBack)
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))) {
        GlassToolbar(
            title = {
                Text(
                    stringResource(
                        when {
                            showLayers -> R.string.image_layers
                            showAreas -> R.string.html_choose_area
                            else -> R.string.html_export
                        },
                    ),
                )
            },
            navigation = {
                GlassIconButton(onClick = goBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
                }
            },
            actions = {
                if (!showLayers && !showAreas) {
                    GlassIconButton(onClick = { bytes?.let(onShare) }, enabled = bytes != null && !saving && !sharing) {
                        Icon(Icons.Outlined.Share, stringResource(R.string.html_share))
                    }
                }
            },
        )
        when {
            showLayers -> Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(Dimens.spaceL),
                verticalArrangement = Arrangement.spacedBy(Dimens.spaceS),
            ) {
                Text(stringResource(R.string.image_section_signal), style = MaterialTheme.typography.titleMedium)
                GlassToggleRow(null, stringResource(R.string.image_dots), layers.dots) { layers = layers.copy(dots = it) }
                GlassToggleRow(null, stringResource(R.string.image_weak_areas), layers.weak, hint = stringResource(R.string.image_weak_areas_hint)) {
                    layers = layers.copy(weak = it)
                }
                Text(stringResource(R.string.image_section_checks), style = MaterialTheme.typography.titleMedium)
                Result.entries.forEach { result ->
                    GlassToggleRow(null, stringResource(result.label), result in layers.statuses) { enabled ->
                        layers = layers.copy(statuses = if (enabled) layers.statuses + result else layers.statuses - result)
                    }
                }
                GlassAction(onClick = { showLayers = false }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.html_show)) }
            }

            showAreas -> {
                val choices = remember(rows, layers.statuses, areaLevel) { htmlAreas(rows.filter { it.result in layers.statuses }, areaLevel) }
                val full = rows.count { it.fix != null && it.result in layers.statuses }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(Dimens.spaceL),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spaceS),
                ) {
                    item { Text(stringResource(R.string.html_area_description)) }
                    if (areaLevel < 4) {
                        item {
                            GlassOutlinedAction(onClick = { areaLevel++ }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.html_smaller_areas))
                            }
                        }
                    }
                    itemsIndexed(choices) { index, area ->
                        // Expand the chosen set back to all statuses in the same geographic cell so changing filters works.
                        val allAreas = remember(rows, areaLevel) { htmlAreas(rows, areaLevel) }
                        GlassOutlinedAction(
                            onClick = {
                                selectedArea = allAreas.firstOrNull { area.firstOrNull() in it } ?: area
                                showAreas = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.html_area_option, index + 1, area.size, full))
                        }
                    }
                }
            }

            else -> {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    when (current) {
                        null -> CircularProgressIndicator(Modifier.size(Dimens.previewProgress))
                        is HtmlPreviewResult.Ready -> HtmlWebPreview(current.bytes, Modifier.fillMaxSize())
                        HtmlPreviewResult.NoChecks -> Text(stringResource(R.string.html_no_checks), Modifier.padding(Dimens.spaceL))
                        HtmlPreviewResult.TooLarge -> Text(stringResource(R.string.html_too_large), Modifier.padding(Dimens.spaceL))
                        HtmlPreviewResult.MissingMap -> Text(stringResource(R.string.html_missing_pack), Modifier.padding(Dimens.spaceL))
                        HtmlPreviewResult.NoStreets -> Text(stringResource(R.string.html_no_streets), Modifier.padding(Dimens.spaceL))
                        HtmlPreviewResult.Failed -> Text(stringResource(R.string.html_failed), Modifier.padding(Dimens.spaceL))
                    }
                }
                Column(
                    Modifier.fillMaxWidth().padding(Dimens.spaceL),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spaceS),
                ) {
                    if (bytes != null) {
                        val formatted = NumberFormat.getIntegerInstance(context.resources.configuration.locales[0]).format(bytes.size)
                        Text(stringResource(R.string.html_size, formatted), style = MaterialTheme.typography.bodySmall)
                    }
                    val chosen = selectedArea
                    if (chosen != null) {
                        val shown = chosen.count { it.fix != null && it.result in layers.statuses }
                        val total = rows.count { it.fix != null && it.result in layers.statuses }
                        Text(stringResource(R.string.html_area_count, shown, total), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { selectedArea = null }) { Text(stringResource(R.string.html_full_area)) }
                    }
                    if (current == HtmlPreviewResult.TooLarge || current == HtmlPreviewResult.MissingMap) {
                        GlassOutlinedAction(onClick = { showAreas = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.html_choose_area)) }
                    }
                    if (current == HtmlPreviewResult.MissingMap) {
                        GlassOutlinedAction(onClick = onMaps, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.osm_offline_maps)) }
                    }
                    if (bytes == null && current != null) {
                        TextButton(onClick = onPng) { Text(stringResource(R.string.image_export)) }
                    }
                    if (saveFailed) Text(stringResource(R.string.html_failed), color = MaterialTheme.colorScheme.error)
                    Text(stringResource(R.string.html_privacy), style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
                        GlassOutlinedAction(onClick = { showLayers = true }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.image_layers)) }
                        GlassAction(
                            onClick = { bytes?.let(onSave) },
                            modifier = Modifier.weight(1f),
                            enabled = bytes != null && !sharing && !saving,
                        ) { Text(stringResource(R.string.html_save)) }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun HtmlWebPreview(bytes: ByteArray, modifier: Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.blockNetworkLoads = true
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true
                }
            }
        },
        onRelease = { it.destroy() },
        update = { view ->
            if (view.tag !== bytes) {
                view.tag = bytes
                view.loadDataWithBaseURL(null, bytes.decodeToString(), "text/html", "UTF-8", null)
            }
        },
    )
}
