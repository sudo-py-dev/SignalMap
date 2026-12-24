package dev.sudopy.signalmap.update

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.settings.SettingsLine
import dev.sudopy.signalmap.settings.rememberLinkOpener
import dev.sudopy.signalmap.ui.GlassGroup
import dev.sudopy.signalmap.ui.GlassLinkRow
import dev.sudopy.signalmap.ui.GlassToggleRow
import kotlinx.coroutines.launch

@Composable
internal fun UpdateSettings(updates: Updates) {
    if (!updates.supported) return
    val scope = rememberCoroutineScope()
    val open = rememberLinkOpener()
    GlassGroup(R.string.update_title) {
        GlassToggleRow(Icons.Outlined.Notifications, stringResource(R.string.update_daily), updates.daily, stringResource(R.string.update_daily_hint), updates::tellMe)
        SettingsLine()
        val newer = updates.newer
        if (newer == null) {
            GlassLinkRow(Icons.Outlined.SystemUpdate, stringResource(R.string.update_check), updates.answer?.let { stringResource(it.label) }, trailingIcon = null) {
                scope.launch { updates.check() }
            }
        } else {
            GlassLinkRow(
                Icons.Outlined.SystemUpdate,
                stringResource(R.string.update_ready, newer.version),
                stringResource(R.string.update_download),
                trailingIcon = Icons.AutoMirrored.Outlined.OpenInNew,
            ) { open(newer.link) }
        }
    }
}
