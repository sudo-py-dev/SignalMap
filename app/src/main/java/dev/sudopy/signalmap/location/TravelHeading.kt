package dev.sudopy.signalmap.location

import dev.sudopy.signalmap.data.GpsFix
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

internal fun GpsFix.drivingCourse(): Double? = course?.toDouble()?.takeIf {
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
