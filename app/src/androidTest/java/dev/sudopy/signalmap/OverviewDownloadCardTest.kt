package dev.sudopy.signalmap

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
}
