package dev.sudopy.signalmap.export

import android.content.Context
import dev.sudopy.signalmap.map.METERS_PER_DEGREE
import java.io.DataInputStream
import java.util.zip.GZIPInputStream
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot

private const val TILE_DEGREES = 0.002
private const val COORDINATE_SCALE = 1_000_000.0

internal data class StreetPoint(val latitude: Double, val longitude: Double) {
    fun distanceTo(other: StreetPoint): Double {
        val scale = longitudeScale((latitude + other.latitude) / 2)
        return hypot((latitude - other.latitude) * METERS_PER_DEGREE, (longitude - other.longitude) * scale)
    }
}

internal data class StreetSegment(val road: Long, val from: StreetPoint, val to: StreetPoint) {
    fun distanceTo(point: StreetPoint): Double {
        val scale = longitudeScale(point.latitude)
        val x = (from.longitude - point.longitude) * scale
        val y = (from.latitude - point.latitude) * METERS_PER_DEGREE
        val dx = (to.longitude - from.longitude) * scale
        val dy = (to.latitude - from.latitude) * METERS_PER_DEGREE
        val length = dx * dx + dy * dy
        val t = if (length == 0.0) 0.0 else (-(x * dx + y * dy) / length).coerceIn(0.0, 1.0)
        return hypot(x + dx * t, y + dy * t)
    }
}

private fun longitudeScale(latitude: Double) = (cos(Math.toRadians(latitude)) * METERS_PER_DEGREE).coerceAtLeast(1.0)

internal data class StreetWindow(val point: StreetPoint, val radiusMeters: Double) {
    fun tiles() = streetTiles(
        point.latitude - radiusMeters / METERS_PER_DEGREE,
        point.latitude + radiusMeters / METERS_PER_DEGREE,
        point.longitude - radiusMeters / longitudeScale(point.latitude),
        point.longitude + radiusMeters / longitudeScale(point.latitude),
    )
}

private fun streetTiles(south: Double, north: Double, west: Double, east: Double): Sequence<Long> = sequence {
    fun tile(coordinate: Double) = floor(coordinate / TILE_DEGREES).toInt()
    for (y in tile(south)..tile(north)) {
        for (x in tile(west)..tile(east)) yield((y.toLong() shl 32) or (x.toLong() and 0xffffffffL))
    }
}

internal data class SurveyRoadName(val label: String, val keys: Set<String> = setOf(streetNameKey(label)))

internal class SurveyRoadIndex(private val names: Map<Long, SurveyRoadName>, private val wanted: Set<Long>? = null) {
    private val tiles = mutableMapOf<Long, MutableList<StreetSegment>>()

    fun name(road: Long): SurveyRoadName? = names[road]

    fun add(segment: StreetSegment) {
        val a = segment.from
        val b = segment.to
        for (tile in streetTiles(minOf(a.latitude, b.latitude), maxOf(a.latitude, b.latitude), minOf(a.longitude, b.longitude), maxOf(a.longitude, b.longitude))) {
            if (wanted == null || tile in wanted) tiles.getOrPut(tile) { mutableListOf() }.add(segment)
        }
    }

    fun distances(window: StreetWindow): Map<Long, Double> {
        val distances = mutableMapOf<Long, Double>()
        for (tile in window.tiles()) {
            for (segment in tiles[tile].orEmpty()) {
                val distance = segment.distanceTo(window.point)
                if (distance <= window.radiusMeters && distance < (distances[segment.road] ?: Double.POSITIVE_INFINITY)) {
                    distances[segment.road] = distance
                }
            }
        }
        return distances
    }
}

/** Only tiles relevant to this export are retained. Unnamed centerlines are matching competitors. */
internal fun loadSurveyRoadIndex(context: Context, windows: List<StreetWindow>): SurveyRoadIndex {
    val wanted = windows.asSequence().flatMap { it.tiles() }.toSet()
    val locale = context.resources.configuration.locales[0].language
    val nameColumn = when (locale) {
        "he", "iw" -> 2
        "ar" -> 3
        else -> 1
    }
    return DataInputStream(GZIPInputStream(context.assets.open("osm/street-geometry.bin"), 64 * 1024).buffered(64 * 1024)).use { input ->
        check(input.readInt() == 0x53524732)
        fun readName(): String = ByteArray(input.readUnsignedShort()).also { input.readFully(it) }.toString(Charsets.UTF_8)
        val names = buildMap {
            repeat(input.readInt()) {
                val key = input.readLong()
                val labels = List(4) { readName() }
                put(key, SurveyRoadName(labels[nameColumn].ifBlank { labels[0] }, labels.filter { it.isNotBlank() }.map(::streetNameKey).toSet()))
            }
        }
        SurveyRoadIndex(names, wanted).apply {
            repeat(input.readInt()) {
                val road = input.readLong()
                val points = input.readInt()
                var latitude = 0
                var longitude = 0
                fun point(): StreetPoint {
                    latitude += input.readCoordinateDelta()
                    longitude += input.readCoordinateDelta()
                    return StreetPoint(latitude / COORDINATE_SCALE, longitude / COORDINATE_SCALE)
                }
                var from = point()
                repeat(points - 1) {
                    val to = point()
                    add(StreetSegment(road, from, to))
                    from = to
                }
            }
        }
    }
}

private fun DataInputStream.readCoordinateDelta(): Int {
    var encoded = 0
    for (shift in 0..28 step 7) {
        val byte = readUnsignedByte()
        encoded = encoded or ((byte and 127) shl shift)
        if (byte < 128) return (encoded ushr 1) xor -(encoded and 1)
    }
    error("Invalid street geometry coordinate")
}
