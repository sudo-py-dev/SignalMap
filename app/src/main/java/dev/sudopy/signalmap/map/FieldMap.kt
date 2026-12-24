package dev.sudopy.signalmap.map

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.GpsFix
import org.maplibre.android.camera.CameraPosition
import java.io.File

/** Everything the live map shows. */
internal data class MapScene(
    val archive: File?,
    val layer: MapLayer,
    val checks: List<Check>,
    val picked: GpsFix?,
    val live: GpsFix?,
    val cameraHint: GpsFix?,
    val following: Boolean,
    val recenterRequest: Int,
    val drivingView: Boolean,
    val northUp: Boolean,
    val northRequest: Int,
    val searchTarget: MapName?,
    val startCamera: CameraPosition?,
)

/** Everything the live map tells the screen around it. */
internal data class MapActions(
    val onCheck: (Check) -> Unit,
    val onPick: (Double, Double) -> Unit,
    val onClearPick: () -> Unit,
    val onPan: () -> Unit,
    val onLoaded: (Boolean) -> Unit,
    val onRecentered: (Int) -> Unit,
    val onSearchCentered: () -> Unit,
    val onSaveCamera: (CameraPosition) -> Unit,
)

/** The map is handed to the home screen, so tests can draw the screen without the map engine. */
internal typealias FieldMap = @Composable (MapScene, MapActions, Modifier) -> Unit

internal val LiveFieldMap: FieldMap = { scene, actions, modifier ->
    OfflineFieldMap(
        archive = scene.archive,
        layer = scene.layer,
        pinned = scene.checks,
        picked = scene.picked,
        live = scene.live,
        cameraHint = scene.cameraHint,
        following = scene.following,
        recenterRequest = scene.recenterRequest,
        onPan = actions.onPan,
        onPick = actions.onPick,
        onLoaded = actions.onLoaded,
        modifier = modifier,
        onSavedPoint = actions.onCheck,
        onClearPick = actions.onClearPick,
        initialCamera = scene.startCamera,
        onSaveCamera = actions.onSaveCamera,
        onRecentered = actions.onRecentered,
        drivingView = scene.drivingView,
        northUp = scene.northUp,
        northResetRequest = scene.northRequest,
        searchTarget = scene.searchTarget,
        onSearchCentered = actions.onSearchCentered,
    )
}
