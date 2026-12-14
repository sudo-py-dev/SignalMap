package dev.sudopy.signalmap

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MapControlsTest {
    @Test fun coverageFollowsLiveMapLayerSelection() {
        val enabled = mutableStateOf(false)
        val checks = listOf(
            Check(1, 1, Result.GOOD, 0, mapPoint(32.81, 34.993)),
            Check(2, 1, Result.WEAK, 0, mapPoint(32.811, 34.994)),
        )
        val camera = org.maplibre.android.camera.CameraPosition.Builder()
            .target(org.maplibre.android.geometry.LatLng(32.81, 34.993)).zoom(15.0).build()
        rule.setContent {
            SignalMapTheme(dark = false) {
                OfflineFieldMap(
                    null, MapLayer.STREET, checks, null, null, null, false, 0,
                    onPan = {}, onPick = { _, _ -> }, onLoaded = {}, onSavedPoint = {}, onClearPick = {},
                    initialCamera = camera, showCoverage = enabled.value,
                )
            }
        }
        rule.onNodeWithTag("coverage-ready").assertDoesNotExist()
        rule.runOnIdle { enabled.value = true }
        rule.waitUntil(15000) { rule.onAllNodes(hasTestTag("coverage-ready")).fetchSemanticsNodes().isNotEmpty() }
        rule.runOnIdle { enabled.value = false }
        rule.onNodeWithTag("coverage-ready").assertDoesNotExist()
    }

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
