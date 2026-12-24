package dev.sudopy.signalmap.project

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.check.SurveyModel
import dev.sudopy.signalmap.data.PROJECT_NAME_LIMIT
import dev.sudopy.signalmap.data.SurveyProject
import dev.sudopy.signalmap.data.projectName
import dev.sudopy.signalmap.ui.GlassAction
import dev.sudopy.signalmap.ui.GlassChoiceMark
import dev.sudopy.signalmap.ui.GlassField
import dev.sudopy.signalmap.ui.GlassIconButton
import dev.sudopy.signalmap.ui.GlassOutlinedAction
import dev.sudopy.signalmap.ui.GlassRowCard
import dev.sudopy.signalmap.ui.GlassSheet
import dev.sudopy.signalmap.ui.GlassSheetRow
import dev.sudopy.signalmap.ui.signalHaptic
import dev.sudopy.signalmap.ui.SignalMapDimensions as Dimens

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
    val projects = remember(survey.projects, survey.project.id) {
        survey.projects.sortedBy { it.id != survey.project.id }
    }
    val leaveForm = {
        creating = false
        survey.clearProjectError()
    }
    val create = {
        if (validName && !working) {
            view.signalHaptic()
            survey.createProject(name)
        }
    }
    LaunchedEffect(survey.project.id) {
        if (survey.project.id != openedFrom) onDismiss()
    }
    GlassSheet(
        onDismiss = { if (!working) onDismiss() },
        expandOnOpen = true,
        respectHorizontalInsets = true,
    ) {
        BackHandler(enabled = creating && !working, onBack = leaveForm)
        LazyColumn(
            Modifier.fillMaxWidth().imePadding().selectableGroup(),
            contentPadding = PaddingValues(start = Dimens.spaceL, end = Dimens.spaceL, top = Dimens.spaceXl, bottom = Dimens.spaceXl),
            verticalArrangement = Arrangement.spacedBy(Dimens.spaceM),
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spaceM),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (creating) {
                        GlassIconButton(onClick = leaveForm, enabled = !working) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
                        }
                    }
                    val hint = when {
                        creating -> R.string.project_new_hint
                        survey.session != null -> R.string.project_switch_hint
                        else -> null
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spaceXs)) {
                        Text(
                            stringResource(if (creating) R.string.project_new else R.string.projects),
                            Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleLarge,
                        )
                        if (hint != null) {
                            Text(
                                stringResource(hint),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    if (!creating) {
                        // Icon plus words, so creating a project needs no guessing.
                        GlassOutlinedAction(
                            onClick = {
                                view.signalHaptic()
                                survey.clearProjectError()
                                creating = true
                            },
                            enabled = !working,
                            height = Dimens.touchTarget,
                            modifier = Modifier.testTag("project-new"),
                        ) {
                            Icon(Icons.Outlined.Add, null, Modifier.size(Dimens.selectionIcon))
                            Spacer(Modifier.width(Dimens.spaceS))
                            Text(stringResource(R.string.project_new), maxLines = 1)
                        }
                    }
                }
            }
            if (creating) {
                item {
                    GlassField(
                        value = name,
                        onValueChange = {
                            if (it.length <= PROJECT_NAME_LIMIT + 1) name = it
                            survey.clearProjectError()
                        },
                        enabled = !working,
                        label = { Text(stringResource(R.string.project_name)) },
                        supportingText = {
                            if (name.isNotEmpty() && !validName) {
                                Text(
                                    stringResource(R.string.project_name_error, PROJECT_NAME_LIMIT),
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { create() }),
                        isError = name.isNotEmpty() && !validName,
                        modifier = Modifier.fillMaxWidth().testTag("project-name"),
                    )
                }
                item {
                    GlassAction(
                        onClick = create,
                        enabled = !working && validName,
                        modifier = Modifier.fillMaxWidth().testTag("project-create"),
                    ) { Text(stringResource(R.string.project_create)) }
                }
            } else {
                items(projects, key = SurveyProject::id) { candidate ->
                    val selected = candidate.id == survey.project.id
                    ProjectRow(candidate, selected, enabled = !working) {
                        view.signalHaptic()
                        if (selected) onDismiss() else survey.selectProject(candidate)
                    }
                }
            }
            if (working) {
                item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() } }
            }
            if (survey.projectError != 0) {
                item {
                    Text(
                        stringResource(survey.projectError),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProjectRow(project: SurveyProject, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    GlassRowCard(selected = selected) {
        GlassSheetRow(
            Icons.Outlined.Place,
            Modifier.selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
            highlighted = selected,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spaceXs)) {
                Text(project.label(), style = MaterialTheme.typography.titleMedium)
                if (selected) {
                    Text(
                        stringResource(R.string.project_active),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            GlassChoiceMark(selected)
        }
    }
}
