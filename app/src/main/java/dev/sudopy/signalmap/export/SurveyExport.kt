package dev.sudopy.signalmap.export

import androidx.compose.ui.graphics.Color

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
