package dev.sudopy.signalmap.map

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextDirection
import dev.sudopy.signalmap.ui.Dimens

/** The map credit. It looks like a name printed on the map, in the colors of the map and not of the app. */
@Composable
internal fun LiveMapAttribution(layer: MapLayer, modifier: Modifier = Modifier) {
    val uri = LocalUriHandler.current
    val dark = layer == MapLayer.DARK
    val style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Ltr)
    val outline = with(LocalDensity.current) { Stroke(MapLabelStyle.creditHalo.toPx(), join = StrokeJoin.Round) }
    Box(
        // No ripple: a tap still opens the copyright page, but nothing here looks like a button.
        modifier.sizeIn(minWidth = Dimens.touchTarget, minHeight = Dimens.touchTarget).testTag("live-map-attribution")
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button) { uri.openUri(OSM_COPYRIGHT_URL) }
            .padding(bottom = Dimens.spaceS),
        contentAlignment = Alignment.BottomStart,
    ) {
        Text(
            OSM_LIVE_CREDIT,
            Modifier.clearAndSetSemantics {},
            color = if (dark) MapLabelStyle.haloDark else MapLabelStyle.haloLight,
            style = style.copy(drawStyle = outline),
        )
        Text(OSM_LIVE_CREDIT, color = if (dark) MapLabelStyle.inkDark else MapLabelStyle.inkLight, style = style)
    }
}
