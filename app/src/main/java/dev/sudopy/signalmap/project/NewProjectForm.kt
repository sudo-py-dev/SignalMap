package dev.sudopy.signalmap.project

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.data.PROJECT_NAME_LIMIT
import dev.sudopy.signalmap.data.projectName
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.GlassAction
import dev.sudopy.signalmap.ui.GlassField
import dev.sudopy.signalmap.ui.GlassOutlinedAction
import dev.sudopy.signalmap.ui.signalHaptic

/** Icon plus words, so creating a project needs no guessing. */
@Composable
internal fun NewProjectButton(enabled: Boolean, onClick: () -> Unit) {
    val view = LocalView.current
    GlassOutlinedAction(
        onClick = {
            view.signalHaptic()
            onClick()
        },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().testTag("project-new"),
    ) {
        Icon(Icons.Outlined.Add, null, Modifier.size(Dimens.selectionIcon))
        Spacer(Modifier.width(Dimens.spaceS))
        Text(stringResource(R.string.project_new))
    }
}

@Composable
internal fun NewProjectForm(name: String, enabled: Boolean, onCreate: () -> Unit, onName: (String) -> Unit) {
    val valid = projectName(name) != null
    val wrong = name.isNotEmpty() && !valid
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.spaceM)) {
        GlassField(
            value = name,
            onValueChange = { onName(it.take(PROJECT_NAME_LIMIT + 1)) },
            enabled = enabled,
            label = { Text(stringResource(R.string.project_name)) },
            supportingText = { if (wrong) Text(stringResource(R.string.project_name_error, PROJECT_NAME_LIMIT)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onCreate() }),
            isError = wrong,
            modifier = Modifier.fillMaxWidth().testTag("project-name"),
        )
        GlassAction(
            onClick = onCreate,
            enabled = enabled && valid,
            modifier = Modifier.fillMaxWidth().testTag("project-create"),
        ) { Text(stringResource(R.string.project_create)) }
    }
}
