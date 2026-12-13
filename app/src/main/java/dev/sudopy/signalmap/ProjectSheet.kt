package dev.sudopy.signalmap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import dev.sudopy.signalmap.SignalMapDimensions as Dimens

@Composable
internal fun SurveyProject.label(): String = name ?: stringResource(R.string.default_project)

@Composable
internal fun ProjectSheet(survey: SurveyModel, onDismiss: () -> Unit) {
    val openedFrom = rememberSaveable { survey.project.id }
    var creating by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    val view = LocalView.current
    val working = survey.changingProject
    val validName = projectName(name) != null
    LaunchedEffect(survey.project.id) {
        if (survey.project.id != openedFrom) onDismiss()
    }
    GlassSheet(onDismiss = { if (!working) onDismiss() }) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(Dimens.spaceL),
            verticalArrangement = Arrangement.spacedBy(Dimens.spaceM),
        ) {
            Text(
                stringResource(if (creating) R.string.project_new else R.string.projects),
                style = MaterialTheme.typography.titleLarge,
            )
            if (creating) {
                GlassField(
                    value = name,
                    onValueChange = {
                        if (it.length <= PROJECT_NAME_LIMIT + 1) name = it
                        survey.clearProjectError()
                    },
                    enabled = !working,
                    label = { Text(stringResource(R.string.project_name)) },
                    supportingText = {
                        if (name.isNotEmpty() && !validName) Text(stringResource(R.string.project_name_error, PROJECT_NAME_LIMIT))
                    },
                    isError = name.isNotEmpty() && !validName,
                    modifier = Modifier.fillMaxWidth().testTag("project-name"),
                )
                GlassAction(
                    onClick = {
                        view.signalHaptic()
                        survey.createProject(name)
                    },
                    enabled = !working && validName,
                    modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.primaryControl).testTag("project-create"),
                ) { Text(stringResource(R.string.project_create)) }
                GlassTextAction(onClick = {
                    view.signalHaptic()
                    creating = false
                    survey.clearProjectError()
                }, enabled = !working) { Text(stringResource(R.string.cancel)) }
            } else {
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
                    survey.projects.forEach { candidate ->
                        val selected = candidate.id == survey.project.id
                        GlassPanel(Modifier.fillMaxWidth(), GlassControlShape) {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = Dimens.touchTarget)
                                    .selectable(selected, enabled = !working, role = Role.RadioButton) {
                                        view.signalHaptic()
                                        if (selected) onDismiss() else survey.selectProject(candidate)
                                    }.padding(horizontal = Dimens.spaceM),
                                horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                GlassChoiceMark(selected)
                                Text(candidate.label())
                            }
                        }
                    }
                }
                GlassAction(
                    onClick = {
                        view.signalHaptic()
                        survey.clearProjectError()
                        creating = true
                    },
                    enabled = !working,
                    modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.primaryControl),
                ) {
                    Icon(Icons.Outlined.CreateNewFolder, null, Modifier.padding(end = Dimens.spaceS))
                    Text(stringResource(R.string.project_new))
                }
            }
            if (working) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            if (survey.projectError != 0) {
                Text(
                    stringResource(survey.projectError),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
