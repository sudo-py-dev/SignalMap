package dev.sudopy.signalmap

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider

internal object SignalMapDimensions {
    val border = 0.5.dp
    val progressStroke = 2.dp
    val spaceXs = 4.dp
    val spaceS = 8.dp
    val spaceM = 12.dp
    val spaceL = 16.dp
    val spaceXl = 24.dp
    val spaceXxl = 32.dp
    val inlineProgress = 18.dp
    val previewProgress = 28.dp
    val statusIcon = 44.dp
    val touchTarget = 48.dp
    val primaryControl = 56.dp
    val toolbarHeight = 64.dp
    val switchWidth = 44.dp
    val switchHeight = 26.dp
    val switchThumb = 18.dp
    val selectionIcon = 20.dp
    val backdropBlur = 18.dp
}

internal val GlassPanelShape = RoundedCornerShape(SignalMapDimensions.spaceXl)
internal val GlassControlShape = RoundedCornerShape(SignalMapDimensions.spaceL)
internal val GlassActionShape = CircleShape
private val GlassSheetShape = RoundedCornerShape(topStart = SignalMapDimensions.spaceXxl, topEnd = SignalMapDimensions.spaceXxl)

private val LightColors = lightColorScheme(
    primary = Color(0xFF242528),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3D5D8),
    onPrimaryContainer = Color(0xFF17181A),
    secondaryContainer = Color(0xFFE0E1E4),
    onSecondaryContainer = Color(0xFF17181A),
    tertiary = Color(0xFF3E4349),
    surface = Color(0xFFF8F8F9),
    onSurface = Color(0xFF17181B),
    onSurfaceVariant = Color(0xFF46484F),
    surfaceContainer = Color(0xFFEFEFF1),
    surfaceContainerHigh = Color(0xFFDFE0E3),
    background = Color(0xFFECEDEF),
    outline = Color(0xFF73767B),
    error = Color(0xFF9D2937),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF2F2F4),
    onPrimary = Color(0xFF17181A),
    primaryContainer = Color(0xFF44464B),
    onPrimaryContainer = Color(0xFFF9F9FA),
    secondaryContainer = Color(0xFF393A3E),
    onSecondaryContainer = Color(0xFFECECEF),
    tertiary = Color(0xFFDADCE0),
    surface = Color(0xFF202124),
    onSurface = Color(0xFFF7F7F8),
    onSurfaceVariant = Color(0xFFD3D4D7),
    surfaceContainer = Color(0xFF27282B),
    surfaceContainerHigh = Color(0xFF3B3C40),
    background = Color(0xFF121315),
    outline = Color(0xFF97999D),
    error = Color(0xFFF3A7AF),
)

private data class GlassFinish(val highlight: Color, val tint: Color, val edge: Color, val overlay: Color)

private val LightFinish = GlassFinish(Color(0x86FFFFFF), Color(0x2ADADBDD), Color(0xF5FFFFFF), Color(0xCFF9F9FA))
private val DarkFinish = GlassFinish(Color(0x22FFFFFF), Color(0x06000000), Color(0x62FFFFFF), Color(0xC9232427))
private val LocalGlassFinish = staticCompositionLocalOf { LightFinish }
private val SurveyTypography = Typography().let {
    it.copy(titleLarge = it.titleLarge.copy(fontWeight = FontWeight.SemiBold))
}

@Composable
internal fun SignalMapTheme(dark: Boolean, content: @Composable () -> Unit) {
    val colors = if (dark) DarkColors else LightColors
    val glow = if (dark) Color(0xFF3A3B3E) else Color(0xFFFFFFFF)
    val lowerGlow = if (dark) Color(0xFF24252A) else Color(0xFFD6D8DC)
    MaterialTheme(colorScheme = colors, typography = SurveyTypography) {
        CompositionLocalProvider(
            LocalGlassFinish provides if (dark) DarkFinish else LightFinish,
            LocalContentColor provides colors.onSurface,
        ) {
            Box(
                Modifier.fillMaxSize().background(colors.background).drawWithCache {
                    val top = Brush.radialGradient(
                        listOf(glow, glow.copy(alpha = 0f)),
                        center = Offset(size.width * 0.85f, size.height * 0.08f),
                        radius = size.maxDimension * 0.62f,
                    )
                    val bottom = Brush.radialGradient(
                        listOf(lowerGlow, lowerGlow.copy(alpha = 0f)),
                        center = Offset(size.width * 0.1f, size.height * 0.9f),
                        radius = size.maxDimension * 0.55f,
                    )
                    onDrawBehind {
                        drawRect(top)
                        drawRect(bottom)
                    }
                },
            ) { content() }
        }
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
        Brush.linearGradient(0f to finish.highlight, 0.45f to finish.tint, 1f to finish.highlight.copy(alpha = 0.09f))
    }
    Surface(
        modifier = modifier,
        shape = shape,
        color = if (overContent) finish.overlay else Color.Transparent,
        shadowElevation = if (overContent) 4.dp else 0.dp,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, Brush.linearGradient(listOf(finish.edge, finish.edge.copy(alpha = 0.08f), finish.edge.copy(alpha = 0.38f)))),
    ) {
        Box(Modifier.background(sheen)) {
            content()
        }
    }
}

