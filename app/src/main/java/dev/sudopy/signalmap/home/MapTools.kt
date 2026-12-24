package dev.sudopy.signalmap.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LocationSearching
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.GlassActionShape
import dev.sudopy.signalmap.ui.GlassChoiceItem
import dev.sudopy.signalmap.ui.GlassDivider
import dev.sudopy.signalmap.ui.GlassIconButton
import dev.sudopy.signalmap.ui.GlassMenu
import dev.sudopy.signalmap.ui.GlassMenuItem
import dev.sudopy.signalmap.ui.GlassPanel
import dev.sudopy.signalmap.ui.GlassToggleItem
import dev.sudopy.signalmap.ui.GlassVerticalDivider

/** The map tools share one slim capsule. On a low screen it lies [sideways]. */
@Composable
internal fun MapTools(
    layer: MapLayer,
    drivingView: Boolean,
    following: Boolean,
    sideways: Boolean,
    modifier: Modifier,
    onSearch: () -> Unit,
    onLayer: (MapLayer) -> Unit,
    onDrivingView: (Boolean) -> Unit,
    onResetNorth: () -> Unit,
    onFollow: () -> Unit,
    onUnfollow: () -> Unit,
) {
    val search: @Composable () -> Unit = {
        GlassIconButton(onClick = onSearch, framed = false) { Icon(Icons.Outlined.Search, stringResource(R.string.search_map)) }
    }
    val layers: @Composable () -> Unit = { LayersButton(layer, drivingView, onLayer, onDrivingView, onResetNorth) }
    val recenter: @Composable () -> Unit = { RecenterMapButton(following, onFollow, onUnfollow, framed = false) }
    val rail = modifier.testTag("map-tools-rail")
    if (sideways) {
        GlassPanel(rail.padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceXs), GlassActionShape, overContent = true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                search()
                GlassVerticalDivider()
                layers()
                GlassVerticalDivider()
                recenter()
            }
        }
    } else {
        // The width is fixed, so the dividers fill the rail and not the whole map.
        GlassPanel(rail.padding(end = Dimens.spaceL).width(Dimens.touchTarget), GlassActionShape, overContent = true) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                search()
                GlassDivider(Modifier.padding(horizontal = Dimens.spaceS))
                layers()
                GlassDivider(Modifier.padding(horizontal = Dimens.spaceS))
                recenter()
            }
        }
    }
}

@Composable
private fun LayersButton(layer: MapLayer, drivingView: Boolean, onLayer: (MapLayer) -> Unit, onDrivingView: (Boolean) -> Unit, onResetNorth: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        GlassIconButton(onClick = { open = true }, framed = false) { Icon(Icons.Outlined.Layers, stringResource(R.string.osm_default_layer)) }
        GlassMenu(open, onDismiss = { open = false }) {
            GlassToggleItem(stringResource(R.string.map_driving_view), Icons.Outlined.DirectionsCar, drivingView) {
                open = false
                onDrivingView(it)
            }
            GlassMenuItem(stringResource(R.string.map_reset_north), Icons.Outlined.Explore) {
                open = false
                onResetNorth()
            }
            GlassDivider(Modifier.padding(horizontal = Dimens.spaceL))
            MapLayer.entries.forEach { choice ->
                GlassChoiceItem(stringResource(choice.label), layer == choice, leading = { Icon(choice.icon, null) }) {
                    open = false
                    onLayer(choice)
                }
            }
        }
    }
}

@Composable
internal fun RecenterMapButton(following: Boolean, onFollow: () -> Unit, onUnfollow: () -> Unit, framed: Boolean = true) {
    GlassIconButton(onClick = if (following) onUnfollow else onFollow, modifier = Modifier.testTag("follow-me"), overContent = true, framed = framed) {
        Icon(
            if (following) Icons.Outlined.MyLocation else Icons.Outlined.LocationSearching,
            stringResource(if (following) R.string.map_stop_following else R.string.map_recenter),
            tint = if (following) MaterialTheme.colorScheme.primary else LocalContentColor.current,
        )
    }
}
