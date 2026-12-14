package dev.sudopy.signalmap

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test

class PickedPointContrastTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun darkHebrewSelectionStaysReadableOverStreetMapAndClears() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun label(id: Int): String {
                var text = ""
                scenario.onActivity { text = it.getString(id) }
                return text
            }
            rule.waitUntil(15_000) { rule.onAllNodes(hasTestTag("log-check")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
            val later = label(R.string.location_later)
            if (rule.onAllNodes(hasText(later)).fetchSemanticsNodes().isNotEmpty()) rule.onNodeWithText(later).performClick()
            rule.onNodeWithContentDescription(label(R.string.more)).performClick()
            rule.onNodeWithText(label(R.string.settings)).performClick()
            rule.onNodeWithText(label(R.string.app_language)).performClick()
            rule.onNodeWithText(label(R.string.hebrew)).performClick()
            rule.waitUntil(15_000) { rule.onAllNodes(hasText("הגדרות")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
            scenario.onActivity { check(it.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL) }
            rule.onNodeWithText(label(R.string.dark)).performClick()
            rule.onNodeWithText(label(R.string.osm_default_layer)).performClick()
            rule.onNodeWithText(label(R.string.osm_layer_street)).performClick()
            rule.onNodeWithContentDescription(label(R.string.back)).performClick()
            rule.waitUntil(25_000) { rule.onAllNodes(hasTestTag("map-tiles-ready")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
            rule.onNodeWithTag("map-tiles-ready").performTouchInput { click(center) }
            rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("picked-point")).fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText(label(R.string.map_point_picked)).assertIsDisplayed()
            rule.onNodeWithText(label(R.string.map_use_my_location)).assertIsDisplayed()
            capture("picked-point-he")
            rule.onNodeWithText(label(R.string.map_use_my_location)).performClick()
            rule.onNodeWithTag("picked-point").assertDoesNotExist()
            capture("picked-point-cleared-he")
        }
    }

    private fun capture(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        rule.waitForIdle()
        instrumentation.waitForIdleSync()
        SystemClock.sleep(550)
        val image = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            instrumentation.targetContext.cacheDir.resolve("$name.png").outputStream().use {
                check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            image.recycle()
        }
    }
}
