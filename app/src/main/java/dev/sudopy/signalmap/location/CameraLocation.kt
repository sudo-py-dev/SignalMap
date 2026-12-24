package dev.sudopy.signalmap.location

import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.offline.OfflineRegionBounds
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private const val MAX_CAMERA_AGE_MS = 30_000L
private const val MAX_CAMERA_ACCURACY_METERS = 250f
private const val MIN_WALKING_CAMERA_MOVEMENT_METERS = 3.0
private const val MAX_WALKING_CAMERA_MOVEMENT_METERS = 20.0
private const val EARTH_RADIUS_METERS = 6_371_000.0

/** A provisional viewport, never evidence that a radio check took place at this position. */
internal fun usableCameraFix(fix: GpsFix, nowMs: Long): Boolean = !fix.pickedOnMap &&
    fix.latitude in -90.0..90.0 && fix.longitude in -180.0..180.0 &&
    fix.accuracyM > 0f && fix.accuracyM <= MAX_CAMERA_ACCURACY_METERS &&
    fix.elapsedMs > 0 && fix.elapsedMs in (nowMs - MAX_CAMERA_AGE_MS)..nowMs

internal fun shouldMoveCamera(previous: GpsFix?, next: GpsFix): Boolean {
    if (previous == null) return true
    if (next.elapsedMs <= previous.elapsedMs) return false
    if (previous.accuracyM > 30f && next.accuracyM <= 30f) return true
    val threshold = if (next.drivingCourse() != null) {
        1.0
    } else {
        (maxOf(previous.accuracyM, next.accuracyM) / 2.0).coerceIn(
            MIN_WALKING_CAMERA_MOVEMENT_METERS,
            MAX_WALKING_CAMERA_MOVEMENT_METERS,
        )
    }
    return distanceMeters(previous, next) >= threshold
}

private fun distanceMeters(previous: GpsFix, next: GpsFix): Double {
    val fromLat = Math.toRadians(previous.latitude)
    val toLat = Math.toRadians(next.latitude)
    val deltaLon = Math.toRadians(next.longitude - previous.longitude)
    val latitudeArc = sin((toLat - fromLat) / 2)
    val longitudeArc = sin(deltaLon / 2)
    val arc = latitudeArc * latitudeArc + cos(fromLat) * cos(toLat) * longitudeArc * longitudeArc
    return 2 * EARTH_RADIUS_METERS * asin(sqrt(arc.coerceIn(0.0, 1.0)))
}

private fun GpsFix.drivingCourse(): Double? = course?.toDouble()?.takeIf {
    it in 0.0..360.0 && accuracyM <= 30f && (speedMps ?: 0f) >= 2.5f
}

internal const val DRIVING_MARKER_MAX_AGE_MS = 10_000L
private const val AUTOMATIC_DRIVING_SPEED_MPS = 5f

internal fun GpsFix.automaticDrivingHeading(nowMs: Long): Double? {
    if (!usableCameraFix(this, nowMs) || nowMs - elapsedMs >= DRIVING_MARKER_MAX_AGE_MS) return null
    return drivingCourse()?.takeIf { (speedMps ?: 0f) >= AUTOMATIC_DRIVING_SPEED_MPS }
}

internal fun travelHeading(previous: GpsFix?, next: GpsFix): Double? {
    if (next.accuracyM > 30f || next.speedMps?.let { it < 2.5f } == true) return null
    next.drivingCourse()?.let { return it }
    if (previous == null || previous.accuracyM > 30f) return null
    val elapsed = next.elapsedMs - previous.elapsedMs
    if (elapsed !in 1..6000L) return null
    val distance = distanceMeters(previous, next)
    if (distance < maxOf(10.0, previous.accuracyM + next.accuracyM.toDouble(), elapsed * 0.0025)) return null
    val from = Math.toRadians(previous.latitude)
    val to = Math.toRadians(next.latitude)
    val delta = Math.toRadians(next.longitude - previous.longitude)
    val direction = Math.toDegrees(atan2(sin(delta) * cos(to), cos(from) * sin(to) - sin(from) * cos(to) * cos(delta)))
    return (direction + 360.0) % 360.0
}

internal fun followBearing(previous: GpsFix?, next: GpsFix, current: Double): Double {
    val direction = travelHeading(previous, next) ?: return current
    return if (headingChangeDegrees(current, direction) < 3.0) current else direction % 360.0
}

/** A rolling map-only baseline can recover travel direction without a provider bearing. */
internal data class TravelHeadingTracker(val baseline: GpsFix? = null, val heading: Double? = null) {
    fun advance(next: GpsFix): TravelHeadingTracker {
        val first = baseline
        if (first != null && next.elapsedMs <= first.elapsedMs) return this
        if (next.speedMps?.let { it < 2.5f } == true) return copy(baseline = null)
        next.drivingCourse()?.let { return TravelHeadingTracker(next, it % 360.0) }
        if (next.accuracyM !in 0.01f..80f) return this
        if (first == null || next.elapsedMs - first.elapsedMs > 12_000L) return copy(baseline = next)
        val elapsed = next.elapsedMs - first.elapsedMs
        val distance = distanceMeters(first, next)
        if (elapsed < 750L || distance < maxOf(20.0, first.accuracyM + next.accuracyM.toDouble(), elapsed * 0.0025)) return this
        val from = Math.toRadians(first.latitude)
        val to = Math.toRadians(next.latitude)
        val delta = Math.toRadians(next.longitude - first.longitude)
        val direction = Math.toDegrees(atan2(sin(delta) * cos(to), cos(from) * sin(to) - sin(from) * cos(to) * cos(delta)))
        return TravelHeadingTracker(next, (direction + 360.0) % 360.0)
    }
}

internal const val DRIVING_VIEW_TILT = 45.0

internal fun shortestTurnDegrees(from: Double, to: Double): Double = ((to - from + 180.0) % 360.0 + 360.0) % 360.0 - 180.0

internal fun headingChangeDegrees(from: Double, to: Double): Double = kotlin.math.abs(shortestTurnDegrees(from, to))

internal fun followAnimationMs(previous: GpsFix, next: GpsFix): Int = ((next.elapsedMs - previous.elapsedMs) * 0.9).toInt().coerceIn(180, 900)

internal fun interpolateLongitude(from: Double, to: Double, fraction: Float): Double = shortestTurnDegrees(0.0, from + shortestTurnDegrees(from, to) * fraction)

internal fun drivingViewTilt(enabled: Boolean, hasDetailedMap: Boolean): Double = if (enabled && hasDetailedMap) DRIVING_VIEW_TILT else 0.0

internal enum class RecenterState { Waiting, OutsideRegion, Ready }

internal fun recenterState(fix: GpsFix?, bounds: OfflineRegionBounds?): RecenterState = when {
    fix == null -> RecenterState.Waiting
    bounds != null && !bounds.includes(fix.latitude, fix.longitude) -> RecenterState.OutsideRegion
    else -> RecenterState.Ready
}

/** A request made before a fix waits for the first accepted sample, without a second tap. */
internal fun pendingCameraFix(pending: Boolean, fix: GpsFix?, nowMs: Long): GpsFix? = fix?.takeIf { pending && usableCameraFix(it, nowMs) }
