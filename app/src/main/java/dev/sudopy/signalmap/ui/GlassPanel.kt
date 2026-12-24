package dev.sudopy.signalmap.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

@Composable
internal fun Modifier.glassPress(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed) 0.965f else 1f, spring(0.82f, 640f), label = "Glass press")
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

@Composable
internal fun glassRim(): BorderStroke {
    val edge = LocalGlassFinish.current.edge
    return remember(edge) {
        BorderStroke(
            0.85.dp,
            Brush.linearGradient(
                0f to edge,
                0.32f to edge.copy(alpha = 0.13f),
                0.58f to edge.copy(alpha = 0.05f),
                1f to edge.copy(alpha = 0.52f),
            ),
        )
    }
}

@Composable
internal fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = GlassPanelShape,
    overContent: Boolean = false,
    content: @Composable () -> Unit,
) {
    val finish = LocalGlassFinish.current
    val sheen = remember(finish) {
        Brush.linearGradient(0f to finish.highlight, 0.48f to finish.tint, 1f to finish.highlight.copy(alpha = finish.highlight.alpha * 0.58f))
    }
    Surface(
        modifier = modifier.glassShadow(if (overContent) Dimens.elevationHigh else 0.dp, shape),
        shape = shape,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = glassRim(),
    ) {
        Box(Modifier.mapFrost(overContent, finish.overlay).background(sheen)) {
            content()
        }
    }
}

/** The glass tint used behind frosted controls. */
@Composable
internal fun glassOverlay(): Color = LocalGlassFinish.current.overlay
