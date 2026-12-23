package dev.sudopy.signalmap

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider

internal object SignalMapDimensions {
    val border = 0.6.dp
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
    val switchWidth = 50.dp
    val switchHeight = 30.dp
    val switchThumb = 22.dp
    val selectionIcon = 20.dp
    val rowArrow = 24.dp
    val backdropBlur = 24.dp
    val badge = 36.dp
    val elevationLow = 2.dp
    val elevationMid = 4.dp
    val elevationHigh = 6.dp
    val dialogMaxWidth = 440.dp
    val contentMaxWidth = 560.dp
    val expandedBreakpoint = 600.dp
    val sheetMaxHeight = 520.dp
    val suggestionsMaxHeight = 240.dp
}

/** Opacity roles. Components reference these instead of inline alpha literals. */
internal object SignalMapAlpha {
    val divider = 0.45f
    val outline = 0.45f
    val disabledSurface = 0.55f
    val disabledContent = 0.45f
    val fieldFocused = 0.64f
    val fieldIdle = 0.4f
    val switchTrack = 0.24f
    val progressTrack = 0.18f
    val statePressed = 0.12f
    val stateFocused = 0.10f
    val stateHovered = 0.08f
    val badge = 0.10f
    val panel = 0.85f
    val topShade = 0.88f
    val mapTint = 0.68f
    val accuracyHalo = 0.16f
}

/** Colors and geometry for the live-map position marker and map point layers. */
internal object SignalMapMarker {
    val position = Color(0xFF007AFF)
    val outline = Color(0xFF102943)
    val car = Color(0xFF52D9D1)
    val taillight = Color(0xFFAA263F)
    val picked = Color(0xFF9868F3)
    val rim = Color.White

    // Live-map sizes by zoom (zoom to size in dp), eased linearly between stops: small enough not to cover the
    // map in the overview, full clean dots at street level.
    val dotRadius = listOf(8f to 2.5f, 12f to 4f, 15f to 6.5f, 18f to 10f)
    val dotOutline = listOf(8f to 0.75f, 12f to 1f, 16f to 2f)

    val dotRing = 9.5.dp
    val dotCore = 7.dp
    val arrowTip = 17.dp
    val arrowHalfWidth = 10.dp
    val arrowBase = 8.dp
    val arrowNotch = 4.dp
    val arrowOutline = 5.dp
    val arrowRim = 3.dp
    val carCorner = 8.dp
    val carWidth = 24.dp
    val carHeight = 36.dp
    val carShadowOffset = 2.dp
    val carOutline = 6.dp
    val carRim = 2.5.dp
    val windshieldHalfWidth = 8.dp
    val windshieldTop = 9.dp
    val windshieldWidth = 16.dp
    val windshieldHeight = 7.dp
    val windshieldCorner = 3.dp
    val rearHalfWidth = 7.dp
    val rearTop = 5.dp
    val rearWidth = 14.dp
    val rearHeight = 5.dp
    val rearCorner = 2.dp
    val lampOffsetX = 6.dp
    val headlampY = 14.dp
    val headlampRadius = 2.dp
    val taillightY = 13.dp
    val taillightRadius = 1.5.dp
}

/** Map label type and colors shared by the live map and the exported PNG. */
internal object MapLabelStyle {
    val liveStreetSize = 13f
    val livePlaceSize = 16f
    val liveHalo = 4f
    val surveyHalo = 4f
    val surveyStreetSize = 17f

    // Street pages render at 3x, so this is 72 px in the PNG: larger than the
    // old 28f at 2x (56 px), while fitting more names on one wide page.
    val surveyDetailStreetSize = 24f
    val surveyDistrictSize = 19f
    val surveyPlaceSize = 23f

    // Most main-road names added to a wide export, nearest to the checks first.
    val surveyMainRoadLimit = 12
    val haloLight = Color.White
    val haloDark = Color(0xFF19212E)
    val inkLight = Color(0xFF1F2A38)
    val inkDark = Color(0xFFF5F7FB)
}

