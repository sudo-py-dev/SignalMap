package dev.sudopy.signalmap

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.io.File
import java.net.URI

internal val NorthernIsraelPack = OfflineMapPack(
    "israel-north",
    35_848_758L,
    "29b5f30b58bd033297640add858a1ddffa29487e3a5a18ea88179182d55600e9",
)

internal val PublishedMapPacks = listOf(
    MapPackDownload(
        NorthernIsraelPack,
        URI.create("https://github.com/sudo-py-dev/SignalMap/releases/download/map-data-israel-north-20261212/israel-north-20261212.pmtiles"),
    ),
)

@Composable
internal fun MapPacksSheet(
    directory: File,
    offlineReady: Boolean,
    downloading: Boolean,
    failed: Boolean,
    onDismiss: () -> Unit,
    onInstall: (() -> File) -> Unit,
) {
    val context = LocalContext.current
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            onInstall {
                val source = checkNotNull(context.contentResolver.openInputStream(uri))
                installOfflineMapPack(directory, NorthernIsraelPack, source)
            }
        }
    }
    GlassSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.osm_download_area), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.osm_north_area))
            if (PublishedMapPacks.isEmpty()) Text(stringResource(R.string.osm_catalog_unavailable))
            PublishedMapPacks.forEach { entry ->
                TextButton(enabled = !downloading, onClick = { onInstall { downloadOfflineMapPack(directory, entry) } }) {
                    Text(stringResource(R.string.osm_download_north))
                }
            }
            TextButton(enabled = !downloading, onClick = { open.launch(arrayOf("application/octet-stream", "*/*")) }) {
                Text(stringResource(R.string.osm_import_pack))
            }
            if (offlineReady) Text(stringResource(R.string.osm_pack_ready))
            if (downloading) {
                Text(stringResource(R.string.osm_pack_loading))
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            if (failed) Text(stringResource(R.string.osm_pack_failed), color = MaterialTheme.colorScheme.error)
        }
    }
}
