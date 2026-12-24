package dev.sudopy.signalmap.location

import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.offline.OfflineRegionBounds
import kotlin.math.asin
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

internal fun distanceMeters(previous: GpsFix, next: GpsFix): Double {
    val fromLat = Math.toRadians(previous.latitude)
    val toLat = Math.toRadians(next.latitude)
    val deltaLon = Math.toRadians(next.longitude - previous.longitude)
    val latitudeArc = sin((toLat - fromLat) / 2)
    val longitudeArc = sin(deltaLon / 2)
    val arc = latitudeArc * latitudeArc + cos(fromLat) * cos(toLat) * longitudeArc * longitudeArc
    return 2 * EARTH_RADIUS_METERS * asin(sqrt(arc.coerceIn(0.0, 1.0)))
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
