package dev.sudopy.signalmap.project

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextOverflow
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.GlassActionShape
import dev.sudopy.signalmap.ui.GlassPanel
import dev.sudopy.signalmap.ui.signalHaptic

@Composable
internal fun ProjectPickerButton(label: String, ready: Boolean, enabled: Boolean, overContent: Boolean, embedded: Boolean = false, onClick: () -> Unit) {
    val view = LocalView.current
    val actionLabel = stringResource(R.string.projects)
    val colors = MaterialTheme.colorScheme
    val row: @Composable () -> Unit = {
        Row(
            Modifier.testTag("project-picker").heightIn(min = Dimens.touchTarget)
                .clickable(enabled = enabled, role = Role.Button, onClickLabel = actionLabel) {
                    view.signalHaptic()
                    onClick()
                }.padding(horizontal = Dimens.spaceM, vertical = Dimens.spaceXs),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (ready) Icon(Icons.Outlined.Place, null, Modifier.size(Dimens.selectionIcon), colors.tertiary)
            Text(
                label,
                Modifier.weight(1f, fill = false),
                color = if (enabled) colors.onSurface else colors.onSurfaceVariant,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (ready) Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(Dimens.selectionIcon), colors.onSurfaceVariant)
        }
    }
    // Embedded drops its own glass; the surrounding capsule already provides it.
    if (embedded) row() else GlassPanel(shape = GlassActionShape, overContent = overContent) { row() }
}