/** Layout, color and type tokens for the exported survey PNG, in layout units (1080 x 1200 drawn at [scale]). */
internal object SurveyExport {
    val scale = 2f
    val width = 1080f
    val height = 1200f
    val margin = 56f
    val mapTop = 152f
    val mapAspect = 795f / 940f
    val mapCorner = 24f
    val gridCells = 8
    val gridStroke = 1f
    val titleSize = 40f
    val titleBaseline = 72f
    val subtitleSize = 24f
    val subtitleBaseline = 110f
    val compassRadius = 30f
    val compassInset = 16f
    val compassLetterSize = 20f
    val compassLetterShift = 7f
    val compassLetterLift = 8f
    val compassArrowTop = -2f
    val compassArrowHalf = 10f
    val compassArrowBottom = 20f
    val compassArrowNotch = 15f
    val dotRadius = 7f
    val dotOutline = 2f
    val dotShadowBlur = 4f
    val dotShadowDrop = 1.5f
    val glyphRatio = 1.3f
    val annotationSize = 18f
    val annotationHeight = 30f
    val annotationPadding = 10f
    val annotationGap = 16f
    val annotationInset = 12f
    val annotationCorner = 8f
    val annotationStack = 34f
    val fallbackX = 0.117f
    val fallbackSpanX = 0.766f
    val fallbackY = 0.094f
    val fallbackSpanY = 0.818f
    val legendDot = 11f
    val legendGap = 10f
    val legendSpacing = 40f
    val legendSize = 24f
    val legendCenterY = 1040f
    val footnoteSize = 18f
    val noteBaseline = 1112f
    val creditBaseline = 1148f
    val paper = Color.White
    val ink = Color(0xFF172534)
    val soft = Color(0xFF415268)
    val mapFallback = Color(0xFFF2F6F9)
    val grid = Color(0x4B8BA1B6)
    val compassFill = Color(0xFFF1F4F8)
    val dotRing = Color.White
    val dotShadow = Color(0x550F2034)
    val annotationFill = Color(0xF2FFFFFF)

    // Full-bleed street pages carry no title or legend; only this small
    // translucent credit chip sits over a map corner.
    val streetCreditSize = 11f
    val streetCreditPadding = 8f
    val streetCreditInset = 12f
    val streetCreditCorner = 8f
    val streetCreditFill = Color(0xB3FFFFFF)
    val streetCreditFillDark = Color(0xB319212E)
    val streetCreditInkDark = Color.White

    // Weak-spot layers, in the same 1080-wide layout units.
    val coverageCell = 6f
    val coverageMinRadius = 36f
    val coverageMaxRadius = 140f
    val coverageAlpha = 0.5f
    val routeStroke = 5f
    val routeCasing = 3f
    val routeMaxGapMs = 10 * 60_000L
    val weakAreaPadding = 14f
    val weakAreaStroke = 3f
    val weakAreaDash = 10f
}

/** Glass control surfaces and the success role used by switches. */
internal object SignalMapGlassFill {
    val success = Color(0xFF248950)
    val thumb = Color.White
    val buttonDark = listOf(Color(0x40FFFFFF), Color(0x1FFFFFFF), Color(0x28FFFFFF))
    val buttonLight = listOf(Color(0xEDFFFFFF), Color(0xA6FFFFFF), Color(0xD2FFFFFF))
}

internal val GlassPanelShape = RoundedCornerShape(28.dp)
internal val GlassControlShape = RoundedCornerShape(20.dp)
internal val GlassActionShape = CircleShape
private val GlassSheetShape = RoundedCornerShape(topStart = SignalMapDimensions.spaceXxl, topEnd = SignalMapDimensions.spaceXxl)

private val LightColors = lightColorScheme(
    primary = Color(0xFF242528),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3D5D8),
    onPrimaryContainer = Color(0xFF17181A),
    secondaryContainer = Color(0xFFE0E1E4),
    onSecondaryContainer = Color(0xFF17181A),
    tertiary = Color(0xFF1261BE),
    surface = Color(0xFFF8F8F9),
    onSurface = Color(0xFF17181B),
    onSurfaceVariant = Color(0xFF46484F),
    surfaceContainer = Color(0xFFEFEFF1),
    surfaceContainerHigh = Color(0xFFDFE0E3),
    background = Color(0xFFE8E9ED),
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
    tertiary = Color(0xFF81BBFF),
    surface = Color(0xFF202124),
    onSurface = Color(0xFFF7F7F8),
    onSurfaceVariant = Color(0xFFD3D4D7),
    surfaceContainer = Color(0xFF27282B),
    surfaceContainerHigh = Color(0xFF3B3C40),
    background = Color(0xFF0B0B0D),
    outline = Color(0xFF97999D),
    error = Color(0xFFF3A7AF),
)

private data class GlassFinish(val highlight: Color, val tint: Color, val edge: Color, val overlay: Color)

