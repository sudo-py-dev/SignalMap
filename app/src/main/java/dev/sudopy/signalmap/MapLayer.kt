package dev.sudopy.signalmap

/** Stable preference IDs shared by Settings, the live map and PNG export. */
internal enum class MapLayer(val id: String) {
    STREET("street"),
    DARK("dark"),
    SURVEY("survey"),
    ;

    val styleAsset: String get() = "osm/$id.json"

    companion object {
        fun fromId(value: String?): MapLayer = entries.firstOrNull { it.id == value } ?: STREET
    }
}
