package dev.sudopy.signalmap.check

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.measurementLabels
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.GlassOutlinedAction
import dev.sudopy.signalmap.ui.GlassSheet
import dev.sudopy.signalmap.ui.GlassSheetTitle
import dev.sudopy.signalmap.ui.ResultBadge
import dev.sudopy.signalmap.ui.style
import java.text.DateFormat

/** Everything about one saved check. Deleting needs no question, because it can be undone. */
@Composable
internal fun CheckDetailsSheet(check: Check, canDelete: Boolean, onDelete: () -> Unit, onDismiss: () -> Unit) {
    GlassSheet(onDismiss = onDismiss, expandOnOpen = true, respectHorizontalInsets = true) {
        GlassSheetTitle(stringResource(check.result.label), onClose = onDismiss, leading = { ResultBadge(check.result.style) })
        Column(
            Modifier.fillMaxWidth().testTag("check-details").verticalScroll(rememberScrollState())
                .padding(start = Dimens.spaceXl, end = Dimens.spaceXl, top = Dimens.spaceS, bottom = Dimens.spaceXl),
            verticalArrangement = Arrangement.spacedBy(Dimens.spaceL),
        ) {
            Fact(Icons.Outlined.Schedule, listOf(check.dateText(DateFormat.LONG)))
            Fact(Icons.Outlined.Place, listOf(check.placeText()))
            check.measurementLabels(LocalContext.current).takeIf { it.isNotEmpty() }?.let { Fact(Icons.Outlined.Radio, it) }
            GlassOutlinedAction(onClick = onDelete, enabled = canDelete, modifier = Modifier.fillMaxWidth().testTag("delete-check")) {
                val color = MaterialTheme.colorScheme.error
                Icon(Icons.Outlined.DeleteOutline, null, tint = color)
                Spacer(Modifier.width(Dimens.spaceS))
                Text(stringResource(R.string.remove_check), color = color)
            }
        }
    }
}

@Composable
private fun Fact(icon: androidx.compose.ui.graphics.vector.ImageVector, lines: List<String>) = Row(
    Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    horizontalArrangement = Arrangement.spacedBy(Dimens.spaceL),
    verticalAlignment = Alignment.CenterVertically,
) {
    Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Column { lines.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) } }
}
