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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import com.google.android.gms.maps.model.BitmapDescriptorFactory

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
    val previewHeight = 220.dp
    val backdropBlur = 18.dp
}

internal val GlassPanelShape = RoundedCornerShape(SignalMapDimensions.spaceXl)
internal val GlassControlShape = RoundedCornerShape(SignalMapDimensions.spaceL)
internal val GlassActionShape = CircleShape
private val GlassSheetShape = RoundedCornerShape(topStart = SignalMapDimensions.spaceXxl, topEnd = SignalMapDimensions.spaceXxl)

private val LightColors = lightColorScheme(
    primary = Color(0xFF2A2928),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE2E3E6),
    onPrimaryContainer = Color(0xFF242528),
    tertiary = Color(0xFF326F61),
    surface = Color(0xFFF3F1EF),
    onSurface = Color(0xFF292726),
    onSurfaceVariant = Color(0xFF575350),
    surfaceContainer = Color(0xFFECE9E6),
    surfaceContainerHigh = Color(0xFFE8E5E2),
    background = Color(0xFFFAF9F8),
    outline = Color(0xFF79736F),
    error = Color(0xFF9D2937),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF1F1F2),
    onPrimary = Color(0xFF1E1F21),
    primaryContainer = Color(0xFF353638),
    onPrimaryContainer = Color(0xFFF4F4F5),
    tertiary = Color(0xFF82B5A8),
    surface = Color(0xFF1C1C1E),
    onSurface = Color(0xFFF4F4F5),
    onSurfaceVariant = Color(0xFFB9BABE),
    surfaceContainer = Color(0xFF222224),
    surfaceContainerHigh = Color(0xFF2C2C2E),
    background = Color.Black,
    outline = Color(0xFF898A90),
    error = Color(0xFFF3A7AF),
)

private data class GlassFinish(val highlight: Color, val tint: Color, val edge: Color, val overlay: Color)

private val LightFinish = GlassFinish(Color(0xE5FFFFFF), Color(0xB3F3F1EF), Color(0x33726760), Color(0xECFCFBFA))
private val DarkFinish = GlassFinish(Color(0x1BFFFFFF), Color(0x18FFFFFF), Color(0x29FFFFFF), Color(0xE62E2E30))
private val LocalGlassFinish = staticCompositionLocalOf { LightFinish }
private val SurveyTypography = Typography().let {
    it.copy(titleLarge = it.titleLarge.copy(fontWeight = FontWeight.SemiBold))
}

@Composable
internal fun SignalMapTheme(dark: Boolean, content: @Composable () -> Unit) {
    val colors = if (dark) DarkColors else LightColors
    val glow = if (dark) Color(0xFF070708) else Color.White
    val lowerGlow = if (dark) Color(0xFF040405) else Color(0xFFEEECE9)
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
    val sheen = remember(finish) { Brush.verticalGradient(listOf(finish.highlight, finish.tint)) }
    Surface(
        modifier = modifier,
        shape = shape,
        color = if (overContent) finish.overlay else Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(SignalMapDimensions.border, finish.edge),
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
            .background(if (overContent) finish.overlay else finish.highlight, CircleShape)
            .border(SignalMapDimensions.border, finish.edge, CircleShape),
        enabled = enabled,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlassSheet(
    onDismiss: () -> Unit,
    expandOnOpen: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = expandOnOpen),
        shape = GlassSheetShape,
        containerColor = LocalGlassFinish.current.overlay,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f),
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
internal fun GlassMenuItem(
    text: @Composable () -> Unit,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    val view = LocalView.current
    DropdownMenuItem(text = text, onClick = {
        view.signalHaptic()
        onClick()
    }, enabled = enabled, leadingIcon = { Icon(icon, contentDescription = null) })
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
    val mapHue: Float,
)

private val GoodStyle = ResultStyle(
    Icons.Default.Check,
    "✓",
    Color(0xFFE0F3E8),
    Color(0xFF087853),
    Color(0xFF263C34),
    Color(0xFFA7E3C8),
    BitmapDescriptorFactory.HUE_GREEN,
)
private val WeakStyle = ResultStyle(
    Icons.Default.Warning,
    "△",
    Color(0xFFFFF0D6),
    Color(0xFF945700),
    Color(0xFF3B3024),
    Color(0xFFF0C98F),
    BitmapDescriptorFactory.HUE_ORANGE,
)
private val NoContactStyle = ResultStyle(
    Icons.Default.Close,
    "×",
    Color(0xFFFFE8EA),
    Color(0xFFB52F38),
    Color(0xFF402B30),
    Color(0xFFFFB8C3),
    BitmapDescriptorFactory.HUE_RED,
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
