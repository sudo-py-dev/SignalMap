package dev.sudopy.signalmap.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
internal fun GlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    overContent: Boolean = false,
    framed: Boolean = true,
    content: @Composable () -> Unit,
) {
    val finish = LocalGlassFinish.current
    val view = LocalView.current
    val source = remember { MutableInteractionSource() }
    IconButton(
        interactionSource = source,
        onClick = {
            view.signalHaptic()
            onClick()
        },
        modifier = modifier.size(Dimens.touchTarget)
            .glassPress(source)
            .clip(CircleShape)
            // Inside a glass capsule (a rail, the top bar, a search field) the capsule is the frame.
            .then(
                if (framed) {
                    Modifier
                        .shadow(if (overContent) 5.dp else 0.dp, CircleShape)
                        .mapFrost(overContent, finish.overlay)
                        .background(Brush.linearGradient(listOf(finish.highlight, finish.tint)), CircleShape)
                        .border(glassRim(), CircleShape)
                } else {
                    Modifier
                },
            ),
        enabled = enabled,
        content = content,
    )
}

@Composable
internal fun GlassAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = Dimens.primaryControl,
    overContent: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val dark = colors.background.luminance() < 0.5f
    val fill = if (dark) SignalMapGlassFill.buttonDark else SignalMapGlassFill.buttonLight
    Button(
        onClick = onClick,
        interactionSource = source,
        modifier = modifier.heightIn(min = height)
            .glassPress(source)
            .shadow(if (enabled) Dimens.elevationMid else 0.dp, GlassActionShape)
            // Over the map, frost the backdrop like the round map buttons so lines never run behind the label.
            .clip(GlassActionShape)
            .mapFrost(overContent, glassOverlay())
            .background(Brush.linearGradient(fill), GlassActionShape),
        enabled = enabled,
        shape = GlassActionShape,
        border = glassRim(),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = colors.onSurface,
            disabledContainerColor = colors.surface.copy(alpha = SignalMapAlpha.disabledSurface),
            disabledContentColor = colors.onSurface.copy(alpha = SignalMapAlpha.disabledContent),
        ),
        content = content,
    )
}

/** The strongest button, for a screen with a single next step. */
@Composable
internal fun SolidAction(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        interactionSource = source,
        modifier = modifier.heightIn(min = Dimens.primaryControl).glassPress(source),
        enabled = enabled,
        shape = GlassActionShape,
        elevation = ButtonDefaults.buttonElevation(defaultElevation = Dimens.elevationMid),
        content = content,
    )
}

/** The secondary button: clearly a button, same height and shape as [GlassAction], with less weight. */
@Composable
internal fun GlassOutlinedAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = Dimens.primaryControl,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick,
        interactionSource = source,
        modifier = modifier.heightIn(min = height).glassPress(source),
        enabled = enabled,
        shape = GlassActionShape,
        border = BorderStroke(Dimens.border * 2, colors.outline.copy(alpha = SignalMapAlpha.outline * 2)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSurface),
        content = content,
    )
}

@Composable
internal fun GlassTextAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = Dimens.touchTarget),
        enabled = enabled,
        shape = GlassActionShape,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        content = content,
    )
}
