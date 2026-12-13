package dev.sudopy.signalmap

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal val NorthernIsraelPack = OfflineMapPack(
    "israel-north",
    35_848_758L,
    "29b5f30b58bd033297640add858a1ddffa29487e3a5a18ea88179182d55600e9",
)

// Populate only after the assets are approved, published and independently verified.
private val PublishedMapPacks = emptyList<MapPackDownload>()

@Composable
internal fun MapPacksSheet(directory: File, onDismiss: () -> Unit, onInstalled: (File) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val start: (() -> File) -> Unit = { load ->
        busy = true
        failed = false
        scope.launch {
            try {
                onInstalled(withContext(Dispatchers.IO) { load() })
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            } finally {
                busy = false
            }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            start {
                val source = checkNotNull(context.contentResolver.openInputStream(uri))
                installOfflineMapPack(directory, NorthernIsraelPack, source)
            }
        }
    }
    GlassSheet(onDismiss = { if (!busy) onDismiss() }) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.osm_download_area), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.osm_north_area))
            if (PublishedMapPacks.isEmpty()) Text(stringResource(R.string.osm_catalog_unavailable))
            PublishedMapPacks.forEach { entry ->
                TextButton(enabled = !busy, onClick = { start { downloadOfflineMapPack(directory, entry) } }) { Text(entry.pack.id) }
            }
            TextButton(enabled = !busy, onClick = { open.launch(arrayOf("application/octet-stream", "*/*")) }) {
                Text(stringResource(R.string.osm_import_pack))
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (failed) Text(stringResource(R.string.osm_pack_failed), color = MaterialTheme.colorScheme.error)
        }
    }
}
