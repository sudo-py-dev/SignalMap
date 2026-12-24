package dev.sudopy.signalmap.export

import dev.sudopy.signalmap.location.shortestTurnDegrees
import dev.sudopy.signalmap.map.MapName

private const val STREET_RADIUS_METERS = 150.0
private const val CITY_RADIUS_METERS = 25_000.0

/** Center for a plain plot, where there is no projected basemap to invert. */
internal fun WeakArea.checkCenter(): StreetPoint? {
    val points = checks.mapNotNull { it.fix?.streetPoint() }
    val anchor = points.firstOrNull()?.longitude ?: return null
    val longitude = anchor + points.map { shortestTurnDegrees(anchor, it.longitude) }.average()
    return StreetPoint(points.map { it.latitude }.average(), shortestTurnDegrees(0.0, longitude))
}

internal fun weakAreaStreetWindow(point: StreetPoint) = StreetWindow(point, STREET_RADIUS_METERS)

internal fun SurveyRoadIndex.nearestWeakAreaStreet(point: StreetPoint): String? = distances(weakAreaStreetWindow(point)).entries
    .asSequence().mapNotNull { (id, distance) -> name(id)?.label?.takeIf(String::isNotBlank)?.let { it to distance } }
    .minWithOrNull(compareBy<Pair<String, Double>> { it.second }.thenBy { it.first })?.first

internal fun nearestWeakAreaCity(point: StreetPoint, names: List<MapName>): String? = names.asSequence()
    .filter { it.rank in 0..1 && it.text.isNotBlank() }
    .map { name ->
        val longitude = point.longitude + shortestTurnDegrees(point.longitude, name.longitude)
        name.text to point.distanceTo(StreetPoint(name.latitude, longitude))
    }
    .filter { it.second <= CITY_RADIUS_METERS }
    .minWithOrNull(compareBy<Pair<String, Double>> { it.second }.thenBy { it.first })?.first
