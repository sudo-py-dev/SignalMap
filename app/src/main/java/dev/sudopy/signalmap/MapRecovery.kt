package dev.sudopy.signalmap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import dev.sudopy.signalmap.SignalMapDimensions as Dimens

@Composable
internal fun MapStatusNotice(
    message: String,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
) {
    GlassPanel(modifier, shape = GlassControlShape, overContent = true) {
        Row(
            Modifier.padding(Dimens.spaceM),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading?.invoke()
            Text(
                message,
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
internal fun MapLoadingNotice() {
    MapStatusNotice(stringResource(R.string.map_loading)) {
        CircularProgressIndicator(Modifier.size(Dimens.inlineProgress), strokeWidth = Dimens.progressStroke)
    }
}

@Composable
internal fun MapSaveNotice(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(state, modifier.testTag("map-save-notice")) { MapStatusNotice(it.visuals.message) }
}

@Composable
internal fun MapRecovery(onRetry: () -> Unit, onHistory: () -> Unit) {
    val view = LocalView.current
    GlassPanel(Modifier.fillMaxWidth(), shape = GlassControlShape, overContent = true) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(Dimens.spaceM),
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
            GlassTextAction(onClick = {
                view.signalHaptic()
                onRetry()
            }) {
                Text(stringResource(R.string.map_retry))
            }
            GlassTextAction(onClick = {
                view.signalHaptic()
                onHistory()
            }) {
                Text(stringResource(R.string.saved_checks))
            }
        }
    }
}
