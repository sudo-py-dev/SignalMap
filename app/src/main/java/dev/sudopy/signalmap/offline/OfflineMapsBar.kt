package dev.sudopy.signalmap.offline

import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.GlassAction
import dev.sudopy.signalmap.ui.GlassPanel
import dev.sudopy.signalmap.ui.GlassRowArrow
import java.text.NumberFormat

/** The line above the dock, or null when the installed map fits and there is nothing to say. */
@Composable
internal fun offlineMapsStatus(maps: OfflineMaps, fix: GpsFix?, onOpen: () -> Unit): (@Composable () -> Unit)? {
    val download = maps.download
    val region = maps.region
    val suggestion = maps.suggestion(fix, SystemClock.elapsedRealtime())
    if (region != null && suggestion == null && download.downloadingId == null && download.failedId == null) return null
    val installed = suggestion?.let(maps::fileOf)
    val shortcut = suggestion?.takeIf { download.downloadingId == null }?.let {
        stringResource(
            when {
                installed != null -> R.string.osm_use_nearby_region
                download.failedId == it.id -> R.string.osm_retry_nearby_region
                else -> R.string.osm_download_nearby_region
            },
            stringResource(it.label),
        )
    }
    val status = when {
        download.downloadingId != null -> stringResource(R.string.osm_region_downloading)
        download.failedId != null -> stringResource(R.string.osm_region_download_failed)
        else -> stringResource(region?.label ?: R.string.osm_map_overview_short)
    }
    return {
        OfflineMapsBar(
            onOpen = onOpen,
            status = status,
            shortcutLabel = shortcut,
            progress = download.progress.takeIf { download.downloadingId != null },
            downloadingRegion = PublishedMapRegions.firstOrNull { it.id == download.downloadingId }?.let { stringResource(it.label) },
            onShortcut = { if (installed != null) maps.use(installed) else suggestion?.let(maps::download) },
        )
    }
}

@Composable
internal fun OfflineMapsBar(
    onOpen: () -> Unit,
    status: String? = null,
    shortcutLabel: String? = null,
    progress: Int? = null,
    downloadingRegion: String? = null,
    onShortcut: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    GlassPanel(Modifier.padding(horizontal = Dimens.spaceL), overContent = true) {
        if (shortcutLabel != null) {
            GlassAction(onClick = onShortcut, modifier = Modifier.testTag("offline-map-shortcut"), height = Dimens.touchTarget) { Text(shortcutLabel) }
            return@GlassPanel
        }
        Row(
            modifier = Modifier.heightIn(min = Dimens.touchTarget).testTag("offline-maps")
                .clickable(role = Role.Button, onClick = onOpen).padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceXs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS),
        ) {
            if (progress == null) Icon(Icons.Outlined.Map, contentDescription = null, tint = colors.primary) else DownloadRing(progress)
            Column(Modifier.weight(1f, fill = progress != null)) {
                Text(downloadingRegion ?: stringResource(R.string.osm_offline_maps), style = MaterialTheme.typography.labelLarge)
                if (status != null) {
                    Text(status, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                }
            }
            if (progress != null && progress > 0) {
                val locale = LocalConfiguration.current.locales[0]
                val format = remember(locale) { NumberFormat.getPercentInstance(locale) }
                Text(format.format(progress / 100.0), style = MaterialTheme.typography.titleMedium)
            }
            GlassRowArrow(Icons.Outlined.KeyboardArrowDown)
        }
    }
}
