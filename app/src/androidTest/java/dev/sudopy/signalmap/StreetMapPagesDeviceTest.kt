package dev.sudopy.signalmap

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class StreetMapPagesDeviceTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun opensNumberedPreviewInsteadOfHtmlAndRendersEveryPage() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val coast = PublishedMapRegions.first { it.id == "israel-coast" }
        val archive = requireNotNull(coast.installedFile(context.filesDir.resolve("offline-maps")))
        val store = CheckStore.shared(context)
        val fixtures = listOf(
            store.save(Check(0, -1, Result.GOOD, 1, mapPoint(32.07587, 34.77145))),
            store.save(Check(0, -1, Result.WEAK, 2, mapPoint(32.07596, 34.77210))),
            store.save(Check(0, -1, Result.NO_CONTACT, 3, mapPoint(32.07590, 34.77920))),
        )
        try {
            val plan = streetMapPlan(fixtures, listOf(coast))
            assertEquals(2, plan.pages.size)
            assertEquals(3, plan.mapped)
            for ((index, page) in plan.pages.withIndex()) {
                val rendered = runBlocking(Dispatchers.Main) { renderStreetPage(context, page, archive, MapLayer.STREET, index + 1, plan.pages.size) }
                assertTrue(rendered.hasBasemap)
                assertEquals(SURVEY_IMAGE_WIDTH, rendered.map.width)
                context.cacheDir.resolve("street-map-page-${index + 1}.png").outputStream().use {
                    assertTrue(rendered.map.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
                rendered.map.recycle()
            }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                fun label(id: Int): String {
                    var value = ""
                    scenario.onActivity { value = it.getString(id) }
                    return value
                }
                val more = label(R.string.more)
                val later = label(R.string.location_later)
                rule.waitUntil(15_000L) {
                    rule.onAllNodes(hasText(later) or hasContentDescription(more)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                }
                if (rule.onAllNodes(hasText(later)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()) {
                    rule.onNodeWithText(later).performClick()
                }
                rule.onNodeWithContentDescription(more).performClick()
                rule.onNodeWithText(label(R.string.html_export)).assertDoesNotExist()
                rule.onNodeWithText(label(R.string.street_pages_export)).assertIsEnabled().performClick()
                val next = label(R.string.image_street_next)
                rule.waitUntil(25_000L) {
                    rule.onAllNodes(hasText(next) and isEnabled()).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                }
                rule.onNodeWithText(next).performClick()
                rule.onNodeWithText(label(R.string.image_street_previous)).assertIsEnabled()
            }
        } finally {
            fixtures.forEach { store.writableDatabase.delete("checks", "id = ?", arrayOf(it.id.toString())) }
        }
    }
}
