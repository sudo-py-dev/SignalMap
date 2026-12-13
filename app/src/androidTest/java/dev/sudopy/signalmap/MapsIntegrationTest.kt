package dev.sudopy.signalmap

import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class MapsIntegrationTest {
    @Test
    fun downloadsAndVerifiesCoastPack() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("signalMapDownloadQa") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(context.packageName.endsWith(".glassqa"))
        val region = PublishedMapRegions.single { it.id == "israel-coast" }
        val directory = context.filesDir.resolve("offline-maps")
        assumeTrue(region.installedFile(directory) == null)
        ActivityScenario.launch(MainActivity::class.java).use {
            rule.waitUntil(10000) {
                rule.onAllNodes(hasTestTag("offline-maps")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            }
            rule.onNodeWithTag("offline-maps").performClick()
            rule.onNodeWithTag("region-action-israel-coast").performScrollTo().performClick()
            rule.waitUntil(90000) { region.installedFile(directory) != null }
        }
    }

    @Test
    fun rendersLabeledSurvey() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("signalMapVerifyOfflineMap") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val archive = requireNotNull(PublishedMapRegions.first().installedFile(context.filesDir.resolve("offline-maps")))
        val checks = Result.entries.mapIndexed { index, result ->
            Check(index.toLong(), 1, result, 0, mapPoint(32.810 + index * 0.0015, 34.993 + index * 0.002))
        }
        val map = runBlocking(Dispatchers.Main) { snapshotSurveyBasemap(context, archive, MapLayer.STREET, checks) }
        requireNotNull(map)
        assertTrue(map.points.size == 3)
        val image = renderSurveyImage(context, checks, ImageLayers(grid = false), map)
        context.cacheDir.resolve("qa-survey.png").outputStream().use {
            assertTrue(image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @get:Rule
    val rule = createEmptyComposeRule()

    @Test
    fun installedOfflinePackLoadsTiles() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue(
            "Offline map rendering QA is opt-in; install the verified pack first",
            InstrumentationRegistry.getArguments().getString("signalMapVerifyOfflineMap") == "true",
        )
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
            "Offline map rendering QA is opt-in; install the verified pack first",
            InstrumentationRegistry.getArguments().getString("signalMapVerifyOfflineMap") == "true",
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
