package dev.sudopy.signalmap.map

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.location.DRIVING_MARKER_MAX_AGE_MS
import dev.sudopy.signalmap.location.followAnimationMs
import dev.sudopy.signalmap.location.interpolateLongitude
import dev.sudopy.signalmap.location.shortestTurnDegrees
import dev.sudopy.signalmap.ui.SignalMapAlpha
import dev.sudopy.signalmap.ui.SignalMapMarker
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import kotlin.math.abs
import kotlin.math.sqrt

@Composable
internal fun LiveMapMarker(
    map: MapLibreMap,
    fix: GpsFix,
    heading: Double?,
    drivingView: Boolean,
    road: RoadProjection?,
    gyroAnchorMs: Long?,
    cameraFrame: () -> Int,
) {
    var position by remember(map) { mutableStateOf(LatLng(fix.latitude, fix.longitude)) }
    var previousFix by remember(map) { mutableStateOf(fix) }
    val animatedHeading = remember(map, heading != null) { Animatable((heading ?: 0.0).toFloat()) }
    val gyroTurn = rememberGyroTurn(gyroAnchorMs)
    LaunchedEffect(map, fix, road?.point) {
        val previous = previousFix
        if (fix.elapsedMs < previous.elapsedMs) return@LaunchedEffect
        previousFix = fix
        val start = position
        val end = LatLng(road?.point?.latitude() ?: fix.latitude, road?.point?.longitude() ?: fix.longitude)
        if (start == end) return@LaunchedEffect
        if (fix.elapsedMs - previous.elapsedMs > DRIVING_MARKER_MAX_AGE_MS) {
            position = end
            return@LaunchedEffect
        }
        Animatable(0f).animateTo(1f, tween(followAnimationMs(previous, fix), easing = LinearEasing)) {
            position = LatLng(
                start.latitude + (end.latitude - start.latitude) * value,
                interpolateLongitude(start.longitude, end.longitude, value),
            )
        }
    }
    LaunchedEffect(animatedHeading, heading) {
        val target = heading ?: return@LaunchedEffect
        val start = animatedHeading.value
        val turn = shortestTurnDegrees(start.toDouble(), target)
        animatedHeading.animateTo((start + turn).toFloat(), tween(150))
    }
    Canvas(Modifier.fillMaxSize()) {
        cameraFrame()
        val projection = map.projection
        val point = projection.toScreenLocation(position)
        val radius = ((fix.accuracyM + (road?.distance ?: 0.0)) / projection.getMetersPerPixelAtLatitude(position.latitude)).toFloat()
        val anchor = Offset(point.x, point.y)
        drawCircle(SignalMapMarker.position.copy(alpha = SignalMapAlpha.accuracyHalo), radius, anchor)
        val screenHeading = if (heading == null) 0f else animatedHeading.value + gyroTurn.value - map.cameraPosition.bearing.toFloat()
        when {
            drivingView && heading != null -> rotate(screenHeading, anchor) { drawCar(anchor) }

            heading != null -> rotate(screenHeading, anchor) { drawHeadingArrow(anchor) }

            else -> {
                drawCircle(SignalMapMarker.rim, SignalMapMarker.dotRing.toPx(), anchor)
                drawCircle(SignalMapMarker.position, SignalMapMarker.dotCore.toPx(), anchor)
            }
        }
    }
}

private fun DrawScope.drawHeadingArrow(anchor: Offset) {
    val m = SignalMapMarker
    val arrow = Path().apply {
        moveTo(anchor.x, anchor.y - m.arrowTip.toPx())
        lineTo(anchor.x + m.arrowHalfWidth.toPx(), anchor.y + m.arrowBase.toPx())
        lineTo(anchor.x, anchor.y + m.arrowNotch.toPx())
        lineTo(anchor.x - m.arrowHalfWidth.toPx(), anchor.y + m.arrowBase.toPx())
        close()
    }
    drawPath(arrow, m.outline, style = Stroke(m.arrowOutline.toPx()))
    drawPath(arrow, m.rim, style = Stroke(m.arrowRim.toPx()))
    drawPath(arrow, m.position)
}

