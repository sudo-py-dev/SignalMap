package dev.sudopy.signalmap

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class OverviewDownloadCardTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun downloadCardDoesNotCoverMapCenter() {
        rule.setContent {
            SignalMapTheme(dark = true) {
                Box(Modifier.fillMaxSize().testTag("test-map")) {
                    OfflineOverviewDownloadCard(onDownload = {}, downloading = false, failed = false)
                }
            }
        }
        val map = rule.onNodeWithTag("test-map").fetchSemanticsNode().boundsInRoot
        val card = rule.onNodeWithTag("offline-overview-download").fetchSemanticsNode().boundsInRoot
        assertTrue(card.top > map.center.y)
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
}
