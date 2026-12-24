package dev.sudopy.signalmap.export

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.Gradient
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.GlassAction
import dev.sudopy.signalmap.ui.GlassPanel
import dev.sudopy.signalmap.ui.GlassToggleRow
import dev.sudopy.signalmap.ui.topScrollFade

/** What the map image shows. [streetMap] is null when there is no offline map to draw. */
@Composable
internal fun ImageLayerOptions(
    layers: ImageLayers,
    onLayers: (ImageLayers) -> Unit,
    streetMap: Boolean?,
    onStreetMap: (Boolean) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        val scroll = rememberScrollState()
        Column(
            Modifier.weight(1f).fillMaxWidth().topScrollFade { scroll.value }.verticalScroll(scroll).padding(Dimens.spaceL),
            verticalArrangement = Arrangement.spacedBy(Dimens.spaceS),
        ) {
            LayerSection(stringResource(R.string.image_section_signal)) {
                GlassToggleRow(Icons.Outlined.Circle, stringResource(R.string.image_dots), layers.dots) { onLayers(layers.copy(dots = it)) }
                GlassToggleRow(Icons.Outlined.Gradient, stringResource(R.string.image_coverage), layers.coverage, hint = stringResource(R.string.image_coverage_hint)) {
                    onLayers(layers.copy(coverage = it))
                }
                GlassToggleRow(Icons.Outlined.Route, stringResource(R.string.image_route), layers.route, hint = stringResource(R.string.image_route_hint)) {
                    onLayers(layers.copy(route = it))
                }
                GlassToggleRow(Icons.Outlined.TrackChanges, stringResource(R.string.image_weak_areas), layers.weakAreas, hint = stringResource(R.string.image_weak_areas_hint)) {
                    onLayers(layers.copy(weakAreas = it))
                }
            }
            LayerSection(stringResource(R.string.image_section_checks)) {
                Result.entries.forEach { result ->
                    GlassToggleRow(null, stringResource(result.label), result in layers.statuses) { enabled ->
                        onLayers(layers.copy(statuses = if (enabled) layers.statuses + result else layers.statuses - result))
                    }
                }
            }
            LayerSection(stringResource(R.string.image_section_details)) {
                if (streetMap != null) GlassToggleRow(null, stringResource(R.string.osm_export_layer), streetMap, onChange = onStreetMap)
                GlassToggleRow(null, stringResource(R.string.image_grid), layers.grid) { onLayers(layers.copy(grid = it)) }
                GlassToggleRow(null, stringResource(R.string.image_rssi), layers.rssi) { onLayers(layers.copy(rssi = it)) }
                GlassToggleRow(null, stringResource(R.string.image_coordinate_layer), layers.coordinates) { onLayers(layers.copy(coordinates = it)) }
                GlassToggleRow(null, stringResource(R.string.image_nearby_streets), layers.nearbyStreets, hint = stringResource(R.string.image_street_hint)) {
                    onLayers(layers.copy(nearbyStreets = it))
                }
                if (layers.nearbyStreets) {
                    GlassToggleRow(null, stringResource(R.string.image_street_distances), layers.streetDistances) { onLayers(layers.copy(streetDistances = it)) }
                }
            }
        }
        GlassAction(
            onClick = onDone,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceM),
        ) { Text(stringResource(R.string.image_show)) }
    }
}

@Composable
private fun LayerSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(
        title,
        Modifier.padding(start = Dimens.spaceL, end = Dimens.spaceL, top = Dimens.spaceS),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelLarge,
    )
    GlassPanel(Modifier.fillMaxWidth()) { Column(content = content) }
}
