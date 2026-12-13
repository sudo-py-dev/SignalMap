package dev.sudopy.signalmap

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.io.File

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
    GlassSheet(onDismiss = onDismiss) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.osm_offline_maps), style = MaterialTheme.typography.titleLarge)
            PublishedMapRegions.forEach { region ->
                val installed = region.installedFile(directory)
                val isActive = installed != null && installed == active
                val isDownloading = region.id == downloadingId
                GlassRowCard(selected = isActive) {
                    Column(Modifier.fillMaxWidth().padding(12.dp).testTag("region-${region.id}")) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(region.label), style = MaterialTheme.typography.titleMedium)
                                val mib = java.text.NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
                                    .format(region.download.pack.sizeBytes.toDouble() / (1024 * 1024))
                                val ready = if (installed != null) stringResource(R.string.osm_pack_ready) else "$mib MiB"
                                Text(ready, style = MaterialTheme.typography.bodySmall)
                            }
                            FilledTonalButton(
                                enabled = downloadingId == null && !isActive,
                                onClick = { if (installed == null) onDownload(region) else onSelect(installed) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("region-action-${region.id}"),
                            ) {
                                Text(
                                    stringResource(
                                        when {
                                            isDownloading -> R.string.osm_region_downloading
                                            isActive -> R.string.osm_region_active
                                            installed != null -> R.string.osm_region_use
                                            failedId == region.id -> R.string.osm_region_retry
                                            else -> R.string.osm_region_download
                                        },
                                    ),
                                )
                            }
                        }
                        if (isDownloading) DownloadProgress(progress)
                        if (failedId == region.id) Text(stringResource(R.string.osm_pack_failed), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
internal fun DownloadProgress(percent: Int) {
    val fraction = animateFloatAsState(percent / 100f, tween(220), label = "Map download")
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        if (percent == 0) {
            LinearProgressIndicator(Modifier.weight(1f))
        } else {
            LinearProgressIndicator(progress = { fraction.value }, modifier = Modifier.weight(1f))
            Text(java.text.NumberFormat.getPercentInstance().format(percent / 100.0), style = MaterialTheme.typography.labelMedium)
        }
    }
}
