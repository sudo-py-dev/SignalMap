package dev.sudopy.signalmap.offline

import android.text.format.Formatter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.ui.GlassAction
import dev.sudopy.signalmap.ui.GlassRowCard
import dev.sudopy.signalmap.ui.GlassSheet
import dev.sudopy.signalmap.ui.SignalMapAlpha
import java.io.File
import java.text.Collator
import java.text.NumberFormat
import dev.sudopy.signalmap.ui.SignalMapDimensions as Dimens

@Composable
internal fun MapPacksSheet(
    directory: File,
    active: File?,
    downloadingId: String?,
    failedId: String?,
    onDismiss: () -> Unit,
    onSelect: (File) -> Unit,
    onDownload: (MapRegion) -> Unit,
    progress: Int = 0,
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val regions = remember(context, locale) {
        val collator = Collator.getInstance(locale)
        PublishedMapRegions.sortedWith(compareBy(collator) { context.getString(it.label) })
    }
    GlassSheet(onDismiss = onDismiss) {
        Column(
            Modifier.fillMaxWidth().testTag("map-packs-sheet").heightIn(max = Dimens.sheetMaxHeight).verticalScroll(rememberScrollState())
                .padding(start = Dimens.spaceL, end = Dimens.spaceL, top = Dimens.spaceXl, bottom = Dimens.spaceL),
            verticalArrangement = Arrangement.spacedBy(Dimens.spaceM),
        ) {
            Text(stringResource(R.string.osm_offline_maps), style = MaterialTheme.typography.titleLarge)
            regions.forEach { region ->
                val installed = region.installedFile(directory)
                val isActive = installed != null && installed == active
                val isDownloading = region.id == downloadingId
                GlassRowCard(selected = isActive) {
                    Column(Modifier.fillMaxWidth().padding(Dimens.spaceM).testTag("region-${region.id}")) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(region.label), style = MaterialTheme.typography.titleMedium)
                                // Plain "31 MB", in the app language's number format.
                                val size = remember(region, context) { Formatter.formatShortFileSize(context, region.download.pack.sizeBytes) }
                                val ready = when {
                                    isDownloading && progress > 0 -> {
                                        val locale = LocalConfiguration.current.locales[0]
                                        val percent = remember(locale) { NumberFormat.getPercentInstance(locale) }.format(progress / 100.0)
                                        stringResource(R.string.osm_region_download_percent, percent)
                                    }

                                    isDownloading -> stringResource(R.string.osm_region_downloading)

                                    installed != null -> stringResource(R.string.osm_pack_ready)

                                    else -> size
                                }
                                Text(ready, style = MaterialTheme.typography.bodySmall)
                            }
                            if (isDownloading) {
                                Box(Modifier.size(Dimens.touchTarget), contentAlignment = Alignment.Center) {
                                    DownloadRing(progress, Modifier.testTag("region-progress-${region.id}"))
                                }
                            } else if (isActive) {
                                // The map in use is a state, not an action: a label with a check, never a dead button.
                                Row(
                                    Modifier.heightIn(min = Dimens.touchTarget).padding(horizontal = Dimens.spaceS)
                                        .semantics(mergeDescendants = true) {}.testTag("region-action-${region.id}"),
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.spaceXs),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Outlined.Check, null, Modifier.size(Dimens.selectionIcon), tint = MaterialTheme.colorScheme.tertiary)
                                    Text(stringResource(R.string.osm_region_active), style = MaterialTheme.typography.labelLarge)
                                }
                            } else {
                                GlassAction(
                                    enabled = downloadingId == null,
                                    onClick = { if (installed == null) onDownload(region) else onSelect(installed) },
                                    height = Dimens.touchTarget,
                                    modifier = Modifier.testTag("region-action-${region.id}"),
                                ) {
                                    Text(
                                        stringResource(
                                            when {
                                                installed != null -> R.string.osm_region_use
                                                failedId == region.id -> R.string.osm_region_retry
                                                else -> R.string.osm_region_download
                                            },
                                        ),
                                    )
                                }
                            }
                        }
                        if (failedId == region.id) Text(stringResource(R.string.osm_pack_failed), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
internal fun DownloadRing(percent: Int, modifier: Modifier = Modifier) {
    val fraction = animateFloatAsState(percent / 100f, tween(220), label = "Area download")
    val color = MaterialTheme.colorScheme.tertiary
    Box(modifier.size(Dimens.spaceXxl), contentAlignment = Alignment.Center) {
        if (percent == 0) {
            CircularProgressIndicator(Modifier.fillMaxSize(), color = color, strokeWidth = Dimens.progressStroke, strokeCap = StrokeCap.Round)
        } else {
            CircularProgressIndicator(
                progress = { fraction.value },
                modifier = Modifier.fillMaxSize(),
                color = color,
                trackColor = color.copy(alpha = SignalMapAlpha.progressTrack),
                strokeWidth = Dimens.progressStroke,
                strokeCap = StrokeCap.Round,
            )
        }
        Icon(Icons.Outlined.ArrowDownward, null, Modifier.size(Dimens.inlineProgress), tint = color)
    }
}
