package dev.sudopy.signalmap.map

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import org.json.JSONObject
import java.io.File

internal const val OSM_COPYRIGHT_URL = "https://www.openstreetmap.org/copyright"

internal const val OSM_LIVE_CREDIT = "© OpenStreetMap"

// A saved image can't link, so OSM's attribution guidelines want the copyright address printed on it.
internal const val OSM_PNG_CREDIT = "$OSM_LIVE_CREDIT · openstreetmap.org/copyright"

internal fun offlineStyle(context: Context, layer: MapLayer, file: File?): String {
    val style = JSONObject(context.assets.open(layer.styleAsset).bufferedReader().use { it.readText() })
    if (file == null) {
        val background = style.getJSONArray("layers").getJSONObject(0)
        val water = style.getJSONArray("layers").getJSONObject(2).getJSONObject("paint").getString("fill-color")
        val land = background.getJSONObject("paint").getString("background-color")
        background.getJSONObject("paint").put("background-color", water)
        style.put("sources", JSONObject().put("world", JSONObject().put("type", "geojson").put("data", "asset://osm/world-overview.geojson")))
        style.put(
            "layers",
            org.json.JSONArray().put(background).put(
                JSONObject().put("id", "world-land").put("type", "fill").put("source", "world")
                    .put("paint", JSONObject().put("fill-color", land)),
            ),
        )
        return style.toString()
    }
    style.getJSONObject("sources").getJSONObject("osm").put("url", "pmtiles://${file.toURI().toASCIIString().replaceFirst("file:/", "file:///")}")
    return style.toString()
}
