package dev.sudopy.signalmap

/** Stable preference IDs shared by Settings, the live map and PNG export. */
internal enum class MapLayer(val id: String, val label: Int) {
    STREET("street", R.string.osm_layer_street),
    DARK("dark", R.string.osm_layer_dark),
    SURVEY("survey", R.string.osm_layer_survey),
    ;

    val styleAsset: String get() = "osm/$id.json"

    companion object {
        fun fromId(value: String?): MapLayer = entries.firstOrNull { it.id == value } ?: STREET
    }
}
