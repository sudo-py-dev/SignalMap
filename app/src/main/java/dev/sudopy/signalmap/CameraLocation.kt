package dev.sudopy.signalmap

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private const val MAX_CAMERA_AGE_MS = 30_000L
private const val MAX_CAMERA_ACCURACY_METERS = 250f
private const val MIN_CAMERA_MOVEMENT_METERS = 8.0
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
    val threshold = if (next.drivingCourse() != null) 1.0 else MIN_CAMERA_MOVEMENT_METERS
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

internal fun followBearing(previous: GpsFix?, next: GpsFix, current: Double): Double {
    if (next.accuracyM > 30f || next.speedMps?.let { it < 2.5f } == true) return current
    val direction = next.drivingCourse() ?: run {
        if (previous == null || previous.accuracyM > 30f) return current
        val elapsed = next.elapsedMs - previous.elapsedMs
        if (elapsed !in 1..6000L) return current
        val distance = distanceMeters(previous, next)
        if (distance < maxOf(10.0, previous.accuracyM + next.accuracyM.toDouble(), elapsed * 0.0025)) return current
        val from = Math.toRadians(previous.latitude)
        val to = Math.toRadians(next.latitude)
        val delta = Math.toRadians(next.longitude - previous.longitude)
        Math.toDegrees(atan2(sin(delta) * cos(to), cos(from) * sin(to) - sin(from) * cos(to) * cos(delta)))
    }
    val turn = (direction - current + 540.0) % 360.0 - 180.0
    if (kotlin.math.abs(turn) < 3.0) return current
    return (current + turn + 360.0) % 360.0
}

internal enum class RecenterState { Waiting, OutsideRegion, Ready }

internal fun recenterState(fix: GpsFix?, bounds: OfflineRegionBounds?): RecenterState = when {
    fix == null -> RecenterState.Waiting
    bounds != null && !bounds.includes(fix.latitude, fix.longitude) -> RecenterState.OutsideRegion
    else -> RecenterState.Ready
}

/** A request made before a fix waits for the first accepted sample, without a second tap. */
internal fun pendingCameraFix(pending: Boolean, fix: GpsFix?, nowMs: Long): GpsFix? = fix?.takeIf { pending && usableCameraFix(it, nowMs) }
