package dev.sudopy.signalmap.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import dev.sudopy.signalmap.R

@Composable
internal fun GlassToolbar(
    title: @Composable () -> Unit,
    navigation: (@Composable () -> Unit)? = null,
    capsule: Boolean = false,
    overContent: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val bar: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = Dimens.toolbarHeight)
                .padding(horizontal = if (capsule) Dimens.spaceM else Dimens.spaceL, vertical = Dimens.spaceXs),
            horizontalArrangement = Arrangement.spacedBy(if (capsule) Dimens.spaceS else Dimens.spaceM),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            navigation?.invoke()
            Box(Modifier.weight(1f)) {
                ProvideTextStyle(MaterialTheme.typography.titleLarge, title)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    }
    if (capsule) {
        // One capsule for the whole top plane, so the picker and actions read as a single bar.
        Column(
            Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceXs),
        ) {
            GlassPanel(Modifier.fillMaxWidth(), shape = GlassActionShape, overContent = overContent) { bar() }
        }
    } else {
        Box(
            Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        ) { bar() }
    }
}

/** A thin vertical separator between grouped controls in one capsule, the same weight as [GlassDivider]. */
@Composable
internal fun GlassVerticalDivider(modifier: Modifier = Modifier) {
    Box(
        modifier.height(Dimens.spaceXl).width(Dimens.border)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = SignalMapAlpha.divider)),
    )
}

/**
 * Softly fades scrolled content where it passes under a transparent top bar,
 * instead of slicing it flat. The fade grows with the scroll, so content at rest is untouched.
 */
internal fun Modifier.topScrollFade(scrolledPx: () -> Int): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val fade = minOf(scrolledPx().toFloat(), Dimens.spaceXl.toPx())
    if (fade > 0f) {
        drawRect(
            Brush.verticalGradient(0f to Color.Transparent, fade / size.height to Color.Black, endY = size.height),
            blendMode = BlendMode.DstIn,
        )
    }
}

@Composable
internal fun GlassDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier, thickness = Dimens.border, color = MaterialTheme.colorScheme.outline.copy(alpha = SignalMapAlpha.divider))
}

/** The top bar of every screen that opens over the map. */
@Composable
internal fun GlassBackToolbar(title: String, onBack: () -> Unit, enabled: Boolean = true, actions: @Composable RowScope.() -> Unit = {}) = GlassToolbar(
    title = { Text(title, Modifier.semantics { heading() }, maxLines = 2, overflow = TextOverflow.Ellipsis) },
    navigation = {
        GlassIconButton(onClick = onBack, enabled = enabled) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back)) }
    },
    actions = actions,
)
