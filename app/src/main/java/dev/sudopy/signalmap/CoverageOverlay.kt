package dev.sudopy.signalmap

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap

private data class CoverageFrame(val bitmap: Bitmap, val corners: List<LatLng>)

@Composable
internal fun CoverageOverlay(map: MapLibreMap, pins: List<Check>, frame: () -> Int) {
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var overlay by remember(map, pins, viewport) { mutableStateOf<CoverageFrame?>(null) }
    LaunchedEffect(map, pins, viewport) {
        val (width, height) = viewport
        if (width == 0 || height == 0) return@LaunchedEffect
        snapshotFlow { frame() }.conflate().collect {
            val projection = map.projection
            val corners = listOf(0f to 0f, width.toFloat() to 0f, 0f to height.toFloat()).map { (x, y) ->
                projection.fromScreenLocation(PointF(x, y))
            }
            val radius = COVERAGE_RADIUS_M / projection.getMetersPerPixelAtLatitude(map.cameraPosition.target?.latitude ?: 0.0)
            val sites = coverageSites(pins) { check ->
                val fix = requireNotNull(check.fix)
                val point = projection.toScreenLocation(LatLng(fix.latitude, fix.longitude))
                point.x to point.y
            }
            val bitmap = withContext(Dispatchers.Default) { coverageBitmap(width, height, sites, radius.toFloat()) }
            overlay = bitmap?.let { CoverageFrame(it, corners) }
            delay(180)
        }
    }
    val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
    Canvas(Modifier.fillMaxSize().onSizeChanged { viewport = it }.testTag(if (overlay == null) "coverage-empty" else "coverage-ready")) {
        val current = overlay ?: return@Canvas
        // Keep the raster geographically anchored during camera animation.
        frame()
        val bitmap = current.bitmap
        val src = floatArrayOf(0f, 0f, bitmap.width.toFloat(), 0f, 0f, bitmap.height.toFloat())
        val dst = FloatArray(6)
        current.corners.forEachIndexed { i, corner ->
            val point = map.projection.toScreenLocation(corner)
            dst[2 * i] = point.x
            dst[2 * i + 1] = point.y
        }
        val transform = Matrix()
        if (transform.setPolyToPoly(src, 0, dst, 0, 3)) {
            drawIntoCanvas { it.nativeCanvas.drawBitmap(bitmap, transform, paint) }
        }
    }
}
