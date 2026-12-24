package dev.sudopy.signalmap.export

import android.content.Context
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.map.MapName
import dev.sudopy.signalmap.offline.OfflineRegionBounds
import java.io.IOException

private const val STREET_RANK = 5

/** Places to try for one name, because a check or another name can be in the way. */
private const val PLACES_PER_NAME = 6

/** Finds the street names and road numbers of every page. A page without any shows more of the map around it. */
internal fun StreetMapPlan.withStreetNames(context: Context): StreetMapPlan {
    val wanted = pages.filter { it.region != null }.flatMap { it.widerViews().last().streetTiles() }.toSet()
    if (wanted.isEmpty()) return this
    val streets: NamedStreets
    val roads: NamedStreets
    try {
        streets = loadNamedStreets(context, wanted)
        roads = loadNamedStreets(context, wanted, NUMBERED_ROADS)
    } catch (_: IOException) {
        return this
    }
    fun StreetMapPage.namesIn(view: OfflineRegionBounds): List<MapName> {
        val checks = rows.mapNotNull { it.fix?.streetPoint() }
        val numbers = roads.pointsIn(view).mapKeys { (number, _) -> context.getString(R.string.road_number, number.replace(';', '/')) }
        return (streets.pointsIn(view) + numbers).flatMap { (name, points) ->
            points.sortedBy { point -> checks.minOf { it.distanceTo(point) } }.take(PLACES_PER_NAME)
                .map { MapName(STREET_RANK, it.latitude, it.longitude, name, "") }
        }
    }
    return copy(
        pages = pages.map { page ->
            if (page.region == null) return@map page
            page.widerViews().map { view -> page.copy(viewport = view, streetNames = page.namesIn(view)) }
                .firstOrNull { it.streetNames.isNotEmpty() } ?: page
        },
    )
}
