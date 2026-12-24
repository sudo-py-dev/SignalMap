package dev.sudopy.signalmap.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

internal object Dimens {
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
    val resultButton = 72.dp
    val wideDock = 520.dp
    val appIcon = 88.dp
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
    val disabledRow = 0.6f
    val fieldFocused = 0.64f
    val fieldIdle = 0.4f
    val switchTrack = 0.24f
    val progressTrack = 0.18f
    val badge = 0.10f
    val topShade = 0.88f
    val mapTint = 0.88f
    val glassShadow = 0.24f
    val sheetOverBlur = 0.82f
    val accuracyHalo = 0.16f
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

internal val GlassSheetShape = RoundedCornerShape(topStart = Dimens.spaceXxl, topEnd = Dimens.spaceXxl)
