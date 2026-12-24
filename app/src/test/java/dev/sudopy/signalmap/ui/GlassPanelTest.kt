package dev.sudopy.signalmap.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** Nothing behind the glass may disturb what is on it: no square from a shadow, no street names from the map. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class GlassPanelTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun darkPanelHasNoSquareInside() = assertSmoothInside(dark = true) { GlassPanel(overContent = true) { Box(Modifier.size(WIDTH, HEIGHT)) } }

    @Test fun lightPanelHasNoSquareInside() = assertSmoothInside(dark = false) { GlassPanel(overContent = true) { Box(Modifier.size(WIDTH, HEIGHT)) } }

    @Test fun darkButtonHasNoSquareInside() = assertSmoothInside(dark = true) { GlassAction({}, Modifier.size(WIDTH, HEIGHT)) {} }

    @Test fun lightButtonHasNoSquareInside() = assertSmoothInside(dark = false) { GlassAction({}, Modifier.size(WIDTH, HEIGHT)) {} }

    @Test fun panelStillHasAShadowAroundIt() {
        val row = drawRows(dark = false) { GlassPanel(overContent = true) { Box(Modifier.size(WIDTH, HEIGHT)) } }.first
        assertTrue("No shadow beside the panel: ${row.take(px(START)).takeLast(12)}", row[px(START) - 3] < row[0] - 3)
    }

    @Test fun darkPanelHidesStreetNames() = assertHidesTheMap(dark = true)

    @Test fun lightPanelHidesStreetNames() = assertHidesTheMap(dark = false)

    /** Half of the map behind the panel is black and half is white, like a street name on a light map. */
    private fun assertHidesTheMap(dark: Boolean) {
        val map = Brush.horizontalGradient(0f to Color.Black, 0.5f to Color.Black, 0.5f to Color.White, 1f to Color.White)
        val across = drawRows(dark, map) { GlassPanel(overContent = true) { Box(Modifier.size(WIDTH, HEIGHT)) } }.first
        val inside = across.subList(px(START + 20), px(START + 280))
        val jump = inside.windowed(5).maxOf { abs(it.last() - it.first()) }
        assertTrue("The map shows through the glass by $jump", jump <= 10)
    }

    /** Walks through the middle, across and down. Smooth glass never jumps between two neighbours. */
    private fun assertSmoothInside(dark: Boolean, glass: @Composable () -> Unit) {
        val (across, down) = drawRows(dark, glass = glass)
        val rim = px(3)
        val lines = listOf(across.subList(px(START) + rim, px(START + 300) - rim), down.subList(px(START) + rim, px(START + 120) - rim))
        lines.forEach { line ->
            val jump = line.windowed(5).maxOf { abs(it.last() - it.first()) }
            assertTrue("The glass jumps by $jump", jump <= 2)
        }
    }

    private fun drawRows(dark: Boolean, map: Brush = SolidColor(Color.White), glass: @Composable () -> Unit): Pair<List<Int>, List<Int>> {
        rule.setContent {
            SignalMapTheme(dark = dark) { Box(Modifier.fillMaxSize().background(map).padding(START.dp)) { glass() } }
        }
        rule.waitForIdle()
        val screen = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        fun green(x: Int, y: Int) = (screen.getPixel(x, y) shr 8) and 255
        val middle = IntArray(2).also(rule.activity.findViewById<android.view.View>(android.R.id.content)::getLocationInWindow)
        return List(px(START + 330)) { green(middle[0] + it, middle[1] + px(START + 60)) } to
            List(px(START + 150)) { green(middle[0] + px(START + 150), middle[1] + it) }
    }

    private fun px(dp: Int) = (dp * rule.activity.resources.displayMetrics.density).toInt()

    private companion object {
        const val START = 40
        val WIDTH = 300.dp
        val HEIGHT = 120.dp
    }
}
