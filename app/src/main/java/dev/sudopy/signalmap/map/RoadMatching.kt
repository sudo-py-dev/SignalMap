package dev.sudopy.signalmap.map

import android.graphics.RectF
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.location.automaticDrivingHeading
import dev.sudopy.signalmap.location.headingChangeDegrees
import dev.sudopy.signalmap.location.shortestTurnDegrees
import dev.sudopy.signalmap.location.travelHeading
import dev.sudopy.signalmap.location.usableCameraFix
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.geojson.LineString
import org.maplibre.geojson.MultiLineString
import org.maplibre.geojson.Point
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot

private const val METERS_PER_DEGREE = 111_195.0
private const val ROAD_SEARCH_METERS = 24.0
private const val MAX_SNAP_METERS = 8.0
private const val MAX_RETAIN_METERS = 11.0
private const val MAX_ROAD_ANGLE = 28.0
private const val MAX_RETAIN_ANGLE = 38.0
internal const val ROAD_MATCH_MAX_AGE_MS = 2_000L

internal fun GpsFix.roadMatchCourse(nowMs: Long, previousFix: GpsFix? = null, confirmedRoad: RoadProjection? = null): Double? {
    val drivingSpeed = speedMps?.let { it.isFinite() && it >= 5f } == true
    if (!drivingSpeed || !usableCameraFix(this, nowMs) || accuracyM > 12f || nowMs - elapsedMs >= ROAD_MATCH_MAX_AGE_MS) return null
    automaticDrivingHeading(nowMs)?.let { return it }
    val previous = previousFix?.takeIf { elapsedMs - it.elapsedMs in 1..ROAD_MATCH_MAX_AGE_MS } ?: return null
    travelHeading(previous, this)?.let { return it }
    val road = confirmedRoad ?: return null
    // Keep a known heading through a missing GPS bearing only while the fixes still move along the road.
    val motion = roadOffset(previous.latitude, previous.longitude, latitude, longitude, road.heading)
    return road.heading.takeIf { motion.forward >= 0.8 && kotlin.math.abs(motion.lateral) <= minOf(3.0, motion.forward * 0.45) }
}

internal fun MapLibreMap.nearbyRoads(fix: GpsFix, width: Int, height: Int): Sequence<List<Point>> {
    if (cameraPosition.zoom < 14.0 || kotlin.math.abs(fix.latitude) > 80.0) return emptySequence()
    val north = ROAD_SEARCH_METERS / METERS_PER_DEGREE
    val east = north / cos(Math.toRadians(fix.latitude))
    val corners = listOf(
        projection.toScreenLocation(LatLng(fix.latitude + north, fix.longitude + east)),
        projection.toScreenLocation(LatLng(fix.latitude + north, fix.longitude - east)),
        projection.toScreenLocation(LatLng(fix.latitude - north, fix.longitude + east)),
        projection.toScreenLocation(LatLng(fix.latitude - north, fix.longitude - east)),
    )
    val bounds = RectF(corners.minOf { it.x }, corners.minOf { it.y }, corners.maxOf { it.x }, corners.maxOf { it.y })
    // The full neighborhood must be visible to rule out competing roads.
    if (!(bounds.left >= 0 && bounds.top >= 0 && bounds.right <= width && bounds.bottom <= height) || bounds.isEmpty) return emptySequence()
    return queryRenderedFeatures(bounds, "road-fill").asSequence().flatMap { feature ->
        when (val geometry = feature.geometry()) {
            is LineString -> sequenceOf(geometry.coordinates())
            is MultiLineString -> geometry.coordinates().asSequence()
            else -> emptySequence()
        }
    }
}

internal data class RoadProjection(val point: Point, val heading: Double, val distance: Double, val beyondEnd: Boolean)

