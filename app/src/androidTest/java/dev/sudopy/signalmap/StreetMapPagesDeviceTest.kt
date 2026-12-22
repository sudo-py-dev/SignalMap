package dev.sudopy.signalmap

import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
            store.save(Check(0, -1, Result.NO_CONTACT, 3, mapPoint(32.07550, 34.85000))),
        )
        try {
            val plan = streetMapPlan(fixtures, listOf(coast))
            assertEquals(2, plan.pages.size)
            assertEquals(3, plan.mapped)
            assertEquals(listOf(2, 1), plan.pages.map { it.rows.size })
            assertTrue(plan.pages[0].viewport.east < plan.pages[1].viewport.west)
            assertTrue(plan.pages.all { it.viewport.east - it.viewport.west < 0.002 })
            val combinedFile = context.cacheDir.resolve("street-map-combined.png")
            val samples = mutableListOf<List<Int>>()
            val positions = listOf(0 to 0, 700 to 500, 1100 to 1100, 1200 to 1500, 1500 to 2000)
            combinedFile.outputStream().buffered().use { output ->
                StreetMapStackPng(output, plan.pages.size).use { stack ->
                    for ((index, page) in plan.pages.withIndex()) {
                        val rendered = runBlocking(Dispatchers.Main) { renderStreetPage(context, page, archive, MapLayer.STREET, index + 1, plan.pages.size) }
                        try {
                            assertTrue(rendered.hasBasemap)
                            assertEquals(STREET_MAP_IMAGE_WIDTH, rendered.map.width)
                            assertEquals(STREET_MAP_IMAGE_HEIGHT, rendered.map.height)
                            context.cacheDir.resolve("street-map-page-${index + 1}.png").outputStream().use {
                                assertTrue(rendered.map.compress(Bitmap.CompressFormat.PNG, 100, it))
                            }
                            samples.add(positions.map { (x, y) -> rendered.map.getPixel(x, y) })
                            stack.append(rendered.map)
                        } finally {
                            rendered.map.recycle()
                        }
                    }
                    stack.finish()
                }
            }
            val combined = requireNotNull(BitmapFactory.decodeFile(combinedFile.path))
            try {
                assertEquals(STREET_MAP_IMAGE_WIDTH, combined.width)
                assertEquals(STREET_MAP_IMAGE_HEIGHT * plan.pages.size, combined.height)
                assertTrue(samples[0] != samples[1])
                samples.forEachIndexed { index, sample ->
                    assertEquals(sample, positions.map { (x, y) -> combined.getPixel(x, y + index * STREET_MAP_IMAGE_HEIGHT) })
                }
            } finally {
                combined.recycle()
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