@Composable
internal fun GlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    overContent: Boolean = false,
    content: @Composable () -> Unit,
) {
    val finish = LocalGlassFinish.current
    val view = LocalView.current
    IconButton(
        onClick = {
            view.signalHaptic()
            onClick()
        },
        modifier = modifier.size(SignalMapDimensions.touchTarget)
            .shadow(if (overContent) 5.dp else 0.dp, CircleShape)
            .background(if (overContent) finish.overlay else finish.highlight, CircleShape)
            .background(Brush.linearGradient(listOf(finish.highlight, finish.tint)), CircleShape)
            .border(1.dp, finish.edge, CircleShape),
        enabled = enabled,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlassSheet(
    onDismiss: () -> Unit,
    expandOnOpen: Boolean = false,
    respectHorizontalInsets: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = expandOnOpen),
        shape = GlassSheetShape,
        containerColor = LocalGlassFinish.current.overlay,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f),
        windowInsets = if (respectHorizontalInsets) {
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
        } else {
            BottomSheetDefaults.windowInsets
        },
    ) {
        BlurBehindGlass()
        content()
    }
}

@Composable
internal fun GlassDialog(
    onDismiss: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            BlurBehindGlass()
            title()
        },
        text = text,
        confirmButton = confirmButton,
        shape = GlassPanelShape,
        containerColor = LocalGlassFinish.current.overlay,
    )
}

@Composable
internal fun GlassMenu(expanded: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val finish = LocalGlassFinish.current
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(surfaceContainer = finish.overlay),
        shapes = MaterialTheme.shapes.copy(extraSmall = GlassControlShape),
    ) {
        DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, content = content)
    }
}

@Composable
private fun BlurBehindGlass() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val view = LocalView.current
    val window = (view.parent as? DialogWindowProvider)?.window
    val root = view.rootView
    val manager = view.context.getSystemService(WindowManager::class.java)
    val radius = with(LocalDensity.current) { SignalMapDimensions.backdropBlur.roundToPx() }
    DisposableEffect(window, root, radius) {
        // Older Material sheets attach a popup view directly to WindowManager.
        val attributes = window?.attributes ?: root.layoutParams as? WindowManager.LayoutParams
        val flag = WindowManager.LayoutParams.FLAG_BLUR_BEHIND
        val previousRadius = attributes?.blurBehindRadius ?: 0
        val previousFlag = (attributes?.flags ?: 0) and flag
        if (attributes != null) {
            attributes.flags = attributes.flags or flag
            attributes.blurBehindRadius = radius
            if (window != null) {
                window.attributes = attributes
            } else if (root.isAttachedToWindow) {
                manager.updateViewLayout(root, attributes)
            }
        }
        onDispose {
            if (attributes != null) {
                attributes.flags = (attributes.flags and flag.inv()) or previousFlag
                attributes.blurBehindRadius = previousRadius
                if (window != null) {
                    window.attributes = attributes
                } else if (root.isAttachedToWindow) {
                    manager.updateViewLayout(root, attributes)
                }
            }
        }
    }
}

internal enum class SignalHaptic { Select, ToggleOn, ToggleOff, Confirm }

internal fun View.signalHaptic(event: SignalHaptic = SignalHaptic.Select) {
    val feedback = when (event) {
        SignalHaptic.Select -> if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CLOCK_TICK
        SignalHaptic.ToggleOn -> if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.CLOCK_TICK
        SignalHaptic.ToggleOff -> if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.TOGGLE_OFF else HapticFeedbackConstants.CLOCK_TICK
        SignalHaptic.Confirm -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
    }
    performHapticFeedback(feedback)
}

internal fun View.signalToggle(enabled: Boolean) {
    signalHaptic(if (enabled) SignalHaptic.ToggleOn else SignalHaptic.ToggleOff)
}

internal data class ResultStyle(
    val icon: ImageVector,
    val glyph: String,
    val fill: Color,
    val ink: Color,
    val darkFill: Color,
    val darkInk: Color,
)

private val GoodStyle = ResultStyle(
    Icons.Default.Check,
    "✓",
    Color(0xFFE0F3E8),
    Color(0xFF087853),
    Color(0xFF263C34),
    Color(0xFFA7E3C8),
)
private val WeakStyle = ResultStyle(
    Icons.Default.Warning,
    "△",
    Color(0xFFFFF0D6),
    Color(0xFF945700),
    Color(0xFF3B3024),
    Color(0xFFF0C98F),
)
private val NoContactStyle = ResultStyle(
    Icons.Default.Close,
    "×",
    Color(0xFFFFE8EA),
    Color(0xFFB52F38),
    Color(0xFF402B30),
    Color(0xFFFFB8C3),
)

@Composable
internal fun ResultBadge(style: ResultStyle) {
    val dark = LocalGlassFinish.current == DarkFinish
    Surface(
        shape = GlassControlShape,
        color = if (dark) style.darkFill else style.fill,
        contentColor = if (dark) style.darkInk else style.ink,
    ) {
        Box(Modifier.size(SignalMapDimensions.statusIcon), contentAlignment = Alignment.Center) {
            Icon(style.icon, contentDescription = null)
        }
    }
}

internal val Result.style: ResultStyle
    get() = when (this) {
        Result.GOOD -> GoodStyle
        Result.WEAK -> WeakStyle
        Result.NO_CONTACT -> NoContactStyle
    }
