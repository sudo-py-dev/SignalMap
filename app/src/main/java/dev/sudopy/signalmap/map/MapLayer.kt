package dev.sudopy.signalmap.map

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.ui.graphics.vector.ImageVector
import dev.sudopy.signalmap.R

/** Stable preference IDs shared by Settings, the live map and PNG export. */
internal enum class MapLayer(val id: String, val label: Int) {
    STREET("street", R.string.osm_layer_street),
    DARK("dark", R.string.osm_layer_dark),
    SURVEY("survey", R.string.osm_layer_survey),
    ;

    val styleAsset: String get() = "osm/$id.json"

    /** Menu icon, so map style choices line up with the other menu items. */
    val icon: ImageVector get() = when (this) {
        // The Map icon already means "back to the map" in the top bar, so the light style uses the sun.
        STREET -> Icons.Outlined.LightMode

        DARK -> Icons.Outlined.DarkMode

        SURVEY -> Icons.Outlined.Radar
    }

    companion object {
        fun fromId(value: String?): MapLayer = entries.firstOrNull { it.id == value } ?: STREET
    }
}
