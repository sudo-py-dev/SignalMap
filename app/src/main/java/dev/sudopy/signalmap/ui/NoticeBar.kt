package dev.sudopy.signalmap.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay

private const val SHORT_NOTICE_MS = 4_000L
private const val NOTICE_WITH_ACTION_MS = 8_000L

/** One message with at most one action. It leaves by itself, later for people who asked their phone for more time. */
@Composable
internal fun NoticeBar(text: String, lasting: Boolean, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}, onTimeout: () -> Unit) {
    val latestTimeout by rememberUpdatedState(onTimeout)
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(text, lasting, action) {
        if (lasting) return@LaunchedEffect
        val time = if (action == null) SHORT_NOTICE_MS else NOTICE_WITH_ACTION_MS
        delay(accessibility?.calculateRecommendedTimeoutMillis(time, containsText = true, containsControls = action != null) ?: time)
        latestTimeout()
    }
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier.widthIn(max = Dimens.dialogMaxWidth).testTag("notice"),
        shape = GlassControlShape,
        color = colors.inverseSurface,
        contentColor = colors.inverseOnSurface,
        shadowElevation = Dimens.elevationHigh,
    ) {
        Row(
            Modifier.heightIn(min = Dimens.touchTarget).padding(start = Dimens.spaceL, end = if (action == null) Dimens.spaceL else Dimens.spaceXs),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text,
                Modifier.weight(1f).padding(vertical = Dimens.spaceS).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
            )
            if (action != null) TextButton(onAction, Modifier.heightIn(min = Dimens.touchTarget).testTag("notice-action")) { Text(action, color = colors.inversePrimary) }
        }
    }
}