private fun DrawScope.drawCar(anchor: Offset) {
    val m = SignalMapMarker
    val corner = CornerRadius(m.carCorner.toPx())
    val body = Size(m.carWidth.toPx(), m.carHeight.toPx())
    val top = anchor - Offset(body.width / 2, body.height / 2)
    drawRoundRect(m.outline, top + Offset(0f, m.carShadowOffset.toPx()), body, corner, style = Stroke(m.carOutline.toPx()))
    drawRoundRect(m.car, top, body, corner)
    drawRoundRect(m.rim, top, body, corner, style = Stroke(m.carRim.toPx()))
    drawRoundRect(
        m.outline,
        anchor + Offset(-m.windshieldHalfWidth.toPx(), -m.windshieldTop.toPx()),
        Size(m.windshieldWidth.toPx(), m.windshieldHeight.toPx()),
        CornerRadius(m.windshieldCorner.toPx()),
    )
    drawRoundRect(
        m.outline,
        anchor + Offset(-m.rearHalfWidth.toPx(), m.rearTop.toPx()),
        Size(m.rearWidth.toPx(), m.rearHeight.toPx()),
        CornerRadius(m.rearCorner.toPx()),
    )
    for (side in listOf(-1, 1)) {
        drawCircle(m.rim, m.headlampRadius.toPx(), anchor + Offset(side * m.lampOffsetX.toPx(), -m.headlampY.toPx()))
        drawCircle(m.taillight, m.taillightRadius.toPx(), anchor + Offset(side * m.lampOffsetX.toPx(), m.taillightY.toPx()))
    }
}

private data class GyroTurn(val fixMs: Long, val degrees: Float)

@Composable
private fun rememberGyroTurn(anchorMs: Long?): State<Float> {
    val context = LocalContext.current
    val anchor by rememberUpdatedState(anchorMs)
    var turn by remember(context) { mutableStateOf<GyroTurn?>(null) }
    DisposableEffect(context, anchorMs != null) {
        val manager = context.getSystemService(SensorManager::class.java)
        val gyro = manager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        val gravity = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
        var gravityVector: FloatArray? = null
        var lastTimestamp = 0L
        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit

            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type == Sensor.TYPE_GRAVITY) {
                    gravityVector = event.values.copyOf(3)
                    return
                }
                val dtSeconds = (event.timestamp - lastTimestamp) / 1_000_000_000.0
                lastTimestamp = event.timestamp
                val fixMs = anchor ?: return
                val sampleAge = event.timestamp / 1_000_000 - fixMs
                if (sampleAge !in 0..1_500L) {
                    turn = null
                    return
                }
                val vertical = gravityVector ?: return
                val previous = turn?.takeIf { it.fixMs == fixMs }?.degrees ?: 0f
                turn = GyroTurn(fixMs, gyroTurnDegrees(previous, event.values, vertical, dtSeconds))
            }
        }
        if (anchorMs != null && manager != null && gyro != null && gravity != null) {
            manager.registerListener(listener, gravity, SensorManager.SENSOR_DELAY_UI)
            manager.registerListener(listener, gyro, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose {
            manager?.unregisterListener(listener)
            turn = null
        }
    }
    val correction = turn?.takeIf { it.fixMs == anchorMs }?.degrees ?: 0f
    return animateFloatAsState(correction, tween(90, easing = LinearEasing), label = "Gyroscope heading correction")
}

/** A mounted phone can anticipate turns between GPS readings, with a bounded correction. */
internal fun gyroTurnDegrees(previous: Float, rate: FloatArray, vertical: FloatArray, dtSeconds: Double): Float {
    if (dtSeconds <= 0.0 || dtSeconds > 0.15) return previous
    val magnitude = sqrt(vertical[0] * vertical[0] + vertical[1] * vertical[1] + vertical[2] * vertical[2])
    if (magnitude !in 7f..12f) return previous
    val yaw = (rate[0] * vertical[0] + rate[1] * vertical[1] + rate[2] * vertical[2]) / magnitude
    if (!yaw.isFinite() || abs(yaw) !in 0.025f..1.5f) return previous
    // Android gyro rotation is counterclockwise. Map bearings increase clockwise.
    return (previous - Math.toDegrees(yaw * dtSeconds)).toFloat().coerceIn(-15f, 15f)
}
