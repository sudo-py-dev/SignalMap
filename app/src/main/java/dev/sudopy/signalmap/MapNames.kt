package dev.sudopy.signalmap

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds

internal data class MapName(
    val rank: Int,
    val latitude: Double,
    val longitude: Double,
    val text: String,
    val aliases: String,
)

internal object MapNames {
    private var cached: Pair<String, List<MapName>>? = null

    suspend fun load(context: Context): List<MapName> = withContext(Dispatchers.IO) {
        val language = context.resources.configuration.locales[0].language
        synchronized(this@MapNames) {
            cached?.takeIf { it.first == language }?.second ?: run {
                val column = when (language) {
                    "iw", "he" -> 5
                    "ar" -> 6
                    else -> 4
                }
                java.util.zip.GZIPInputStream(context.assets.open("osm/names.bin")).bufferedReader().useLines { lines ->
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
                }.also { cached = language to it }
            }
        }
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

internal fun Canvas.drawMapNames(
    names: List<MapName>,
    bounds: LatLngBounds,
    dark: Boolean,
    scale: Float,
    pins: Collection<PointF>,
    project: (LatLng) -> PointF,
) {
    val span = bounds.longitudeEast - bounds.longitudeWest
    val maxRank = when {
        span > 1.5 -> 0
        span > 0.45 -> 1
        span > 0.12 -> 2
        span > 0.055 -> 3
        span > 0.025 -> 4
        else -> 5
    }
    val occupied = mutableListOf<RectF>()
    val seen = mutableSetOf<String>()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        strokeJoin = Paint.Join.ROUND
        strokeWidth = MapLabelStyle.liveHalo * scale
    }
    for (name in names) {
        if (name.rank > maxRank || seen.size >= 48) break
        if (name.latitude !in bounds.latitudeSouth..bounds.latitudeNorth ||
            name.longitude !in bounds.longitudeWest..bounds.longitudeEast || name.text in seen
        ) {
            continue
        }
        val point = project(LatLng(name.latitude, name.longitude))
        val street = name.rank >= 4
        paint.typeface = if (street) Typeface.DEFAULT else Typeface.DEFAULT_BOLD
        paint.textSize = (if (street) MapLabelStyle.liveStreetSize else MapLabelStyle.livePlaceSize) * scale
        val halfWidth = paint.measureText(name.text) / 2 + 6 * scale
        val halfHeight = paint.textSize * 0.85f
        val box = RectF(point.x - halfWidth, point.y - halfHeight, point.x + halfWidth, point.y + halfHeight)
        if (box.left < 0 || box.top < 0 || box.right > width || box.bottom > height) continue
        if (occupied.any { RectF.intersects(it, box) }) continue
        box.inset(-11 * scale, -11 * scale)
        if (pins.any { box.contains(it.x, it.y) }) continue
        occupied.add(box)
        seen.add(name.text)
        val baseline = point.y - (paint.ascent() + paint.descent()) / 2
        paint.style = Paint.Style.STROKE
        paint.color = (if (dark) MapLabelStyle.haloDark else MapLabelStyle.haloLight).toArgb()
        drawText(name.text, point.x, baseline, paint)
        paint.style = Paint.Style.FILL
        paint.color = (if (dark) MapLabelStyle.inkDark else MapLabelStyle.inkLight).toArgb()
        drawText(name.text, point.x, baseline, paint)
    }
}
