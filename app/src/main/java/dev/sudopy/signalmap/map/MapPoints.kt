package dev.sudopy.signalmap.map

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.ui.style
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.expressions.Expression.interpolate
import org.maplibre.android.style.expressions.Expression.linear
import org.maplibre.android.style.expressions.Expression.literal
import org.maplibre.android.style.expressions.Expression.stop
import org.maplibre.android.style.expressions.Expression.zoom
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.Property.ICON_ANCHOR_BOTTOM
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

/** One layer of dots for each result. */
internal fun Style.showChecks(checks: List<Check>) = Result.entries.forEach { result ->
    val id = "checks-${result.name.lowercase()}"
    setPointLayer(id, result.style.ink.toArgb(), zoomScaled(SignalMapMarker.dotRadius), checks.filter { it.result == result }.mapNotNull { it.fix })
}

/** The spot chosen by hand, shown as a pin so it never looks like the GPS dot. */
internal fun Style.showPickedPoint(context: Context, picked: GpsFix?) {
    val id = "picked-point"
    val data = FeatureCollection.fromFeatures(
        listOfNotNull(picked?.let { Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude)) }),
    )
    val source = getSourceAs<GeoJsonSource>(id)
    if (source != null) {
        source.setGeoJson(data)
    } else if (picked != null) {
        addImage(id, requireNotNull(ContextCompat.getDrawable(context, R.drawable.ic_selected_map_point)))
        addSource(GeoJsonSource(id, data))
        addLayer(SymbolLayer(id, id).withProperties(iconImage(id), iconAnchor(ICON_ANCHOR_BOTTOM), iconAllowOverlap(true)))
    }
}

/** A size that follows the map zoom: fixed before the first stop and after the last, linear between stops. */
private fun zoomScaled(stops: List<Pair<Float, Float>>): Expression = interpolate(linear(), zoom(), *stops.map { (zoom, size) -> stop(zoom, literal(size)) }.toTypedArray())

private fun Style.setPointLayer(id: String, color: Int, radius: Expression, locations: List<GpsFix>, outline: Expression = zoomScaled(SignalMapMarker.dotOutline)) {
    val data = FeatureCollection.fromFeatures(locations.map { fix -> Feature.fromGeometry(Point.fromLngLat(fix.longitude, fix.latitude)) })
    val existing = getSourceAs<GeoJsonSource>(id)
    if (existing != null) {
        existing.setGeoJson(data)
        return
    }
    addSource(GeoJsonSource(id, data))
    addLayer(CircleLayer(id, id).withProperties(circleColor(color), circleRadius(radius), circleStrokeColor(SignalMapMarker.rim.toArgb()), circleStrokeWidth(outline)))
}
