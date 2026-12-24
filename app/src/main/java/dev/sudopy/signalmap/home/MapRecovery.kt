package dev.sudopy.signalmap.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.GlassAction
import dev.sudopy.signalmap.ui.GlassOutlinedAction
import dev.sudopy.signalmap.ui.GlassPanel
import dev.sudopy.signalmap.ui.isLargeText
import dev.sudopy.signalmap.ui.signalHaptic

@Composable
internal fun MapLoadingNotice() {
    GlassPanel(overContent = true) {
        Row(
            Modifier.padding(Dimens.spaceM),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(Modifier.size(Dimens.inlineProgress), strokeWidth = Dimens.progressStroke)
            Text(stringResource(R.string.map_loading), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun MapRecovery(onRetry: () -> Unit, onHistory: () -> Unit) {
    GlassPanel(Modifier.fillMaxWidth(), overContent = true) {
        Column(
            Modifier.padding(Dimens.spaceL),
            verticalArrangement = Arrangement.spacedBy(Dimens.spaceS),
        ) {
            Row(
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.CloudOff, contentDescription = null)
                Text(stringResource(R.string.map_unavailable), style = MaterialTheme.typography.titleMedium)
            }
            Text(
                stringResource(R.string.map_not_loaded),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            // The same main/secondary button pair used in the dialogs.
            if (isLargeText()) {
                // No room for both. Saved checks also open from the top bar.
                RetryButton(Modifier.fillMaxWidth(), onRetry)
            } else {
                Row(Modifier.fillMaxWidth().padding(top = Dimens.spaceXs), horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
                    HistoryButton(Modifier.weight(1f), onHistory)
                    RetryButton(Modifier.weight(1f), onRetry)
                }
            }
        }
    }
}

@Composable
private fun HistoryButton(modifier: Modifier, onHistory: () -> Unit) {
    val view = LocalView.current
    GlassOutlinedAction(
        onClick = {
            view.signalHaptic()
            onHistory()
        },
        modifier = modifier,
        height = Dimens.touchTarget,
    ) { Text(stringResource(R.string.saved_checks), textAlign = TextAlign.Center) }
}

@Composable
private fun RetryButton(modifier: Modifier, onRetry: () -> Unit) {
    val view = LocalView.current
    GlassAction(
        onClick = {
            view.signalHaptic()
            onRetry()
        },
        modifier = modifier,
        height = Dimens.touchTarget,
    ) { Text(stringResource(R.string.map_retry), textAlign = TextAlign.Center) }
}
