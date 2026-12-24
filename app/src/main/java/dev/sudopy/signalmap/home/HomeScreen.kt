package dev.sudopy.signalmap.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.Screen
import dev.sudopy.signalmap.Sheet
import dev.sudopy.signalmap.check.RadioDetailsSheet
import dev.sudopy.signalmap.check.SurveyModel
import dev.sudopy.signalmap.check.SurveyNotice
import dev.sudopy.signalmap.data.AppPreferences
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.location.LocationAccess
import dev.sudopy.signalmap.location.LocationDialog
import dev.sudopy.signalmap.map.FieldMap
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.map.follow
import dev.sudopy.signalmap.offline.OfflineMaps
import dev.sudopy.signalmap.offline.offlineMapsStatus
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.NoticeBar
import dev.sudopy.signalmap.update.UpdateCard
import dev.sudopy.signalmap.update.Updates

/** The map with everything around it: the top bar, the map tools, and the dock that logs a check with one tap. */
@Composable
internal fun HomeScreen(
    survey: SurveyModel,
    preferences: AppPreferences,
    updates: Updates,
    maps: OfflineMaps,
    access: LocationAccess,
    place: MapState,
    entry: CheckEntry,
    layer: MapLayer,
    map: FieldMap,
    onCheck: (Check) -> Unit,
    onOpen: (Screen) -> Unit,
    onSheet: (Sheet) -> Unit,
    onImport: () -> Unit,
) {
    var searching by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = searching) { searching = false }
    MapEffects(place, access, maps)
    ForgetSpotOfOtherProject(survey, place)
    if (preferences.survey.keepScreenOn && survey.session != null) KeepScreenOn()
    val follow = {
        access.refresh()
        if (access.ready) place.follow(maps) else entry.askingLocation = true
    }
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            HomeTopBar(
                survey,
                locationNeeded = !access.ready,
                onProjects = {
                    survey.clearProjectError()
                    onSheet(Sheet.PROJECTS)
                },
                onOpen = onOpen,
                onLocation = { entry.askingLocation = true },
                onImport = onImport,
                onExport = { onSheet(Sheet.EXPORT) },
            )
        },
        bottomBar = {
            HomeBottomBar(
                offlineMaps = if (searching) null else offlineMapsStatus(maps, place.cameraFix.takeIf { access.ready }) { onSheet(Sheet.MAPS) },
                modifier = Modifier.imePadding(),
            ) {
                HomeDock(survey, updates, maps, access, place, entry, searching) { searching = false }
            }
        },
    ) { insets ->
        key(survey.project.id) {
            HomeMap(survey, preferences, maps, access, place, layer, map, searching, insets, onCheck, onSearch = { searching = true }, onFollow = follow, onSaved = { onOpen(Screen.SAVED) })
        }
    }
    if (entry.askingLocation || (entry.waiting != null && !entry.answered && !access.asked)) {
        val skip = { entry.skipLocation(access) }
        LocationDialog(
            systemOn = access.systemOn,
            skipLabel = if (entry.waiting == null) R.string.location_later else R.string.location_save_without,
            onAllow = { entry.allowLocation(access) },
            onSkip = skip,
            onDismiss = skip,
        )
    }
    if (entry.editing) RadioDetailsSheet(entry.draft, { entry.draft = it }, onDismiss = { entry.editing = false })
}

@Composable
private fun HomeDock(survey: SurveyModel, updates: Updates, maps: OfflineMaps, access: LocationAccess, place: MapState, entry: CheckEntry, searching: Boolean, onSearched: () -> Unit) = Column(
    Modifier.fillMaxWidth().padding(vertical = Dimens.spaceS).testTag("home-dock"),
    verticalArrangement = Arrangement.spacedBy(Dimens.spaceS),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    if (searching) {
        Column(Modifier.padding(horizontal = Dimens.spaceL)) {
            MapSearchBar(maps.installed(), onClose = onSearched) { result ->
                place.show(result, maps)
                onSearched()
            }
        }
        return@Column
    }
    HomeNotice(survey, entry)
    // Never in the middle of a survey, and never next to another message.
    if (survey.open && survey.notice == null && survey.marks.sessionCount == 0 && place.picked == null) UpdateCard(updates)
    if (survey.surveyStopped) {
        StartSurveyButton(enabled = survey.open, onStart = survey::startSurvey)
    } else {
        if (place.picked != null) SelectedSpot(onClear = place::clearPick)
        CheckDock(survey.marks.sessionCount, entry.draft, enabled = survey.open, onDetails = { entry.editing = true }) { entry.choose(it, access) }
    }
}

@Composable
private fun HomeNotice(survey: SurveyModel, entry: CheckEntry) {
    val busy = when {
        survey.changingProject -> R.string.project_opening
        !survey.ready && survey.notice == null -> R.string.loading
        else -> null
    }
    if (busy == null) {
        SurveyNotice(survey, entry::undo)
    } else {
        NoticeBar(stringResource(busy), lasting = true, modifier = Modifier.padding(horizontal = Dimens.spaceL)) {}
    }
}

/** A spot chosen in one project never slips into another one. */
@Composable
private fun ForgetSpotOfOtherProject(survey: SurveyModel, place: MapState) {
    var seen by rememberSaveable { mutableLongStateOf(0L) }
    LaunchedEffect(survey.ready, survey.project.id) {
        if (!survey.ready) return@LaunchedEffect
        if (seen != 0L && seen != survey.project.id) place.picked = null
        seen = survey.project.id
    }
}

@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}
