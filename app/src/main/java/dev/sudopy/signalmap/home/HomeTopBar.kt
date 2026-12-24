package dev.sudopy.signalmap.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.Screen
import dev.sudopy.signalmap.check.SurveyModel
import dev.sudopy.signalmap.project.ProjectPickerButton
import dev.sudopy.signalmap.project.label
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.GlassDivider
import dev.sudopy.signalmap.ui.GlassIconButton
import dev.sudopy.signalmap.ui.GlassMenu
import dev.sudopy.signalmap.ui.GlassMenuItem
import dev.sudopy.signalmap.ui.GlassToolbar
import dev.sudopy.signalmap.ui.GlassVerticalDivider

@Composable
internal fun HomeTopBar(
    survey: SurveyModel,
    locationNeeded: Boolean,
    onProjects: () -> Unit,
    onOpen: (Screen) -> Unit,
    onLocation: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
) = GlassToolbar(
    capsule = true,
    overContent = true,
    title = {
        ProjectPickerButton(
            label = if (survey.ready) survey.project.label() else stringResource(R.string.app_name),
            ready = survey.ready,
            enabled = survey.open,
            overContent = true,
            embedded = true,
            onClick = onProjects,
        )
    },
    actions = {
        GlassIconButton(onClick = { onOpen(Screen.SAVED) }, overContent = true, framed = false) {
            Icon(Icons.AutoMirrored.Outlined.List, stringResource(R.string.saved_checks))
        }
        GlassVerticalDivider()
        MoreMenu(
            locationNeeded = locationNeeded,
            exportAvailable = survey.open && survey.history.isNotEmpty(),
            importAvailable = survey.open,
            surveyCanEnd = survey.open && survey.session != null,
            onLocation = onLocation,
            onExport = onExport,
            onImport = onImport,
            onEndSurvey = survey::endSurvey,
            onSettings = { onOpen(Screen.SETTINGS) },
        )
    },
)

@Composable
internal fun MoreMenu(
    locationNeeded: Boolean,
    exportAvailable: Boolean,
    importAvailable: Boolean,
    surveyCanEnd: Boolean,
    onLocation: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onEndSurvey: () -> Unit,
    onSettings: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }

    @Composable
    fun Item(text: Int, icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean = true, action: () -> Unit) = GlassMenuItem(stringResource(text), icon, enabled) {
        open = false
        action()
    }
    Box {
        GlassIconButton(onClick = { open = true }, overContent = true, framed = false) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.more)) }
        GlassMenu(open, onDismiss = { open = false }) {
            if (locationNeeded) Item(R.string.enable_location, Icons.Outlined.LocationOn, action = onLocation)
            Item(R.string.export, Icons.Outlined.IosShare, exportAvailable, onExport)
            Item(R.string.import_csv, Icons.Outlined.FileOpen, importAvailable, onImport)
            if (surveyCanEnd) Item(R.string.end_survey, Icons.Outlined.Flag, action = onEndSurvey)
            GlassDivider(Modifier.padding(horizontal = Dimens.spaceL))
            Item(R.string.settings, Icons.Outlined.Settings, action = onSettings)
        }
    }
}
