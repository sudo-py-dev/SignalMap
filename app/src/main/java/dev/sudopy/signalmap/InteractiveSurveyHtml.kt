package dev.sudopy.signalmap

import java.io.IOException
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

internal const val HTML_EXPORT_BYTES = 1_000_000
private const val MAX_CHECKS = 6_000
private const val WIDTH = 960.0
private const val HEIGHT = 640.0
private const val MARGIN = 36.0
private const val LOCAL_ROAD_RANK = 5

internal data class HtmlLayers(
    val statuses: Set<Result> = Result.entries.toSet(),
    val dots: Boolean = true,
    val weak: Boolean = true,
)

internal data class HtmlLabel(val point: HtmlPoint, val name: String, val local: Boolean)

internal data class HtmlWords(
    val title: String,
    val counts: String,
    val static: String,
    val zoomIn: String,
    val zoomOut: String,
    val reset: String,
    val weak: String,
    val statuses: Map<Result, String>,
    val language: String,
    val rtl: Boolean,
)

internal data class HtmlSurveySelection(val rows: List<Check>, val crop: HtmlBounds)

internal fun htmlCrop(rows: List<Check>): HtmlBounds? {
    val coordinates = rows.mapNotNull { it.fix?.let { fix -> htmlPoint(fix.latitude, fix.longitude) } }
    if (coordinates.isEmpty()) return null
    val left = coordinates.minOf { it.x }
    val right = coordinates.maxOf { it.x }
    val top = coordinates.minOf { it.y }
    val bottom = coordinates.maxOf { it.y }
    val pad = (maxOf(right - left, bottom - top) * .07).coerceIn(.000002, .000012)
    return HtmlBounds(left - pad, top - pad, right + pad, bottom + pad)
}

/** Explicit smaller-area choices. Each selected export still draws every included check. */
internal fun htmlAreas(rows: List<Check>, level: Int): List<List<Check>> {
    val step = .00006 / (1 shl level.coerceIn(0, 4))
    return rows.filter { it.fix != null }.groupBy { row ->
        val fix = requireNotNull(row.fix)
        val point = htmlPoint(fix.latitude, fix.longitude)
        floor(point.x / step).toInt() to floor(point.y / step).toInt()
    }.toSortedMap(compareBy<Pair<Int, Int>>({ it.second }, { it.first })).values.toList()
}

internal fun selectHtmlSurvey(rows: List<Check>, layers: HtmlLayers): HtmlSurveySelection? {
    val placed = rows.filter { it.result in layers.statuses && it.fix != null }
    if (placed.size > MAX_CHECKS) throw HtmlAreaTooLarge()
    return htmlCrop(placed)?.let { HtmlSurveySelection(placed, it) }
}

internal fun htmlNames(names: List<MapName>, crop: HtmlBounds): List<HtmlLabel> = names.mapNotNull { name ->
    if (name.rank !in 4..LOCAL_ROAD_RANK) return@mapNotNull null
    val point = htmlPoint(name.latitude, name.longitude)
    if (crop.contains(point)) HtmlLabel(point, name.text, name.rank == LOCAL_ROAD_RANK) else null
}

internal fun htmlRegionCovers(region: MapRegion, bounds: HtmlBounds): Boolean {
    val topLeft = htmlPoint(region.bounds.north, region.bounds.west)
    val bottomRight = htmlPoint(region.bounds.south, region.bounds.east)
    return bounds.left >= topLeft.x && bounds.right <= bottomRight.x && bounds.top >= topLeft.y && bounds.bottom <= bottomRight.y
}

