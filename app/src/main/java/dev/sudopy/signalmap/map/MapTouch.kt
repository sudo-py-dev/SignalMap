package dev.sudopy.signalmap.map

import android.graphics.PointF
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.GpsFix
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Projection
import kotlin.math.hypot

private fun Projection.distance(from: PointF, to: GpsFix): Float {
    val point = toScreenLocation(LatLng(to.latitude, to.longitude))
    return hypot(point.x - from.x, point.y - from.y)
}

internal fun Projection.isNear(tap: LatLng, fix: GpsFix, reach: Float): Boolean = distance(toScreenLocation(tap), fix) < reach

/** The saved check closest to the finger, or null when none is within [reach] pixels. */
internal fun Projection.nearestCheck(tap: LatLng, checks: List<Check>, reach: Float): Check? {
    val finger = toScreenLocation(tap)
    return checks.mapNotNull { check -> check.fix?.let { check to distance(finger, it) } }
        .filter { (_, distance) -> distance < reach }
        .minByOrNull { (_, distance) -> distance }?.first
}

/** Tells when a finger starts to move the map, without taking the touch away from it. */
internal fun Modifier.onDragStart(view: MapView, onDrag: () -> Unit): Modifier = pointerInput(view) {
    awaitEachGesture {
        val start = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        while (true) {
            val touches = awaitPointerEvent(PointerEventPass.Initial).changes
            val finger = touches.firstOrNull { it.id == start.id && it.pressed } ?: break
            if (touches.size > 1 || (finger.position - start.position).getDistance() > viewConfiguration.touchSlop) {
                onDrag()
                break
            }
        }
    }
}
