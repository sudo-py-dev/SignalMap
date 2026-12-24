package dev.sudopy.signalmap.map

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.GlassActionShape
import dev.sudopy.signalmap.ui.GlassPanel

@Composable
internal fun LiveMapAttribution(modifier: Modifier = Modifier) {
    val uri = LocalUriHandler.current
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.sizeIn(minWidth = Dimens.touchTarget, minHeight = Dimens.touchTarget).testTag("live-map-attribution")
            .clickable(role = Role.Button) { uri.openUri(OSM_COPYRIGHT_URL) },
        contentAlignment = Alignment.CenterStart,
    ) {
        // The same frosted glass and rim as the other map controls, so the credit reads on every map layer.
        GlassPanel(shape = GlassActionShape, overContent = true) {
            Text(
                OSM_LIVE_CREDIT,
                Modifier.padding(horizontal = Dimens.spaceS, vertical = Dimens.spaceXs),
                color = colors.onSurface,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}
