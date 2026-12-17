package dev.sudopy.signalmap

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.zip.GZIPInputStream
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.floor
import kotlin.math.tan

internal data class HtmlPoint(val x: Double, val y: Double)

internal data class HtmlBounds(val left: Double, val top: Double, val right: Double, val bottom: Double) {
    val width get() = right - left
    val height get() = bottom - top
    fun contains(point: HtmlPoint) = point.x in left..right && point.y in top..bottom
}

internal fun htmlPoint(lat: Double, lon: Double) = HtmlPoint(
    (lon + 180) / 360,
    (1 - asinh(tan(Math.toRadians(lat.coerceIn(-85.05112878, 85.05112878)))) / PI) / 2,
)

internal class HtmlAreaTooLarge : IOException()

private const val MAX_BLOCK_BYTES = 4 * 1024 * 1024
private const val MAX_TILES = 64
private const val MAX_VERTICES = 180_000

// Reader for the two encodings in the installed, checksum-pinned SignalMap packs: PMTiles v3 and MVT line geometry.
internal fun readHtmlRoads(file: File, crop: HtmlBounds): List<List<HtmlPoint>> = RandomAccessFile(file, "r").use { archive ->
    require(archive.length() >= 127)
    val header = ByteArray(127).also(archive::readFully)
    require(isPmTilesV3(header) && header[99].toInt() == 1)
    val fields = java.nio.ByteBuffer.wrap(header).order(java.nio.ByteOrder.LITTLE_ENDIAN)
    val root = readDirectory(archive.block(fields.getLong(8), fields.getLong(16), header[97].toInt()))
    val leafStart = fields.getLong(40)
    val tileStart = fields.getLong(56)
    val zoom = header[101].toInt()
    require(zoom in 8..20)
    val count = 1 shl zoom
    val x1 = floor(crop.left * count).toInt().coerceIn(0, count - 1)
    val x2 = floor(crop.right * count).toInt().coerceIn(0, count - 1)
    val y1 = floor(crop.top * count).toInt().coerceIn(0, count - 1)
    val y2 = floor(crop.bottom * count).toInt().coerceIn(0, count - 1)
    if ((x2 - x1 + 1L) * (y2 - y1 + 1L) > MAX_TILES) throw HtmlAreaTooLarge()
    val leafCache = mutableMapOf<Long, List<HtmlTileEntry>>()
    val roads = mutableListOf<List<HtmlPoint>>()
    var vertices = 0
    for (y in y1..y2) {
        for (x in x1..x2) {
            val id = htmlTileId(zoom, x, y)
            var entry = root.entryFor(id) ?: continue
            if (entry.run == 0L) {
                val directory = leafCache.getOrPut(entry.offset) {
                    readDirectory(archive.block(leafStart + entry.offset, entry.length, header[97].toInt()))
                }
                entry = directory.entryFor(id) ?: continue
            }
            require(entry.run > 0)
            val tile = archive.block(tileStart + entry.offset, entry.length, header[98].toInt())
            val tileCrop = HtmlBounds(
                maxOf(crop.left, x.toDouble() / count),
                maxOf(crop.top, y.toDouble() / count),
                minOf(crop.right, (x + 1.0) / count),
                minOf(crop.bottom, (y + 1.0) / count),
            )
            readVectorRoads(tile) { path, extent ->
                vertices += path.size
                if (vertices > MAX_VERTICES) throw HtmlAreaTooLarge()
                val projected = path.map { (px, py) -> HtmlPoint((x + px / extent) / count, (y + py / extent) / count) }
                roads += clipHtmlRoad(projected, tileCrop)
            }
        }
    }
    roads
}

private fun RandomAccessFile.block(offset: Long, bytes: Long, compression: Int): ByteArray {
    require(offset >= 0 && bytes in 1..MAX_BLOCK_BYTES.toLong() && offset <= length() - bytes)
    val buffer = ByteArray(bytes.toInt())
    seek(offset)
    readFully(buffer)
    return when (compression) {
        1 -> buffer

        2 -> GZIPInputStream(ByteArrayInputStream(buffer)).use {
            val output = ByteArrayOutputStream()
            val chunk = ByteArray(8192)
            while (true) {
                val size = it.read(chunk)
                if (size < 0) break
                if (output.size() + size > MAX_BLOCK_BYTES) throw HtmlAreaTooLarge()
                output.write(chunk, 0, size)
            }
            output.toByteArray()
        }

        else -> throw IOException("Unsupported offline map compression")
    }
}

private data class HtmlTileEntry(val id: Long, val run: Long, val length: Long, val offset: Long)

private fun readDirectory(bytes: ByteArray): List<HtmlTileEntry> {
    val reader = HtmlWire(bytes)
    val count = reader.number().also { require(it in 0..100_000) }.toInt()
    var id = 0L
    val ids = LongArray(count) {
        id += reader.number()
        id
    }
    val runs = LongArray(count) { reader.number() }
    val lengths = LongArray(count) { reader.number() }
    var end = 0L
    return List(count) { index ->
        val offset = reader.number().let { if (it == 0L) end else it - 1 }
        end = offset + lengths[index]
        HtmlTileEntry(ids[index], runs[index], lengths[index], offset)
    }
}

private fun List<HtmlTileEntry>.entryFor(id: Long): HtmlTileEntry? {
    val index = binarySearchBy(id) { it.id }.let { if (it >= 0) it else -it - 2 }
    return getOrNull(index)?.takeIf { it.run == 0L || id - it.id < it.run }
}

