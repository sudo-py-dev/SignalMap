package dev.sudopy.signalmap

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot

private const val SEARCH_METERS = 300.0
private const val STREET_LIMIT = 6
private const val METERS_PER_DEGREE = 111_195.0
private const val BIN_DEGREES = SEARCH_METERS / METERS_PER_DEGREE

internal data class NearbySurveyStreet(val name: String, val distanceMeters: Double)

private fun streetKey(text: String) = Normalizer.normalize(text.trim(), Normalizer.Form.NFC).lowercase(Locale.ROOT)

private fun MapName.streetKeys() = listOf(streetKey(text), streetKey(aliases.substringBefore('\t').ifBlank { text }))

internal fun unlabeledSurveyStreetAnchors(visible: List<MapName>, printed: List<MapName>): List<MapName> {
    val printedKeys = printed.flatMap { if (it.rank in 4..5) it.streetKeys() else listOf(streetKey(it.text)) }.toSet()
    return visible.filter { it.rank in 4..5 && it.streetKeys().none { key -> key in printedKeys } }
}

/** The offline index stores points on named ways, not full street geometry. */
internal fun nearestSurveyStreets(anchors: List<MapName>, rows: List<Check>, statuses: Set<Result>): List<NearbySurveyStreet> {
    fun band(latitude: Double) = floor(latitude / BIN_DEGREES).toInt()

    // Use the same low-reception cutoff as the Weak areas image layer.
    val checks = rows.asSequence().filter { it.result in statuses && it.result.score <= Result.WEAK.score }.mapNotNull { it.fix }
        .filter { it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0 }
        .groupBy { band(it.latitude) }
    if (checks.isEmpty()) return emptyList()

    val ranked = anchors.mapNotNull { street ->
        val center = band(street.latitude)
        var closest = SEARCH_METERS
        var found = false
        for (neighbor in center - 1..center + 1) {
            for (check in checks[neighbor].orEmpty()) {
                val north = (street.latitude - check.latitude) * METERS_PER_DEGREE
                if (abs(north) > closest) continue
                val longitudeScale = cos(Math.toRadians((street.latitude + check.latitude) / 2)) * METERS_PER_DEGREE
                val east = shortestTurnDegrees(check.longitude, street.longitude) * longitudeScale
                if (abs(east) > closest) continue
                val distance = hypot(north, east)
                if (distance <= closest) {
                    closest = distance
                    found = true
                }
            }
        }
        if (found) street to closest else null
    }.sortedWith(compareBy<Pair<MapName, Double>> { it.second }.thenBy { streetKey(it.first.text) }.thenBy { it.first.text })
    val seen = mutableSetOf<String>()
    return ranked.asSequence().mapNotNull { (street, distance) ->
        val keys = street.streetKeys()
        if (keys.any { it in seen }) return@mapNotNull null
        seen.addAll(keys)
        NearbySurveyStreet(street.text, distance)
    }.take(STREET_LIMIT).toList()
}
