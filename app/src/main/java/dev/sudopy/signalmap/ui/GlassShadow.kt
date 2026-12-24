package dev.sudopy.signalmap.ui

import android.graphics.BlurMaskFilter
import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A soft shadow around glass, never behind it. The normal Android shadow also lies behind the
 * shape, and see-through glass then shows its edge as a square with another brightness.
 */
internal fun Modifier.glassShadow(elevation: Dp, shape: Shape): Modifier {
    // Before Android 9 the screen cannot draw a blurred shape. The rim still marks the glass there.
    if (elevation <= 0.dp || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return this
    return drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val paint = Paint().apply {
            color = Color.Black.copy(alpha = SignalMapAlpha.glassShadow)
            asFrameworkPaint().maskFilter = BlurMaskFilter(elevation.toPx(), BlurMaskFilter.Blur.NORMAL)
        }
        val drop = elevation.toPx() / 3
        onDrawBehind {
            clipPath(path, ClipOp.Difference) {
                translate(top = drop) { drawIntoCanvas { it.drawPath(path, paint) } }
            }
        }
    }
}
