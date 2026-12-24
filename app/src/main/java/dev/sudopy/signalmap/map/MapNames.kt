package dev.sudopy.signalmap.map

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.toArgb
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.offline.MapRegion
import dev.sudopy.signalmap.ui.MapLabelStyle
import dev.sudopy.signalmap.ui.style
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import java.util.zip.GZIPInputStream
import kotlin.math.floor

internal data class MapName(
    val rank: Int,
    val latitude: Double,
    val longitude: Double,
    val text: String,
    val aliases: String,
)

internal object MapNames {
    private var cached: Pair<String, List<MapName>>? = null
    private var liveCached: Pair<List<MapName>, LiveMapNameIndex>? = null

    suspend fun load(context: Context): List<MapName> = withContext(Dispatchers.IO) { loadFromAssets(context) }

    /** For export work already running off the UI thread. */
    fun loadFromAssets(context: Context): List<MapName> {
        val language = context.resources.configuration.locales[0].language
        return synchronized(this) {
            cached?.takeIf { it.first == language }?.second ?: run {
                val column = when (language) {
                    "iw", "he" -> 5
                    "ar" -> 6
                    else -> 4
                }
                readNames(context, "names.bin", column).also { cached = language to it }
            }
        }
    }

    suspend fun loadLive(context: Context): LiveMapNameIndex {
        val names = load(context)
        return withContext(Dispatchers.IO) {
            synchronized(this@MapNames) {
                liveCached?.takeIf { it.first === names }?.second ?: LiveMapNameIndex(
                    names,
                    readNames(context, "route-refs.bin", 3),
                ).also { liveCached = names to it }
            }
        }
    }

    private fun readNames(context: Context, file: String, column: Int): List<MapName> = GZIPInputStream(context.assets.open("osm/$file")).bufferedReader().useLines { lines ->
        lines.map { line ->
            val fields = line.split('\t')
            MapName(
                fields[0].toInt(),
                fields[1].toDouble() / 1e6,
                fields[2].toDouble() / 1e6,
                fields[column].ifBlank { fields[3] },
                fields.drop(3).joinToString("\t"),
            )
        }.toList()
    }
}

internal data class MapSearchResult(val name: MapName, val region: MapRegion?)

internal fun searchMapNames(names: List<MapName>, query: String, installed: List<MapRegion>): List<MapSearchResult> {
    val term = query.trim()
    if (term.length < 2) return emptyList()

    val prefix = mutableListOf<MapSearchResult>()
    val partial = mutableListOf<MapSearchResult>()
    val seen = mutableSetOf<Pair<String, MapRegion?>>()
    for (name in names) {
        if (!name.aliases.contains(term, ignoreCase = true)) continue
        val region = installed.firstOrNull { it.bounds.includes(name.latitude, name.longitude) }
        if (region == null && name.rank != 0) continue
        val matchesPrefix = name.aliases.splitToSequence('\t').any { it.startsWith(term, ignoreCase = true) }
        val matches = if (matchesPrefix) prefix else partial
        if (matches.size < 8 && seen.add(name.text to region)) matches.add(MapSearchResult(name, region))
        if (prefix.size == 8) break
    }
    return (prefix + partial).take(8)
}

/** Indexed once per locale so a draw only projects names within the visible area. */
internal class LiveMapNameIndex(names: List<MapName>, routeRefs: List<MapName>) {
    private val byRank = List(7) { rank ->
        (if (rank == ROUTE_REFS) routeRefs else names.filter { it.rank == rank }).sortedBy { it.latitude }
    }

    fun visible(rank: Int, bounds: LatLngBounds): Sequence<MapName> = sequence {
        val names = byRank[rank]
        var low = 0
        var high = names.size
        while (low < high) {
            val mid = (low + high) / 2
            if (names[mid].latitude < bounds.latitudeSouth) low = mid + 1 else high = mid
        }
        for (i in low until names.size) {
            val name = names[i]
            if (name.latitude > bounds.latitudeNorth) break
            if (name.longitude in bounds.longitudeWest..bounds.longitudeEast) yield(name)
        }
    }

    companion object {
        const val ROUTE_REFS = 6
    }
}

internal fun Result.promotesLiveLabels(): Boolean = this == Result.WEAK || this == Result.MEDIUM

private data class LiveNameAnchor(val name: MapName, val point: PointF, val pinDistanceSquared: Float)

