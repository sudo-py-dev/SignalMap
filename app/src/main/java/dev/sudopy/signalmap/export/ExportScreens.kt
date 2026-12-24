package dev.sudopy.signalmap.export

import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.CheckStore
import dev.sudopy.signalmap.data.SurveyPreferences
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.offline.OfflineMaps
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.GlassBackToolbar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Every check of the project, read when the screen opens. The map keeps only the newest ones. */
@Composable
private fun WithAllChecks(store: CheckStore, projectId: Long, title: Int, onBack: () -> Unit, content: @Composable (List<Check>) -> Unit) {
    var checks by remember(store, projectId) { mutableStateOf<List<Check>?>(null) }
    var failed by remember(store, projectId) { mutableStateOf(false) }
    LaunchedEffect(store, projectId) {
        try {
            checks = withContext(Dispatchers.IO) { store.load(projectId) }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.e("SignalMap", "The checks were not read", error)
            failed = true
        }
    }
    val ready = checks
    if (ready != null) {
        content(ready)
    } else {
        BackHandler(onBack = onBack)
        Column(Modifier.fillMaxSize()) {
            GlassBackToolbar(stringResource(title), onBack)
            Box(Modifier.weight(1f).align(Alignment.CenterHorizontally), contentAlignment = Alignment.Center) {
                if (failed) Text(stringResource(R.string.open_error), Modifier.padding(Dimens.spaceL)) else CircularProgressIndicator(Modifier.size(Dimens.previewProgress))
            }
        }
    }
}

@Composable
internal fun MapImageScreen(
    store: CheckStore,
    projectId: Long,
    maps: OfflineMaps,
    layer: MapLayer,
    preferences: SurveyPreferences,
    actions: ExportActions,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) = WithAllChecks(store, projectId, R.string.image_export, onBack) { checks ->
    val saver: PictureSaver = viewModel()
    val save = rememberPictureSaving(saver, onSaved)
    ImageExportScreen(
        checks,
        onDismiss = onBack,
        archive = maps.archive,
        mapLayer = layer,
        sharing = actions.sharing,
        saving = saver.saving,
        saveFailed = saver.failed,
        initialLayers = preferences.imageLayers(maps.archive != null),
        onShare = { actions.sharePicture(it, ShareFormat.PNG.filename) },
        onShareStreet = { picture, page -> actions.sharePicture(picture, streetListFilename(page)) },
        onExportStreet = { picture, page -> save(picture, streetListFilename(page)) },
        onExport = { save(it, ShareFormat.PNG.filename) },
    )
}

private fun streetListFilename(page: Int) = "SignalMap-streets-$page.png"

@Composable
internal fun StreetPagesScreen(store: CheckStore, projectId: Long, maps: OfflineMaps, layer: MapLayer, onBack: () -> Unit, onMaps: () -> Unit) = WithAllChecks(store, projectId, R.string.street_pages_export, onBack) { checks ->
    StreetMapPagesScreen(checks, maps.archive, maps.directory, layer, onBack = onBack, onMaps = onMaps)
}
