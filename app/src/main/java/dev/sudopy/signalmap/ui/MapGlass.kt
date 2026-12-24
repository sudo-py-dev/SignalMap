package dev.sudopy.signalmap.ui

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.round
import androidx.core.graphics.createBitmap
import dev.sudopy.signalmap.map.MapLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.maplibre.android.maps.MapView
import kotlin.coroutines.resume

internal class MapGlass {
    var frame by mutableStateOf<Frame?>(null)
    class Frame(val image: ImageBitmap, val origin: IntOffset, val size: IntSize)
}

internal val LocalMapGlass = staticCompositionLocalOf<MapGlass?> { null }

/** Sample just the map surface after it settles. No window capture, disk cache or per-frame readback. */
@Composable
internal fun MapBackdrop(view: MapView, ready: Boolean, layer: MapLayer) {
    val glass = LocalMapGlass.current ?: return
    LaunchedEffect(view, ready, layer) {
        if (!ready) return@LaunchedEffect
        delay(120)
        val surface = view.renderView as? SurfaceView ?: return@LaunchedEffect
        if (!surface.holder.surface.isValid || surface.width == 0 || surface.height == 0) return@LaunchedEffect
        val size = IntSize(surface.width, surface.height)
        val location = IntArray(2).also(surface::getLocationInWindow)
        val step = (4 * view.resources.displayMetrics.density).toInt().coerceAtLeast(4)
        val bitmap = createBitmap(maxOf(1, size.width / step), maxOf(1, size.height / step))
        val copied = suspendCancellableCoroutine { continuation ->
            try {
                PixelCopy.request(surface, bitmap, { continuation.resume(it == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper()))
            } catch (_: IllegalArgumentException) {
                continuation.resume(false)
            }
        }
        if (!copied) return@LaunchedEffect
        withContext(Dispatchers.Default) { frost(bitmap) }
        val frame = MapGlass.Frame(bitmap.asImageBitmap(), IntOffset(location[0], location[1]), size)
        glass.frame = frame
        try {
            awaitCancellation()
        } finally {
            if (glass.frame === frame) glass.frame = null
        }
    }
}

// Two separable box passes on an already downsampled, opaque map.
private fun frost(bitmap: Bitmap) {
    val w = bitmap.width
    val h = bitmap.height
    val pixels = IntArray(w * h)
    val temp = IntArray(pixels.size)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    fun pass(input: IntArray, output: IntArray, length: Int, stride: Int) {
        for (index in input.indices) {
            val position = (index / stride) % length
            var red = 0
            var green = 0
            var blue = 0
            for (delta in -2..2) {
                val sample = input[index + delta.coerceIn(-position, length - position - 1) * stride]
                red += (sample shr 16) and 255
                green += (sample shr 8) and 255
                blue += sample and 255
            }
            output[index] = android.graphics.Color.rgb(red / 5, green / 5, blue / 5)
        }
    }
    repeat(2) {
        pass(pixels, temp, w, 1)
        pass(temp, pixels, h, w)
    }
    bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
}

@Composable
internal fun Modifier.mapFrost(enabled: Boolean, tint: Color): Modifier {
    if (!enabled) return this
    val glass = LocalMapGlass.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { origin = it.positionInWindow() }.drawBehind {
        val frame = glass?.frame
        if (frame == null) {
            drawRect(tint)
        } else {
            drawImage(frame.image, dstOffset = frame.origin - origin.round(), dstSize = frame.size)
            drawRect(tint.copy(alpha = SignalMapAlpha.mapTint))
        }
    }
}