internal fun htmlTileId(zoom: Int, tileX: Int, tileY: Int): Long {
    var x = tileX
    var y = tileY
    var distance = 0L
    var bit = (1 shl zoom) / 2
    while (bit > 0) {
        val right = if (x and bit == 0) 0 else 1
        val bottom = if (y and bit == 0) 0 else 1
        distance += bit.toLong() * bit * ((3 * right) xor bottom)
        if (bottom == 0) {
            if (right == 1) {
                x = bit - 1 - x
                y = bit - 1 - y
            }
            val oldX = x
            x = y
            y = oldX
        }
        bit /= 2
    }
    return ((1L shl (2 * zoom)) - 1) / 3 + distance
}

private class HtmlWire(private val bytes: ByteArray, private var position: Int = 0, private val end: Int = bytes.size) {
    fun available() = position < end

    fun number(): Long {
        var value = 0L
        for (shift in 0..63 step 7) {
            require(position < end)
            val next = bytes[position++].toInt() and 255
            value = value or ((next and 127).toLong() shl shift)
            if (next < 128) return value
        }
        throw IOException("Invalid offline map value")
    }

    fun message(): HtmlWire {
        val length = number()
        require(length in 0..(end - position).toLong())
        val start = position
        position += length.toInt()
        return HtmlWire(bytes, start, position)
    }

    fun text(): String = message().let { bytes.decodeToString(it.position, it.end) }

    fun skip(wire: Int) {
        when (wire) {
            0 -> number()
            1 -> position += 8
            2 -> message()
            5 -> position += 4
            else -> throw IOException("Invalid offline map field")
        }
        require(position <= end)
    }
}

private fun readVectorRoads(tile: ByteArray, road: (List<HtmlPoint>, Double) -> Unit) {
    val wire = HtmlWire(tile)
    while (wire.available()) {
        val tag = wire.number().toInt()
        if (tag != 26) {
            wire.skip(tag and 7)
            continue
        }
        val layer = wire.message()
        var name = ""
        var extent = 4096.0
        val features = mutableListOf<HtmlWire>()
        while (layer.available()) {
            when (val field = layer.number().toInt()) {
                10 -> name = layer.text()
                18 -> features += layer.message()
                40 -> extent = layer.number().toDouble()
                else -> layer.skip(field and 7)
            }
        }
        if (name != "roads") continue
        require(extent in 1.0..65536.0)
        for (feature in features) {
            var kind = 0L
            var geometry: HtmlWire? = null
            while (feature.available()) {
                when (val field = feature.number().toInt()) {
                    24 -> kind = feature.number()
                    34 -> geometry = feature.message()
                    else -> feature.skip(field and 7)
                }
            }
            if (kind == 2L && geometry != null) decodeLines(geometry, extent, road)
        }
    }
}

private fun decodeLines(wire: HtmlWire, extent: Double, road: (List<HtmlPoint>, Double) -> Unit) {
    var x = 0L
    var y = 0L
    var points = mutableListOf<HtmlPoint>()
    fun delta() = wire.number().let { (it ushr 1) xor -(it and 1) }
    while (wire.available()) {
        val command = wire.number()
        val count = command ushr 3
        require(count in 1..MAX_VERTICES.toLong() && (command and 7 == 1L || command and 7 == 2L))
        repeat(count.toInt()) {
            if (command and 7 == 1L) {
                if (points.size >= 2) road(points, extent)
                points = mutableListOf()
            }
            x += delta()
            y += delta()
            points += HtmlPoint(x.toDouble(), y.toDouble())
        }
    }
    if (points.size >= 2) road(points, extent)
}

internal fun clipHtmlRoad(points: List<HtmlPoint>, bounds: HtmlBounds): List<List<HtmlPoint>> {
    val result = mutableListOf<MutableList<HtmlPoint>>()
    var current: MutableList<HtmlPoint>? = null
    for ((a, b) in points.zipWithNext()) {
        val clipped = clipHtmlSegment(a, b, bounds)
        if (clipped == null) {
            current = null
            continue
        }
        val (start, end) = clipped
        if (current?.lastOrNull() != start) {
            current = mutableListOf(start)
            result.add(current)
        }
        current.add(end)
    }
    return result
}

private fun clipHtmlSegment(a: HtmlPoint, b: HtmlPoint, bounds: HtmlBounds): Pair<HtmlPoint, HtmlPoint>? {
    val dx = b.x - a.x
    val dy = b.y - a.y
    var start = 0.0
    var end = 1.0
    fun edge(direction: Double, distance: Double): Boolean {
        when {
            direction < 0 -> start = maxOf(start, distance / direction)
            direction > 0 -> end = minOf(end, distance / direction)
            distance < 0 -> return false
        }
        return start <= end
    }
    if (!edge(-dx, a.x - bounds.left) || !edge(dx, bounds.right - a.x) ||
        !edge(-dy, a.y - bounds.top) || !edge(dy, bounds.bottom - a.y)
    ) {
        return null
    }
    fun point(fraction: Double): HtmlPoint = when (fraction) {
        0.0 -> a
        1.0 -> b
        else -> HtmlPoint(a.x + fraction * dx, a.y + fraction * dy)
    }
    return point(start) to point(end)
}
