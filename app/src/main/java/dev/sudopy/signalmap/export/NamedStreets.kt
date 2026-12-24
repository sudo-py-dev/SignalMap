package dev.sudopy.signalmap.export

import android.content.Context
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.map.METERS_PER_DEGREE
import java.io.DataInputStream
import java.io.IOException
import java.util.zip.GZIPInputStream
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot

private const val TILE_DEGREES = 0.002
private const val COORDINATE_SCALE = 100_000.0

internal data class StreetPoint(val latitude: Double, val longitude: Double) {
    fun distanceTo(other: StreetPoint): Double {
        val scale = longitudeScale((latitude + other.latitude) / 2)
        return hypot((latitude - other.latitude) * METERS_PER_DEGREE, (longitude - other.longitude) * scale)
    }
}

internal fun GpsFix.streetPoint(): StreetPoint? = StreetPoint(latitude, longitude).takeIf { latitude in -90.0..90.0 && longitude in -180.0..180.0 }

internal data class StreetSegment(val street: Int, val from: StreetPoint, val to: StreetPoint) {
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

/** The streets that have a name, by street number. */
internal class NamedStreets(private val names: List<String>, private val wanted: Set<Long>? = null) {
    private val tiles = mutableMapOf<Long, MutableList<StreetSegment>>()

    fun add(segment: StreetSegment) {
        val a = segment.from
        val b = segment.to
        for (tile in streetTiles(minOf(a.latitude, b.latitude), maxOf(a.latitude, b.latitude), minOf(a.longitude, b.longitude), maxOf(a.longitude, b.longitude))) {
            if (wanted == null || tile in wanted) tiles.getOrPut(tile) { mutableListOf() }.add(segment)
        }
    }

    fun nearest(window: StreetWindow): String? = window.tiles().flatMap { tiles[it].orEmpty() }
        .map { names[it.street] to it.distanceTo(window.point) }
        .filter { (name, distance) -> name.isNotBlank() && distance <= window.radiusMeters }
        .minWithOrNull(compareBy<Pair<String, Double>> { it.second }.thenBy { it.first })?.first
}

/** Keeps only the streets inside [windows]. map-data/make-named-streets.py writes the file. */
internal fun loadNamedStreets(context: Context, windows: List<StreetWindow>): NamedStreets {
    val nameColumn = when (context.resources.configuration.locales[0].language) {
        "he", "iw" -> 2
        "ar" -> 3
        else -> 1
    }
    return DataInputStream(GZIPInputStream(context.assets.open("osm/named-streets.bin"), 64 * 1024).buffered(64 * 1024)).use { input ->
        check(input.readInt() == 0x53524733)
        val names = List(input.readNumber()) {
            val labels = List(4) { ByteArray(input.readNumber()).also(input::readFully).toString(Charsets.UTF_8) }
            labels[nameColumn].ifBlank { labels[0] }
        }
        val wanted = windows.asSequence().flatMap { it.tiles() }.toSet()
        NamedStreets(names, wanted).apply {
            var latitude = 0
            var longitude = 0
            fun point(): StreetPoint {
                latitude += input.readDistance()
                longitude += input.readDistance()
                return StreetPoint(latitude / COORDINATE_SCALE, longitude / COORDINATE_SCALE)
            }
            repeat(input.readNumber()) {
                val street = input.readNumber()
                val points = input.readNumber()
                var from = point()
                repeat(points - 1) {
                    val to = point()
                    add(StreetSegment(street, from, to))
                    from = to
                }
            }
        }
    }
}

private fun DataInputStream.readNumber(): Int {
    var number = 0
    for (shift in 0..28 step 7) {
        val byte = readUnsignedByte()
        number = number or ((byte and 127) shl shift)
        if (byte < 128) return number
    }
    throw IOException("Invalid number in the street file")
}

private fun DataInputStream.readDistance(): Int = readNumber().let { (it ushr 1) xor -(it and 1) }
