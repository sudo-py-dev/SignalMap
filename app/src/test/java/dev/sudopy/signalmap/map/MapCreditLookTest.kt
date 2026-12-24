package dev.sudopy.signalmap.map

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.sudopy.signalmap.ui.SignalMapTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The credit is part of the map, like a street name. It must not look like a button. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class MapCreditLookTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun creditHasNoPanelBehindIt() {
        val pixels = draw(MapLayer.STREET, darkTheme = false)
        val map = pixels.count { it == LAND.toArgb() }
        assertTrue("Only ${map * 100 / pixels.size}% of the map is left around the credit", map > pixels.size / 2)
    }

    @Test fun creditIsDarkOnALightMapEvenInDarkMode() {
        assertTrue(draw(MapLayer.STREET, darkTheme = true).any { it == MapLabelStyle.inkLight.toArgb() })
    }

    @Test fun creditIsLightOnADarkMapEvenInLightMode() {
        assertTrue(draw(MapLayer.DARK, darkTheme = false).any { it == MapLabelStyle.inkDark.toArgb() })
    }

    private fun draw(layer: MapLayer, darkTheme: Boolean): List<Int> {
        rule.setContent {
            SignalMapTheme(dark = darkTheme) { Box(Modifier.fillMaxSize().background(LAND)) { LiveMapAttribution(layer) } }
        }
        rule.waitForIdle()
        val place = rule.onNodeWithTag("live-map-attribution").fetchSemanticsNode()
        val screen: Bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        val (left, top) = place.positionInWindow
        return (0 until place.size.height).flatMap { y -> (0 until place.size.width).map { x -> screen.getPixel(left.toInt() + x, top.toInt() + y) } }
    }

    private companion object {
        val LAND = Color(0xFF80B0A0)
    }
}
