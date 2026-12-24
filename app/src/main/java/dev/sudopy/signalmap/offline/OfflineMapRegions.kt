package dev.sudopy.signalmap.offline

import androidx.annotation.StringRes
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.location.usableCameraFix
import java.io.File
import java.net.URI
import kotlin.math.cos
import kotlin.math.pow

internal data class OfflineRegionBounds(val west: Double, val south: Double, val east: Double, val north: Double) {
    fun includes(latitude: Double, longitude: Double): Boolean = latitude in south..north && longitude in west..east
}

internal data class MapRegion(
    @StringRes val label: Int,
    val bounds: OfflineRegionBounds,
    val centerLatitude: Double,
    val centerLongitude: Double,
    val download: MapPackDownload,
) {
    val id get() = download.pack.id
    fun installedFile(directory: File): File? = File(directory, "$id.pmtiles")
        .takeIf { it.isFile && it.length() == download.pack.sizeBytes }
}

internal val PublishedMapRegions = listOf(
    MapRegion(
        R.string.osm_region_north,
        OfflineRegionBounds(34.77, 32.36, 35.96, 33.34),
        32.79,
        35.47,
        MapPackDownload(
            OfflineMapPack("israel-north", 35_848_758L, "29b5f30b58bd033297640add858a1ddffa29487e3a5a18ea88179182d55600e9"),
            URI.create("https://github.com/sudo-py-dev/SignalMap/releases/download/map-data-israel-north-20261212/israel-north-20261212.pmtiles"),
        ),
    ),
    MapRegion(
        R.string.osm_region_coast,
        OfflineRegionBounds(34.1, 31.65, 35.0, 32.55),
        32.08,
        34.78,
        MapPackDownload(
            OfflineMapPack("israel-coast", 32_086_662L, "ec78799346ba95f61086ff6facccc07e506727259e39e8972192823b7643fb13"),
            URI.create("https://github.com/sudo-py-dev/SignalMap/releases/download/map-data-israel-regions-20261212/israel-coast-20261212.pmtiles"),
        ),
    ),
    MapRegion(
        R.string.osm_region_valleys,
        OfflineRegionBounds(34.92, 31.65, 35.96, 32.55),
        32.22,
        35.28,
        MapPackDownload(
            OfflineMapPack("israel-valleys", 37_060_019L, "5023ac95333104981a69f19fae79e0b5a6f5e581bfd46b9afb3f07e7f6db7595"),
            URI.create("https://github.com/sudo-py-dev/SignalMap/releases/download/map-data-israel-regions-20261212/israel-valleys-20261212.pmtiles"),
        ),
    ),
    MapRegion(
        R.string.osm_region_jerusalem,
        OfflineRegionBounds(34.1, 31.27, 35.96, 31.82),
        31.77,
        35.21,
        MapPackDownload(
            OfflineMapPack("israel-jerusalem", 35_783_898L, "39cfeba086b54cc968df187db0f27929e8e4b54f5b6d818fa6998343d3aab204"),
            URI.create("https://github.com/sudo-py-dev/SignalMap/releases/download/map-data-israel-regions-20261212/israel-jerusalem-20261212.pmtiles"),
        ),
    ),
    MapRegion(
        R.string.osm_region_negev,
        OfflineRegionBounds(34.1, 29.92, 35.96, 31.5),
        30.61,
        34.8,
        MapPackDownload(
            OfflineMapPack("israel-negev", 20_584_310L, "be9be5e3b4a62ae07a8e08afd669239eff65c8cea06f5a939df73b0403515624"),
            URI.create("https://github.com/sudo-py-dev/SignalMap/releases/download/map-data-israel-regions-20261212/israel-negev-20261212.pmtiles"),
        ),
    ),
    MapRegion(
        R.string.osm_region_eilat,
        OfflineRegionBounds(34.45, 29.4, 35.96, 30.12),
        29.56,
        34.95,
        MapPackDownload(
            OfflineMapPack("israel-eilat", 1_708_765L, "7e51e05a122ffc9114da037b84d4ca8c78b8372bdf7daeccd8f7328b29463a63"),
            URI.create("https://github.com/sudo-py-dev/SignalMap/releases/download/map-data-israel-regions-20261212/israel-eilat-20261212.pmtiles"),
        ),
    ),
)

internal fun mapRegionFor(archive: File?): MapRegion? = PublishedMapRegions.find { "${it.id}.pmtiles" == archive?.name }

internal fun restoreOfflineRegion(directory: File, selectedRegion: String?): File? = PublishedMapRegions.find { it.id == selectedRegion }?.installedFile(directory)
    ?: PublishedMapRegions.mapNotNull { it.installedFile(directory) }
        .maxWithOrNull(compareBy<File> { it.lastModified() }.thenBy { it.name })

/** Keep a covering active pack. Otherwise prefer the closest regional center, with a stable tie break. */
internal fun suggestedOfflineRegion(fix: GpsFix?, active: MapRegion?, nowMs: Long): MapRegion? {
    if (fix == null || !usableCameraFix(fix, nowMs)) return null
    if (active?.bounds?.includes(fix.latitude, fix.longitude) == true) return null
    val longitudeScale = cos(Math.toRadians(fix.latitude))
    return PublishedMapRegions.asSequence().filter { it.bounds.includes(fix.latitude, fix.longitude) }
        .minWithOrNull(
            compareBy<MapRegion> {
                (it.centerLatitude - fix.latitude).pow(2) + ((it.centerLongitude - fix.longitude) * longitudeScale).pow(2)
            }.thenBy { it.id },
        )
}