internal fun Canvas.drawMapNames(
    names: LiveMapNameIndex,
    bounds: LatLngBounds,
    dark: Boolean,
    scale: Float,
    pins: Collection<PointF>,
    priorityPins: Collection<PointF>,
    viewportWidth: Float,
    viewportHeight: Float,
    project: (LatLng) -> PointF,
) {
    val span = bounds.longitudeEast - bounds.longitudeWest
    val placeRank = when {
        span > 1.5 -> 0
        span > 0.45 -> 1
        span > 0.12 -> 2
        else -> 3
    }
    val majorBudget = when {
        span > 0.12 -> 0
        span > 0.08 -> 4
        span > 0.055 -> 7
        span > 0.025 -> 12
        else -> 48
    }
    val localBudget = when {
        span > 0.07 -> 0
        span > 0.05 -> 3
        span > 0.035 -> 6
        span > 0.025 -> 12
        else -> 48
    }
    val prioritize = priorityPins.isNotEmpty() && span <= 0.14
    val radius = 96 * scale
    val radiusSquared = radius * radius
    fun cell(value: Float) = floor(value / radius).toInt()
    val priorityByCell = if (prioritize) priorityPins.groupBy { cell(it.x) to cell(it.y) } else emptyMap()
    val occupied = mutableListOf<RectF>()
    val seen = mutableSetOf<String>()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        strokeJoin = Paint.Join.ROUND
        strokeWidth = MapLabelStyle.liveHalo * scale
    }

    fun anchors(rank: Int, measurePinDistance: Boolean = false) = names.visible(rank, bounds).map { name ->
        val point = project(LatLng(name.latitude, name.longitude))
        var distance = Float.POSITIVE_INFINITY
        if (measurePinDistance) {
            val x = cell(point.x)
            val y = cell(point.y)
            for (row in y - 1..y + 1) {
                for (column in x - 1..x + 1) {
                    for (pin in priorityByCell[column to row].orEmpty()) {
                        val dx = pin.x - point.x
                        val dy = pin.y - point.y
                        distance = minOf(distance, dx * dx + dy * dy)
                    }
                }
            }
        }
        LiveNameAnchor(name, point, distance)
    }

    fun draw(anchors: Sequence<LiveNameAnchor>, budget: Int) {
        var remaining = budget
        for ((name, point) in anchors) {
            if (remaining == 0 || seen.size >= 48) break
            if (name.text in seen) continue
            val street = name.rank >= 4
            paint.typeface = if (street) Typeface.DEFAULT else Typeface.DEFAULT_BOLD
            paint.textSize = (if (street) MapLabelStyle.liveStreetSize else MapLabelStyle.livePlaceSize) * scale
            val halfWidth = paint.measureText(name.text) / 2 + 6 * scale
            val halfHeight = paint.textSize * 0.85f
            val box = RectF(point.x - halfWidth, point.y - halfHeight, point.x + halfWidth, point.y + halfHeight)
            if (box.left < 0 || box.top < 0 || box.right > viewportWidth || box.bottom > viewportHeight) continue
            if (occupied.any { RectF.intersects(it, box) }) continue
            box.inset(-11 * scale, -11 * scale)
            if (pins.any { box.contains(it.x, it.y) }) continue
            occupied.add(box)
            seen.add(name.text)
            remaining--
            val baseline = point.y - (paint.ascent() + paint.descent()) / 2
            paint.style = Paint.Style.STROKE
            paint.color = (if (dark) MapLabelStyle.haloDark else MapLabelStyle.haloLight).toArgb()
            drawText(name.text, point.x, baseline, paint)
            paint.style = Paint.Style.FILL
            paint.color = (if (dark) MapLabelStyle.inkDark else MapLabelStyle.inkLight).toArgb()
            drawText(name.text, point.x, baseline, paint)
        }
    }

    fun nearPins(anchors: Sequence<LiveNameAnchor>) = anchors.filter { it.pinDistanceSquared <= radiusSquared }.sortedBy { it.pinDistanceSquared }

    // Keep broad place context, then give nearby smaller places and important roads first pick.
    for (rank in 0..minOf(placeRank, 1)) draw(anchors(rank), 48)
    if (prioritize) {
        draw(nearPins(anchors(2, true) + anchors(3, true)), 4)
    }
    if (placeRank >= 2) draw(anchors(2), 48)
    if (majorBudget > 0) draw(anchors(4) + anchors(LiveMapNameIndex.ROUTE_REFS), majorBudget)
    if (prioritize) draw(nearPins(anchors(5, true)), if (span > 0.07) 4 else 8)
    if (placeRank >= 3) draw(anchors(3), 48)
    if (localBudget > 0) draw(anchors(5), localBudget)
}
