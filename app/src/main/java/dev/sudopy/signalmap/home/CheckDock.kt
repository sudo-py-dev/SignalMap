package dev.sudopy.signalmap.home

import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.PinDrop
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.check.RadioDraft
import dev.sudopy.signalmap.check.oneLine
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.data.labels
import dev.sudopy.signalmap.map.SignalMapMarker
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.GlassActionShape
import dev.sudopy.signalmap.ui.GlassIconButton
import dev.sudopy.signalmap.ui.GlassPanel
import dev.sudopy.signalmap.ui.GlassTextAction
import dev.sudopy.signalmap.ui.ResultBadge
import dev.sudopy.signalmap.ui.SignalMapAlpha
import dev.sudopy.signalmap.ui.SolidAction
import dev.sudopy.signalmap.ui.isLargeText
import dev.sudopy.signalmap.ui.signalHaptic
import dev.sudopy.signalmap.ui.style

private const val DOUBLE_TAP_MS = 600L

/** The main action of the app: one tap on a result saves a check. */
@Composable
internal fun CheckDock(count: Int, draft: RadioDraft, enabled: Boolean, onDetails: () -> Unit, onResult: (Result) -> Unit) {
    GlassPanel(Modifier.padding(horizontal = Dimens.spaceL).widthIn(max = Dimens.contentMaxWidth).testTag("log-check"), overContent = true) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(Dimens.spaceM)) {
            val largeText = isLargeText()
            if (maxWidth >= Dimens.wideDock && !largeText) {
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spaceM), verticalAlignment = Alignment.CenterVertically) {
                    DockTitle(count, draft, Modifier.weight(1f))
                    Row(Modifier.weight(2f)) { Results(Result.entries, enabled, onResult) }
                    DetailsButton(draft, enabled, showText = false, onDetails)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DockTitle(count, draft, Modifier.weight(1f))
                        DetailsButton(draft, enabled, showText = !largeText, onDetails)
                    }
                    Result.entries.chunked(if (largeText) 2 else Result.entries.size).forEach { row ->
                        Row { Results(row, enabled, onResult) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DockTitle(count: Int, draft: RadioDraft, modifier: Modifier) {
    val details = draft.readings.labels(LocalContext.current)
    Column(modifier.padding(start = Dimens.spaceXs)) {
        Text(stringResource(R.string.log_check), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        Text(
            when {
                details.isNotEmpty() -> details.oneLine()
                count > 0 -> pluralStringResource(R.plurals.survey_checks, count, count)
                else -> stringResource(R.string.map_home_hint)
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun DetailsButton(draft: RadioDraft, enabled: Boolean, showText: Boolean, onDetails: () -> Unit) {
    val label = stringResource(if (draft.isBlank) R.string.radio_details else R.string.radio_details_edit)
    val tint = if (draft.isWrong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    if (showText) {
        GlassTextAction(onClick = onDetails, enabled = enabled, modifier = Modifier.testTag("radio-details")) {
            Icon(Icons.Outlined.EditNote, null, tint = tint)
            Spacer(Modifier.width(Dimens.spaceS))
            Text(label)
        }
    } else {
        GlassIconButton(onClick = onDetails, enabled = enabled, modifier = Modifier.testTag("radio-details")) { Icon(Icons.Outlined.EditNote, label, tint = tint) }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Results(results: List<Result>, enabled: Boolean, onResult: (Result) -> Unit) {
    val view = LocalView.current
    var lastTap by remember { mutableLongStateOf(0L) }
    results.forEach { result ->
        Column(
            Modifier.weight(1f).clip(MaterialTheme.shapes.small).alpha(if (enabled) 1f else SignalMapAlpha.disabledContent).testTag("log-${result.name}")
                .clickable(enabled = enabled, role = Role.Button, onClickLabel = stringResource(R.string.log_check)) {
                    val now = SystemClock.uptimeMillis()
                    // A shaky double tap must not save the same check twice.
                    if (lastTap == 0L || now - lastTap > DOUBLE_TAP_MS) {
                        lastTap = now
                        view.signalHaptic()
                        onResult(result)
                    }
                }.heightIn(min = Dimens.resultButton).padding(vertical = Dimens.spaceXs),
            verticalArrangement = Arrangement.spacedBy(Dimens.spaceXs),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ResultBadge(result.style, Dimens.touchTarget)
            Text(stringResource(result.label), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
        }
    }
}

/** The spot the next check goes to, instead of the GPS position. */
@Composable
internal fun SelectedSpot(onClear: () -> Unit) {
    GlassPanel(Modifier.padding(horizontal = Dimens.spaceL).widthIn(max = Dimens.contentMaxWidth).fillMaxWidth(), GlassActionShape, overContent = true) {
        Row(
            Modifier.testTag("picked-point").heightIn(min = Dimens.touchTarget).padding(start = Dimens.spaceL, end = Dimens.spaceXs),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.PinDrop, null, tint = SignalMapMarker.picked)
            Text(
                stringResource(R.string.map_point_picked),
                Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleSmall,
            )
            GlassIconButton(onClick = onClear, framed = false) { Icon(Icons.Outlined.Close, stringResource(R.string.map_use_my_location)) }
        }
    }
}

@Composable
internal fun StartSurveyButton(enabled: Boolean, onStart: () -> Unit) {
    val view = LocalView.current
    SolidAction(
        onClick = {
            view.signalHaptic()
            onStart()
        },
        enabled = enabled,
        modifier = Modifier.padding(horizontal = Dimens.spaceL).widthIn(max = Dimens.contentMaxWidth).fillMaxWidth().testTag("start-survey"),
    ) {
        Icon(Icons.Outlined.PlayArrow, null)
        Spacer(Modifier.width(Dimens.spaceS))
        Text(stringResource(R.string.survey_start), style = MaterialTheme.typography.titleMedium)
    }
}
