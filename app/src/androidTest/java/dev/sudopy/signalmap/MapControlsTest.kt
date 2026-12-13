package dev.sudopy.signalmap

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MapControlsTest {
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
    fun ordinaryTouchTapInvokesRecenterEveryTime() {
        var taps = 0
        rule.setContent {
            SignalMapTheme(dark = true) {
                RecenterMapButton(onTap = { taps++ })
            }
        }
        repeat(2) {
            rule.onNodeWithTag("follow-me").performTouchInput { click(center) }
        }
        rule.runOnIdle { assertEquals(2, taps) }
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
