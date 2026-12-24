package dev.sudopy.signalmap.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.check.SurveyModel
import dev.sudopy.signalmap.data.AppPreferences
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.mapPoint
import dev.sudopy.signalmap.location.LocationAccess
import dev.sudopy.signalmap.map.FieldMap
import dev.sudopy.signalmap.map.LiveMapAttribution
import dev.sudopy.signalmap.map.MapActions
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.map.MapScene
import dev.sudopy.signalmap.offline.OfflineMaps
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.GlassControlShape
import dev.sudopy.signalmap.ui.GlassPanel
import dev.sudopy.signalmap.ui.SignalMapAlpha
import dev.sudopy.signalmap.ui.signalHaptic
import kotlinx.coroutines.delay
import org.maplibre.android.camera.CameraPosition

private const val MAP_PATIENCE_MS = 8_000L

/** Where the map was left, for each project and each map area. */
internal class MapCameras : ViewModel() {
    val positions = mutableMapOf<Pair<Long, String?>, CameraPosition>()
}

@Composable
internal fun HomeMap(
    survey: SurveyModel,
    preferences: AppPreferences,
    maps: OfflineMaps,
    access: LocationAccess,
    place: MapState,
    layer: MapLayer,
    map: FieldMap,
    searching: Boolean,
    insets: PaddingValues,
    onCheck: (Check) -> Unit,
    onSearch: () -> Unit,
    onFollow: () -> Unit,
    onSaved: () -> Unit,
) {
    val view = LocalView.current
    val cameras: MapCameras = viewModel()
    val archive = maps.shown
    val camera = survey.project.id to archive?.name
    var loaded by remember(archive, layer) { mutableStateOf(false) }
    var late by remember(archive, layer) { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(archive, layer, loaded, attempt) {
        if (!loaded) {
            delay(MAP_PATIENCE_MS)
            late = true
        }
    }
    val scene = MapScene(
        archive = archive,
        layer = layer,
        checks = survey.marks.pins,
        picked = place.picked,
        live = place.liveFix,
        cameraHint = place.cameraFix,
        following = place.following,
        recenterRequest = place.recenterRequest,
        drivingView = preferences.drivingView,
        northUp = place.northUp,
        northRequest = place.northRequest,
        searchTarget = place.searchTarget,
        startCamera = cameras.positions[camera],
    )
    val actions = MapActions(
        onCheck = onCheck,
        onPick = { latitude, longitude ->
            val point = mapPoint(latitude, longitude)
            if (point != null && survey.open && !survey.surveyStopped) {
                view.signalHaptic()
                place.pick(point)
            }
        },
        onClearPick = { place.picked = null },
        onPan = { place.pauseForPan(preferences.drivingView) },
        onLoaded = {
            loaded = it
            if (it) late = false
        },
        onRecentered = { place.recentered = it },
        onSearchCentered = { place.searchTarget = null },
        onSaveCamera = { cameras.positions[camera] = it },
    )
    key(archive, attempt) { map(scene, actions, Modifier.fillMaxSize()) }
    TopShade(insets)
    BoxWithConstraints(Modifier.fillMaxSize().padding(insets)) {
        val low = maxHeight < Dimens.touchTarget * 3 + Dimens.spaceS * 2 + Dimens.spaceL * 2
        if (maxHeight >= Dimens.touchTarget) LiveMapAttribution(layer, Modifier.align(Alignment.BottomStart).padding(start = Dimens.spaceL))
        when {
            loaded && survey.marks.hasOlderPins -> OlderPinsNote(survey.marks.pins.size)

            late -> Box(Modifier.align(Alignment.TopCenter).padding(Dimens.spaceL)) {
                MapRecovery(onHistory = onSaved, onRetry = {
                    late = false
                    attempt++
                })
            }

            !loaded -> Box(Modifier.align(Alignment.TopCenter).padding(Dimens.spaceL)) { MapLoadingNotice() }
        }
        if (loaded && place.message != 0) LocationMessage(place.message)
        if (!searching && !late) {
            MapTools(
                layer = layer,
                drivingView = preferences.drivingView,
                following = place.following && access.ready,
                sideways = low,
                modifier = Modifier.align(if (low) Alignment.TopEnd else Alignment.CenterEnd),
                onSearch = onSearch,
                onLayer = preferences::chooseMapLayer,
                onDrivingView = {
                    preferences.useDrivingView(it)
                    onFollow()
                },
                onResetNorth = place::resetNorth,
                onFollow = onFollow,
                onUnfollow = place::stopFollowing,
            )
        }
    }
}

/** Keeps the clock and the battery readable over the map. */
@Composable
private fun TopShade(insets: PaddingValues) {
    val shade = MaterialTheme.colorScheme.background
    Box(
        Modifier.fillMaxWidth().height(insets.calculateTopPadding())
            .background(Brush.verticalGradient(listOf(shade.copy(alpha = SignalMapAlpha.topShade), Color.Transparent))),
    )
}

@Composable
private fun OlderPinsNote(shown: Int) = GlassPanel(Modifier.padding(start = Dimens.spaceL, top = Dimens.spaceXs), shape = GlassControlShape, overContent = true) {
    Text(stringResource(R.string.map_recent_pins, shown), Modifier.padding(Dimens.spaceM), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun BoxScope.LocationMessage(message: Int) = GlassPanel(
    Modifier.align(Alignment.TopCenter).padding(horizontal = Dimens.touchTarget + Dimens.spaceXl, vertical = Dimens.spaceXs),
    shape = GlassControlShape,
    overContent = true,
) {
    Text(
        stringResource(message),
        Modifier.padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceS).semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium,
    )
}
