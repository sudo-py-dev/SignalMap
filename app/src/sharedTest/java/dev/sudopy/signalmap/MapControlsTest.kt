package dev.sudopy.signalmap

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.sudopy.signalmap.home.HomeBottomBar
import dev.sudopy.signalmap.home.RecenterMapButton
import dev.sudopy.signalmap.offline.OfflineMapsBar
import dev.sudopy.signalmap.ui.GlassPanel
import dev.sudopy.signalmap.ui.SignalMapTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MapControlsTest {
    @Test
    fun downloadShowsRegionAndLocalizedProgressWithoutMovingTheButton() {
        val progress = mutableStateOf(0)
        var taps = 0
        lateinit var percent: java.text.NumberFormat
        rule.setContent {
            percent = java.text.NumberFormat.getPercentInstance(LocalConfiguration.current.locales[0])
            SignalMapTheme(dark = true) {
                OfflineMapsBar(onOpen = { taps++ }, downloadingRegion = "מישור החוף", progress = progress.value, status = "מוריד…")
            }
        }
        val button = rule.onNodeWithTag("offline-maps")
        val bounds = button.assertTextContains("מישור החוף").fetchSemanticsNode().boundsInRoot
        for (value in listOf(37, 99)) {
            rule.runOnIdle { progress.value = value }
            button.assertTextContains(percent.format(value / 100.0))
            assertEquals(bounds, button.fetchSemanticsNode().boundsInRoot)
        }
        button.performTouchInput { click(center) }
        rule.runOnIdle { assertEquals(1, taps) }
    }

    @Test
    fun tappingGlassDoesNotPickThePointBelowIt() {
        var picks = 0
        rule.setContent {
            SignalMapTheme(dark = false) {
                Box(Modifier.fillMaxSize().clickable { picks++ }.testTag("map"))
                GlassPanel(Modifier.testTag("dock"), overContent = true) {
                    Box(Modifier.size(120.dp))
                }
            }
        }
        rule.onNodeWithTag("dock").performTouchInput { click(center) }
        rule.runOnIdle { assertEquals(0, picks) }
        rule.onNodeWithTag("map").performTouchInput { click(center) }
        rule.runOnIdle { assertEquals(1, picks) }
    }

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun offlineMapsIsAnObviousActionAwayFromTheMapCenter() {
        var taps = 0
        rule.setContent {
            SignalMapTheme(dark = true) {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).testTag("test-map"))
                    OfflineMapsBar(onOpen = { taps++ })
                }
            }
        }
        val map = rule.onNodeWithTag("test-map").fetchSemanticsNode().boundsInRoot
        val button = rule.onNodeWithTag("offline-maps")
        assertTrue(button.fetchSemanticsNode().boundsInRoot.top >= map.bottom)
        button.performTouchInput { click(center) }
        rule.runOnIdle { assertEquals(1, taps) }
    }

    @Test
    fun wideScreenBottomControlsStayInSeparateColumns() {
        rule.setContent {
            val compactHeight = Configuration(LocalConfiguration.current).apply { screenHeightDp = 360 }
            CompositionLocalProvider(LocalConfiguration provides compactHeight) {
                Box(Modifier.requiredWidth(700.dp)) {
                    HomeBottomBar(
                        offlineMaps = { Box(Modifier.size(100.dp, 48.dp).testTag("wide-offline")) },
                        dock = { Box(Modifier.size(100.dp, 48.dp).testTag("wide-check")) },
                    )
                }
            }
        }
        val offline = rule.onNodeWithTag("wide-offline").fetchSemanticsNode()
        val check = rule.onNodeWithTag("wide-check").fetchSemanticsNode()
        assertTrue(kotlin.math.abs(offline.positionInRoot.y - check.positionInRoot.y) < offline.size.height)
        assertTrue(kotlin.math.abs(offline.positionInRoot.x - check.positionInRoot.x) >= offline.size.width)
    }

    @Test
    fun locationButtonTogglesFollowingAndUpdatesItsAccessibleAction() {
        val following = mutableStateOf(false)
        lateinit var followLabel: String
        lateinit var stopLabel: String
        rule.setContent {
            followLabel = stringResource(R.string.map_recenter)
            stopLabel = stringResource(R.string.map_stop_following)
            SignalMapTheme(dark = true) {
                RecenterMapButton(
                    following = following.value,
                    onFollow = { following.value = true },
                    onUnfollow = { following.value = false },
                )
            }
        }
        val button = rule.onNodeWithTag("follow-me")
        button.assertContentDescriptionEquals(followLabel).performTouchInput { click(center) }
        button.assertContentDescriptionEquals(stopLabel).performTouchInput { click(center) }
        button.assertContentDescriptionEquals(followLabel)
    }

    @Test
    fun suggestedRegionStartsDirectActionWithOneTap() {
        var openCount = 0
        var directCount = 0
        rule.setContent {
            SignalMapTheme(dark = true) {
                OfflineMapsBar(onOpen = { openCount++ }, shortcutLabel = "Download Northern Israel", onShortcut = { directCount++ })
            }
        }
        rule.onNodeWithTag("offline-map-shortcut").performTouchInput { click(center) }
        rule.runOnIdle {
            assertEquals(1, directCount)
            assertEquals(0, openCount)
        }
    }
}
