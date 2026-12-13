package dev.sudopy.signalmap

import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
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

    @Test
    fun tappingTheMapSavesTheCheckAtThePickedPoint() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue(
            "Live Maps QA is opt-in",
            InstrumentationRegistry.getArguments().getString("signalMapVerifyLiveMap") == "true",
        )
        val context = instrumentation.targetContext
        val store = CheckStore.shared(context)
        val preferences = context.getSharedPreferences("survey_projects", 0)
        val previousSelection = preferences.getLong("selected", DEFAULT_PROJECT_ID)
        val wasStopped = preferences.getBoolean("stopped_$DEFAULT_PROJECT_ID", false)
        preferences.edit().putLong("selected", DEFAULT_PROJECT_ID).putBoolean("stopped_$DEFAULT_PROJECT_ID", false).commit()
        val before = store.history(null, 1).firstOrNull()?.id ?: 0L
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                rule.waitUntil(10_000L) {
                    rule.onAllNodes(hasTestTag("log-check") and isEnabled()).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                }
                val later = context.getString(R.string.location_later)
                if (rule.onAllNodes(hasText(later)).fetchSemanticsNodes().isNotEmpty()) {
                    rule.onNodeWithText(later).performClick()
                }
                rule.waitUntil(30_000L) {
                    rule.onAllNodes(hasTestTag("map-tiles-ready")).fetchSemanticsNodes().isNotEmpty()
                }
                rule.onNodeWithTag("map-tiles-ready").performTouchInput { click(center) }
                rule.waitUntil(5_000L) { rule.onAllNodes(hasTestTag("picked-point")).fetchSemanticsNodes().isNotEmpty() }
                rule.onNodeWithTag("log-check").performClick()
                rule.onNodeWithTag(Result.GOOD.name).performClick()
                rule.waitUntil(10_000L) { store.history(null, 1).firstOrNull()?.id?.let { it > before } == true }
                val saved = store.history(null, 1).single()
                assertTrue(saved.fix?.pickedOnMap == true)
                rule.waitUntil(5_000L) { rule.onAllNodes(hasTestTag("picked-point")).fetchSemanticsNodes().isEmpty() }
            }
        } finally {
            store.writableDatabase.delete("checks", "id > ?", arrayOf(before.toString()))
            preferences.edit().putLong("selected", previousSelection).putBoolean("stopped_$DEFAULT_PROJECT_ID", wasStopped).commit()
        }
    }
}
