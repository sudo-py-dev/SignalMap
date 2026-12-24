package dev.sudopy.signalmap.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.settings.rememberLinkOpener
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.GlassAction
import dev.sudopy.signalmap.ui.GlassOutlinedAction
import dev.sudopy.signalmap.ui.GlassPanel

/** Tells about a newer version on the map screen, without stopping anyone from logging a check. */
@Composable
internal fun UpdateCard(updates: Updates) {
    val update = updates.offer ?: return
    val open = rememberLinkOpener()
    GlassPanel(Modifier.padding(horizontal = Dimens.spaceL).widthIn(max = Dimens.dialogMaxWidth).fillMaxWidth().testTag("update"), overContent = true) {
        Column(Modifier.padding(Dimens.spaceM), verticalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
            Column(Modifier.padding(horizontal = Dimens.spaceXs)) {
                Text(stringResource(R.string.update_ready, update.version), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.update_ready_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
                GlassOutlinedAction(updates::later, Modifier.weight(1f), height = Dimens.touchTarget) { Text(stringResource(R.string.update_later)) }
                GlassAction({ open(update.link) }, Modifier.weight(1f), height = Dimens.touchTarget) { Text(stringResource(R.string.update_download)) }
            }
        }
    }
}