private val LightFinish = GlassFinish(Color(0xC2FFFFFF), Color(0x56FFFFFF), Color.White, Color(0xCFF8F8FA))
private val DarkFinish = GlassFinish(Color(0x30FFFFFF), Color(0x0FFFFFFF), Color(0x78FFFFFF), Color(0xD11C1C1E))
private val LocalGlassFinish = staticCompositionLocalOf { LightFinish }
private val SurveyTypography = Typography().let {
    it.copy(
        titleLarge = it.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = it.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = it.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

@Composable
internal fun SignalMapTheme(dark: Boolean, content: @Composable () -> Unit) {
    val colors = if (dark) DarkColors else LightColors
    val glow = if (dark) Color(0xFF343942) else Color(0xFFC8D6E6)
    val lowerGlow = if (dark) Color(0xFF292629) else Color(0xFFE1DCD7)
    MaterialTheme(colorScheme = colors, typography = SurveyTypography) {
        CompositionLocalProvider(
            LocalMapGlass provides remember { MapGlass() },
            LocalGlassFinish provides if (dark) DarkFinish else LightFinish,
            LocalContentColor provides colors.onSurface,
        ) {
            Box(
                Modifier.fillMaxSize().background(colors.background).drawWithCache {
                    val top = Brush.radialGradient(
                        listOf(glow, glow.copy(alpha = 0f)),
                        center = Offset(size.width * 0.92f, size.height * 0.03f),
                        radius = size.maxDimension * 0.54f,
                    )
                    val bottom = Brush.radialGradient(
                        listOf(lowerGlow, lowerGlow.copy(alpha = 0f)),
                        center = Offset(size.width * 0.08f, size.height * 0.77f),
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
        modifier = modifier,
        shape = shape,
        color = Color.Transparent,
        shadowElevation = if (overContent) 6.dp else 0.dp,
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
        modifier = modifier.size(SignalMapDimensions.touchTarget)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlassSheet(
    onDismiss: () -> Unit,
    expandOnOpen: Boolean = false,
    respectHorizontalInsets: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        // No grab bar: it is visual noise. Swipe down, tapping outside and back still close the sheet.
        dragHandle = null,
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = expandOnOpen),
        shape = GlassSheetShape,
        containerColor = LocalGlassFinish.current.overlay,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.22f),
        contentWindowInsets = {
            if (respectHorizontalInsets) {
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            } else {
                BottomSheetDefaults.windowInsets
            }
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
        modifier = Modifier.border(glassRim(), GlassPanelShape),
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
internal fun GlassMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    MaterialTheme(
        // The popup owns the rounded surface; do not draw a separate border on its content.
        // Menus are solid so map lines never run behind their text.
        colorScheme = colors.copy(
            surface = colors.surfaceContainer,
            surfaceTint = Color.Transparent,
        ),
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
    Icons.Outlined.Check,
    "✓",
    Color(0xFFE0F3E8),
    Color(0xFF087853),
    Color(0xFF263C34),
    Color(0xFFA7E3C8),
)
private val MediumStyle = ResultStyle(
    Icons.Outlined.Remove,
    "−",
    Color(0xFFE5EFFB),
    Color(0xFF245990),
    Color(0xFF28394C),
    Color(0xFFB8D9FA),
)
private val WeakStyle = ResultStyle(
    Icons.Outlined.WarningAmber,
    "△",
    Color(0xFFFFF0D6),
    Color(0xFF945700),
    Color(0xFF3B3024),
    Color(0xFFF0C98F),
)
private val NoContactStyle = ResultStyle(
    Icons.Outlined.Close,
    "×",
    Color(0xFFFFE8EA),
    Color(0xFFB52F38),
    Color(0xFF402B30),
    Color(0xFFFFB8C3),
)

/** The colored result mark. The same colors and icons everywhere a result is shown or chosen. */
@Composable
internal fun ResultBadge(style: ResultStyle, size: Dp = SignalMapDimensions.statusIcon) {
    val dark = LocalGlassFinish.current == DarkFinish
    Surface(
        shape = GlassControlShape,
        color = if (dark) style.darkFill else style.fill,
        contentColor = if (dark) style.darkInk else style.ink,
    ) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Icon(style.icon, contentDescription = null)
        }
    }
}

internal val Result.style: ResultStyle
    get() = when (this) {
        Result.GOOD -> GoodStyle
        Result.MEDIUM -> MediumStyle
        Result.WEAK -> WeakStyle
        Result.NO_CONTACT -> NoContactStyle
    }