internal fun renderInteractiveHtml(
    template: String,
    selection: HtmlSurveySelection,
    roads: List<List<HtmlPoint>>,
    labels: List<HtmlLabel>,
    layers: HtmlLayers,
    words: HtmlWords,
): ByteArray {
    val bounds = selection.crop
    val scale = minOf((WIDTH - MARGIN * 2) / bounds.width, (HEIGHT - MARGIN * 2) / bounds.height)
    val x0 = (WIDTH - bounds.width * scale) / 2
    val y0 = (HEIGHT - bounds.height * scale) / 2
    fun map(point: HtmlPoint) = HtmlPoint((point.x - bounds.left) * scale + x0, (point.y - bounds.top) * scale + y0)
    val points = selection.rows.map { row ->
        val fix = requireNotNull(row.fix)
        val point = map(htmlPoint(fix.latitude, fix.longitude))
        PlacedCheck(point.x.toFloat(), point.y.toFloat(), row)
    }
    val areas = if (layers.weak) {
        weakAreas(points, influenceRadius(points, SurveyExport.coverageMinRadius, SurveyExport.coverageMaxRadius), SurveyExport.weakAreaPadding)
    } else {
        emptyList()
    }
    val legend = buildString {
        if (layers.dots) {
            for (status in points.map { it.check.result }.distinct().sorted()) {
                append("<li><i class=\"sample\" style=\"--c:${htmlColor(status)}\"></i>").append(escapeHtml(words.statuses.getValue(status))).append("</li>")
            }
        }
        if (layers.weak) append("<li><i class=\"sample area\"></i>").append(escapeHtml(words.weak)).append("</li>")
    }
    if (labels.sumOf { it.name.length.toLong() + 40 } > HTML_EXPORT_BYTES) throw HtmlAreaTooLarge()
    val orderedLabels = labels.asSequence().filter { bounds.contains(it.point) }.sortedBy { it.local }.toList()
    val overlay = buildString {
        for (area in areas) append("<circle class=\"weak\" cx=\"${area.x.roundToInt()}\" cy=\"${area.y.roundToInt()}\" r=\"${area.radius.roundToInt()}\"/>")
        if (layers.dots) {
            for (point in points) {
                val x = point.x.roundToInt()
                val y = point.y.roundToInt()
                append("<circle class=\"pin\" cx=\"$x\" cy=\"$y\" r=\"7\" fill=\"${htmlColor(point.check.result)}\" stroke=\"#fff\" stroke-width=\"2\" vector-effect=\"non-scaling-stroke\"/>")
            }
        }
        append("<g class=\"labels\">")
        val staticNames = mutableSetOf<String>()
        val staticPoints = mutableListOf<HtmlPoint>()
        for (label in orderedLabels) {
            val position = map(label.point)
            val x = position.x.roundToInt()
            val y = position.y.roundToInt()
            val show = !label.local && label.name !in staticNames && x in 130..830 && y in 30..610 &&
                staticPoints.none { hypot(it.x - x, 3 * (it.y - y)) < 155 } &&
                (!layers.dots || points.none { hypot(it.x - x.toDouble(), 3 * (it.y - y.toDouble())) < 95 })
            if (show) {
                staticNames.add(label.name)
                staticPoints.add(position)
            }
            append("<text x=\"$x\" y=\"$y\" font-size=\"26\" style=\"unicode-bidi:plaintext\"")
            if (label.local) append(" class=\"minor\"")
            if (!show) append(" visibility=\"hidden\"")
            append('>').append(escapeHtml(label.name)).append("</text>")
        }
        append("</g>")
    }
    val wordsByKey = mapOf(
        "LANG" to escapeHtml(words.language),
        "DIR" to if (words.rtl) "rtl" else "ltr",
        "TITLE" to escapeHtml(words.title),
        "COUNTS" to escapeHtml(words.counts),
        "STATIC" to escapeHtml(words.static),
        "ZOOMIN" to escapeHtml(words.zoomIn),
        "ZOOMOUT" to escapeHtml(words.zoomOut),
        "RESET" to escapeHtml(words.reset),
        "LEGEND" to legend,
    )
    for (step in listOf(1, 2, 4)) {
        val paths = buildString {
            for (road in roads) {
                var lastX = Int.MIN_VALUE
                var lastY = Int.MIN_VALUE
                var moved = false
                for (point in road) {
                    val p = map(point)
                    val x = (p.x / step).roundToInt() * step
                    val y = (p.y / step).roundToInt() * step
                    if (lastX == x && lastY == y) continue
                    if (!moved) {
                        append('M')
                        moved = true
                    } else {
                        append('L')
                    }
                    append(x).append(' ').append(y)
                    lastX = x
                    lastY = y
                }
            }
        }
        val svg = "<path class=\"roads\" d=\"$paths\"/>$overlay"
        val bytes = HTML_TOKENS.replace(template) { match ->
            val key = match.groupValues[1]
            if (key == "MAP") svg else wordsByKey.getValue(key)
        }.encodeToByteArray()
        if (bytes.size <= HTML_EXPORT_BYTES) return bytes
    }
    throw HtmlAreaTooLarge()
}

private val HTML_TOKENS = Regex("@([A-Z]+)@")

private fun htmlColor(result: Result) = when (result) {
    Result.GOOD -> "#147352"
    Result.MEDIUM -> "#8a6900"
    Result.WEAK -> "#c44c00"
    Result.NO_CONTACT -> "#ad2a4f"
}

private fun escapeHtml(value: String): String = buildString(value.length) {
    for (char in value) {
        append(
            when (char) {
                '&' -> "&amp;"
                '<' -> "&lt;"
                '>' -> "&gt;"
                '"' -> "&quot;"
                '\'' -> "&#39;"
                else -> char.toString()
            },
        )
    }
}

internal class HtmlMapMissing : IOException()