internal fun uniqueRoadProjection(
    fix: GpsFix,
    course: Double,
    roads: Sequence<List<Point>>,
    confirmedRoad: RoadProjection? = null,
): RoadProjection? {
    val longitudeScale = METERS_PER_DEGREE * cos(Math.toRadians(fix.latitude))
    if (longitudeScale < 1) return null
    val nearby = roads.mapNotNull { road ->
        road.zipWithNext { from, to ->
            val x = shortestTurnDegrees(fix.longitude, from.longitude()) * longitudeScale
            val y = (from.latitude() - fix.latitude) * METERS_PER_DEGREE
            val dx = shortestTurnDegrees(from.longitude(), to.longitude()) * longitudeScale
            val dy = (to.latitude() - from.latitude()) * METERS_PER_DEGREE
            val lengthSquared = dx * dx + dy * dy
            if (lengthSquared < 0.01) return@zipWithNext null
            val along = -(x * dx + y * dy) / lengthSquared
            val fraction = along.coerceIn(0.0, 1.0)
            val nearestX = x + dx * fraction
            val nearestY = y + dy * fraction
            val forward = Math.toDegrees(atan2(dx, dy))
            val heading = if (headingChangeDegrees(course, forward) <= 90) forward else forward + 180
            RoadProjection(
                Point.fromLngLat(
                    shortestTurnDegrees(0.0, fix.longitude + nearestX / longitudeScale),
                    fix.latitude + nearestY / METERS_PER_DEGREE,
                ),
                heading,
                hypot(nearestX, nearestY),
                beyondEnd = along !in 0.0..1.0,
            )
        }.filterNotNull().minByOrNull { it.distance + if (it.beyondEnd) 1.5 else 0.0 }
    }.filter { it.distance <= ROAD_SEARCH_METERS }.toList()

    val closest = nearby.minByOrNull { it.distance } ?: return null
    val retaining = confirmedRoad != null && continuesAlongRoad(confirmedRoad, closest)
    val limit = if (retaining) maxOf(MAX_SNAP_METERS, minOf(MAX_RETAIN_METERS, fix.accuracyM + 1.0)) else MAX_SNAP_METERS
    val angleLimit = if (retaining) MAX_RETAIN_ANGLE else MAX_ROAD_ANGLE
    if (closest.beyondEnd || closest.distance > minOf(limit, fix.accuracyM + 2.0) ||
        headingChangeDegrees(course, closest.heading) > angleLimit
    ) {
        return null
    }

    val ambiguous = nearby.any { other ->
        other !== closest && other.distance <= closest.distance + maxOf(8.0, fix.accuracyM.toDouble()) &&
            (
                headingChangeDegrees(closest.heading, other.heading) > 15 ||
                    hypot(
                        shortestTurnDegrees(closest.point.longitude(), other.point.longitude()) * longitudeScale,
                        (closest.point.latitude() - other.point.latitude()) * METERS_PER_DEGREE,
                    ) > 2.5
                )
    }
    return closest.takeUnless { ambiguous }
}

internal data class RoadMatch(val timestamp: Long = 0, val candidate: RoadProjection? = null, val confirmed: Boolean = false) {
    fun advance(fix: GpsFix, next: RoadProjection?): RoadMatch {
        if (next == null) return RoadMatch(fix.elapsedMs)
        if (fix.elapsedMs <= timestamp) return this
        val angleLimit = if (confirmed) MAX_RETAIN_ANGLE else MAX_ROAD_ANGLE
        val continuous = candidate != null && fix.elapsedMs - timestamp in 1..ROAD_MATCH_MAX_AGE_MS &&
            headingChangeDegrees(candidate.heading, next.heading) <= angleLimit &&
            continuesAlongRoad(candidate, next)
        return RoadMatch(fix.elapsedMs, next, continuous)
    }
}

private fun continuesAlongRoad(previous: RoadProjection, next: RoadProjection): Boolean {
    val offset = roadOffset(previous.point.latitude(), previous.point.longitude(), next.point.latitude(), next.point.longitude(), previous.heading)
    return offset.forward >= -1.0 && kotlin.math.abs(offset.lateral) <= 3.0 + offset.forward.coerceAtLeast(0.0) * 0.25
}

private data class RoadOffset(val forward: Double, val lateral: Double)

private fun roadOffset(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double, bearing: Double): RoadOffset {
    val north = (toLat - fromLat) * METERS_PER_DEGREE
    val east = shortestTurnDegrees(fromLon, toLon) * METERS_PER_DEGREE * cos(Math.toRadians(fromLat))
    val angle = Math.toRadians(bearing)
    return RoadOffset(north * cos(angle) + east * kotlin.math.sin(angle), east * cos(angle) - north * kotlin.math.sin(angle))
}
