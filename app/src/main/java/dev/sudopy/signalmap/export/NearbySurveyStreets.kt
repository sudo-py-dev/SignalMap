package dev.sudopy.signalmap.export

import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.data.Result
import java.text.Normalizer
import java.util.Locale

private const val LARGE_CIRCLE_METERS = 75.0
private const val MAX_SEARCH_METERS = 300.0
private const val MAX_MATCH_METERS = 45.0

internal data class SurveyStreetCircle(val number: Int, val center: StreetPoint, val radiusMeters: Double, val checks: List<Check>)
internal data class NearbySurveyStreet(val name: String, val distanceMeters: Double, val circle: Int)

internal fun streetNameKey(text: String) = Normalizer.normalize(text.trim(), Normalizer.Form.NFC).lowercase(Locale.ROOT)

internal fun GpsFix.streetPoint(): StreetPoint? = StreetPoint(latitude, longitude).takeIf { latitude in -90.0..90.0 && longitude in -180.0..180.0 }

private fun GpsFix.streetMatchTolerance(): Double? {
    if (pickedOnMap) return 12.0
    if (!accuracyM.isFinite() || accuracyM <= 0f || accuracyM > 30f) return null
    return accuracyM.toDouble().coerceIn(8.0, 25.0)
}

private fun SurveyRoadIndex.confirmedStreet(fix: GpsFix): Long? {
    val point = fix.streetPoint() ?: return null
    val tolerance = fix.streetMatchTolerance() ?: return null
    val distances = distances(StreetWindow(point, MAX_MATCH_METERS)).entries.sortedBy { it.value }
    val first = distances.firstOrNull() ?: return null
    val minSeparation = if (fix.pickedOnMap) 5.0 else (fix.accuracyM / 2.0).coerceAtLeast(5.0)
    if (name(first.key) == null || first.value > tolerance || distances.drop(1).any { it.value - first.value < minSeparation }) return null
    return first.key
}

private fun SurveyRoadIndex.possiblyGoodStreets(rows: List<Check>): Set<Long> = buildSet {
    for (check in rows) {
        if (check.result != Result.GOOD) continue
        val fix = check.fix ?: continue
        val point = fix.streetPoint() ?: continue
        val tolerance = if (fix.pickedOnMap) 12.0 else fix.accuracyM.toDouble().takeIf { it.isFinite() && it > 0 }?.coerceIn(8.0, MAX_MATCH_METERS) ?: 12.0
        val nearby = distances(StreetWindow(point, MAX_MATCH_METERS))
        val first = nearby.values.minOrNull() ?: continue
        // At a junction, block all plausible good streets instead of guessing which one was measured.
        val limit = minOf(MAX_MATCH_METERS, maxOf(tolerance, first + 5.0))
        if (first <= tolerance) addAll(nearby.filter { (road, distance) -> distance <= limit && name(road) != null }.keys)
    }
}

internal fun surveyStreetWindows(circles: List<SurveyStreetCircle>, rows: List<Check>): List<StreetWindow> = buildList {
    for (circle in circles) {
        add(StreetWindow(circle.center, minOf(circle.radiusMeters, MAX_SEARCH_METERS)))
        circle.checks.mapNotNullTo(this) { check -> check.fix?.streetPoint()?.let { StreetWindow(it, MAX_MATCH_METERS) } }
    }
    rows.asSequence().filter { it.result == Result.GOOD }.mapNotNull { check -> check.fix?.streetPoint() }
        .mapTo(this) { StreetWindow(it, MAX_MATCH_METERS) }
}

internal fun streetsAtWeakCircles(
    circles: List<SurveyStreetCircle>,
    rows: List<Check>,
    roads: SurveyRoadIndex,
    printedNames: Set<String>,
): List<NearbySurveyStreet> {
    val good = roads.possiblyGoodStreets(rows)
    val choices = circles.flatMap { circle ->
        val measured = circle.checks.mapNotNull { it.fix?.let(roads::confirmedStreet) }.toSet()
        roads.distances(StreetWindow(circle.center, minOf(circle.radiusMeters, MAX_SEARCH_METERS))).mapNotNull { (road, distance) ->
            val name = roads.name(road) ?: return@mapNotNull null
            if (road !in measured || road in good || name.keys.any { it in printedNames }) return@mapNotNull null
            NearbySurveyStreet(name.label, distance, circle.number)
        }
    }.sortedWith(compareBy<NearbySurveyStreet> { it.distanceMeters }.thenBy { streetNameKey(it.name) }.thenBy { it.circle })
    val quotas = circles.associate { it.number to if (it.radiusMeters >= LARGE_CIRCLE_METERS) 2 else 1 }.toMutableMap()
    val seen = mutableSetOf<String>()
    return choices.filter { street ->
        val remaining = quotas.getValue(street.circle)
        if (remaining == 0 || !seen.add(streetNameKey(street.name))) {
            false
        } else {
            quotas[street.circle] = remaining - 1
            true
        }
    }.sortedWith(compareBy<NearbySurveyStreet> { it.circle }.thenBy { it.distanceMeters })
}
