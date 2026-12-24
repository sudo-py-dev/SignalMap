package dev.sudopy.signalmap.location

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.GlassAction
import dev.sudopy.signalmap.ui.GlassDialog
import dev.sudopy.signalmap.ui.GlassOutlinedAction
import dev.sudopy.signalmap.ui.signalHaptic

/** Says why the app wants location before the phone asks. [skipLabel] says what happens without it. */
@Composable
internal fun LocationDialog(systemOn: Boolean, skipLabel: Int, onAllow: () -> Unit, onSkip: () -> Unit, onDismiss: () -> Unit) {
    val view = LocalView.current
    GlassDialog(
        onDismiss = onDismiss,
        title = { Text(stringResource(if (systemOn) R.string.location_allow else R.string.turn_on_location)) },
        text = {
            Text(stringResource(if (systemOn) R.string.location_intro else R.string.location_system_off), Modifier.verticalScroll(rememberScrollState()))
        },
        confirmButton = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
                GlassAction(
                    onClick = {
                        view.signalHaptic()
                        onAllow()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(if (systemOn) R.string.location_allow else R.string.open_location_settings), textAlign = TextAlign.Center) }
                GlassOutlinedAction(
                    onClick = {
                        view.signalHaptic()
                        onSkip()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(skipLabel), textAlign = TextAlign.Center) }
            }
        },
    )
}
