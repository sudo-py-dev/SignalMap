package dev.sudopy.signalmap.map

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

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
    val creditHalo = 3.dp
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
