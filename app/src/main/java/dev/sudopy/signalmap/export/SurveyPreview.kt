package dev.sudopy.signalmap.export

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import dev.sudopy.signalmap.R

@Composable
internal fun SurveyPreview(bitmap: Bitmap) {
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }
    Image(
        bitmap.asImageBitmap(),
        stringResource(R.string.image_preview),
        Modifier.fillMaxSize().pointerInput(bitmap) {
            detectTransformGestures { centroid, pan, zoom, _ ->
                val next = (scale * zoom).coerceIn(1f, 5f)
                val focus = centroid - Offset(size.width / 2f, size.height / 2f)
                val target = focus + (offset - focus) * (next / scale) + pan
                val fit = minOf(size.width.toFloat() / bitmap.width, size.height.toFloat() / bitmap.height)
                val x = maxOf(0f, (bitmap.width * fit * next - size.width) / 2)
                val y = maxOf(0f, (bitmap.height * fit * next - size.height) / 2)
                scale = next
                offset = Offset(target.x.coerceIn(-x, x), target.y.coerceIn(-y, y))
            }
        }.graphicsLayer {
            scaleX = scale
            scaleY = scale
            translationX = offset.x
            translationY = offset.y
        },
    )
}
