package dev.sudopy.signalmap

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class MapsIntegrationTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    @Test
    fun authorizedAndroidKeyLoadsLiveTiles() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue(
            "Live Maps QA is opt-in",
            InstrumentationRegistry.getArguments().getString("signalMapVerifyLiveMap") == "true",
        )
        assertTrue("Build SignalMap with a restricted Android Maps key", BuildConfig.HAS_MAPS_KEY)
        ActivityScenario.launch(MainActivity::class.java).use {
            rule.waitUntil(10_000L) {
                rule.onAllNodes(hasTestTag("log-check")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            }
            val later = instrumentation.targetContext.getString(R.string.location_later)
            if (rule.onAllNodes(hasText(later)).fetchSemanticsNodes().isNotEmpty()) {
                rule.onNodeWithText(later).performClick()
            }
            rule.waitUntil(30_000L) {
                rule.onAllNodes(hasTestTag("map-tiles-ready")).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }
}
