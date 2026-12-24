package dev.sudopy.signalmap.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.GpsFix
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap

/** Place and street names drawn over the live map, clear of the checks. */
@Composable
internal fun LiveMapLabels(
    map: MapLibreMap,
    names: LiveMapNameIndex,
    layer: MapLayer,
    pinned: List<Check>,
    picked: GpsFix?,
    live: GpsFix?,
    cameraFrame: () -> Int,
) {
    val locations = remember(pinned, picked, live) { pinned.mapNotNull { it.fix } + listOfNotNull(picked, live) }
    val priorityLocations = remember(pinned) { pinned.filter { it.result.promotesLiveLabels() }.mapNotNull { it.fix } }
    Canvas(Modifier.fillMaxSize().testTag("live-map-labels")) {
        // Invalidate only this drawing pass while MapLibre animates.
        cameraFrame()
        val projection = map.projection
        val bounds = projection.visibleRegion.latLngBounds
        fun projectPins(fixes: List<GpsFix>) = fixes.filter {
            it.latitude in bounds.latitudeSouth..bounds.latitudeNorth && it.longitude in bounds.longitudeWest..bounds.longitudeEast
        }.map {
            projection.toScreenLocation(LatLng(it.latitude, it.longitude))
        }
        val pins = projectPins(locations)
        val priorityPins = projectPins(priorityLocations)
        drawIntoCanvas {
            it.nativeCanvas.drawMapNames(
                names,
                bounds,
                layer == MapLayer.DARK,
                density,
                pins,
                priorityPins,
                size.width,
                size.height,
                projection::toScreenLocation,
            )
        }
    }
}
