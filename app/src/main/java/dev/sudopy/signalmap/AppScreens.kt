package dev.sudopy.signalmap

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.sudopy.signalmap.check.CheckDetailsSheet
import dev.sudopy.signalmap.check.SavedChecksScreen
import dev.sudopy.signalmap.check.SurveyModel
import dev.sudopy.signalmap.check.SurveyNotice
import dev.sudopy.signalmap.data.AppPreferences
import dev.sudopy.signalmap.export.ExportActions
import dev.sudopy.signalmap.export.ExportSheet
import dev.sudopy.signalmap.export.MapImageScreen
import dev.sudopy.signalmap.export.StreetPagesScreen
import dev.sudopy.signalmap.export.rememberExportActions
import dev.sudopy.signalmap.export.shareCsv
import dev.sudopy.signalmap.home.HomeScreen
import dev.sudopy.signalmap.home.rememberCheckEntry
import dev.sudopy.signalmap.home.rememberMapState
import dev.sudopy.signalmap.location.rememberLocationAccess
import dev.sudopy.signalmap.map.FieldMap
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.offline.MapPacksSheet
import dev.sudopy.signalmap.offline.OfflineMaps
import dev.sudopy.signalmap.offline.rememberOfflineMaps
import dev.sudopy.signalmap.project.ProjectSheet
import dev.sudopy.signalmap.settings.AboutScreen
import dev.sudopy.signalmap.settings.LicenseScreen
import dev.sudopy.signalmap.settings.SettingsScreen
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.update.Updates

internal enum class Screen { HOME, SAVED, SETTINGS, ABOUT, LICENSE, IMAGE, STREET_PAGES }

internal enum class Sheet { PROJECTS, EXPORT, MAPS }

private const val NO_CHECK = 0L

/** Which screen is open, and which sheet lies over it. Both survive turning the phone. */
@Composable
internal fun AppScreens(survey: SurveyModel, preferences: AppPreferences, updates: Updates, dark: Boolean, map: FieldMap) {
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }
    var openCheck by rememberSaveable { mutableLongStateOf(NO_CHECK) }
    val maps = rememberOfflineMaps(preferences)
    val place = rememberMapState()
    val entry = rememberCheckEntry(survey, place)
    val access = rememberLocationAccess(preferences) { entry.onLocationAnswer(it, maps) }
    val exports = rememberExportActions(survey)
    val import = rememberCsvImport(survey)
    val layer = preferences.mapLayer ?: if (dark) MapLayer.DARK else MapLayer.STREET
    val home = { screen = Screen.HOME }
    val notice: @Composable () -> Unit = { SurveyNotice(survey, entry::undo, Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(vertical = Dimens.spaceS)) }

    when (screen) {
        Screen.HOME -> HomeScreen(survey, preferences, updates, maps, access, place, entry, layer, map, onCheck = { openCheck = it.id }, onOpen = { screen = it }, onSheet = { sheet = it }, onImport = import)

        Screen.SAVED -> SavedChecksScreen(survey, onOpen = { openCheck = it.id }, onBack = home, notice = notice)

        Screen.SETTINGS -> SettingsScreen(preferences, updates, maps.region, access, onMaps = { sheet = Sheet.MAPS }, onAbout = { screen = Screen.ABOUT }, onBack = home)

        Screen.ABOUT -> AboutScreen(onLicense = { screen = Screen.LICENSE }, onBack = { screen = Screen.SETTINGS })

        Screen.LICENSE -> LicenseScreen(onBack = { screen = Screen.ABOUT })

        Screen.IMAGE -> UnderNotice(notice) {
            MapImageScreen(survey.store, survey.project.id, maps, layer, preferences.survey, exports, onBack = home, onSaved = { survey.tell(R.string.image_saved) })
        }

        Screen.STREET_PAGES -> StreetPagesScreen(survey.store, survey.project.id, maps, layer, onBack = home, onMaps = { sheet = Sheet.MAPS })
    }
    AppSheet(sheet, survey, maps, exports, onOpen = {
        sheet = null
        screen = it
    }, onDismiss = { sheet = null })
    survey.find(openCheck)?.let { check ->
        CheckDetailsSheet(check, survey.open, onDelete = {
            openCheck = NO_CHECK
            survey.delete(check)
        }, onDismiss = { openCheck = NO_CHECK })
    }
}

@Composable
private fun AppSheet(sheet: Sheet?, survey: SurveyModel, maps: OfflineMaps, exports: ExportActions, onOpen: (Screen) -> Unit, onDismiss: () -> Unit) {
    when (sheet) {
        Sheet.PROJECTS -> ProjectSheet(survey, onDismiss)

        Sheet.EXPORT -> ExportSheet(
            hasPins = survey.marks.pins.isNotEmpty(),
            onImage = { onOpen(Screen.IMAGE) },
            onStreetPages = { onOpen(Screen.STREET_PAGES) },
            onSaveCsv = {
                onDismiss()
                exports.saveCsv(survey.project.id)
            },
            onShareCsv = {
                onDismiss()
                exports.shareCsv(survey.project.id)
            },
            onDismiss = onDismiss,
        )

        Sheet.MAPS -> MapPacksSheet(
            directory = maps.directory,
            active = maps.shown,
            downloadingId = maps.download.downloadingId,
            progress = maps.download.progress,
            failedId = maps.download.failedId,
            onDismiss = onDismiss,
            onSelect = maps::use,
            onDownload = maps::download,
        )

        null -> Unit
    }
}

/** A screen with its buttons at the bottom keeps them free: the message lies under the top bar. */
@Composable
private fun UnderNotice(notice: @Composable () -> Unit, content: @Composable () -> Unit) = Box(Modifier.fillMaxSize()) {
    content()
    Box(Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = Dimens.toolbarHeight)) { notice() }
}

@Composable
private fun rememberCsvImport(survey: SurveyModel): () -> Unit {
    var project by rememberSaveable { mutableLongStateOf(0L) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) survey.importCsv(uri, project)
    }
    return {
        project = survey.project.id
        try {
            picker.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream"))
        } catch (_: ActivityNotFoundException) {
            survey.tell(R.string.csv_import_failed)
        }
    }
}
