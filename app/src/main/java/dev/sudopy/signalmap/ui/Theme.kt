package dev.sudopy.signalmap.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight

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
    inverseSurface = Color(0xFF2B2C30),
    inverseOnSurface = Color(0xFFF4F4F6),
    inversePrimary = Color(0xFF8FC3FF),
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
    inverseSurface = Color(0xFFE6E7EA),
    inverseOnSurface = Color(0xFF1B1C1F),
    inversePrimary = Color(0xFF0F55A6),
)

internal data class GlassFinish(val highlight: Color, val tint: Color, val edge: Color, val overlay: Color)

private val LightFinish = GlassFinish(Color(0xC2FFFFFF), Color(0x56FFFFFF), Color.White, Color(0xF7F8F8FA))

internal val DarkFinish = GlassFinish(Color(0x30FFFFFF), Color(0x0FFFFFFF), Color(0x78FFFFFF), Color(0xF71C1C1E))

internal val LocalGlassFinish = staticCompositionLocalOf { LightFinish }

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
