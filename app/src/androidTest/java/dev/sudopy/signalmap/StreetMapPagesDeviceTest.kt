package dev.sudopy.signalmap

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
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
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.CheckStore
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.data.mapPoint
import dev.sudopy.signalmap.export.StreetMapStackPng
import dev.sudopy.signalmap.export.imageSize
import dev.sudopy.signalmap.export.renderStreetPage
import dev.sudopy.signalmap.export.streetMapPlan
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.offline.PublishedMapRegions
import dev.sudopy.signalmap.project.label
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.roundToInt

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
            store.save(Check(0, -1, Result.NO_CONTACT, 3, mapPoint(32.25000, 34.77100))),
        )
        try {
            val plan = streetMapPlan(fixtures, listOf(coast))
            assertEquals(2, plan.pages.size)
            assertEquals(3, plan.mapped)
            assertEquals(listOf(1, 2), plan.pages.map { it.rows.size })
            assertTrue(plan.pages[0].viewport.south > plan.pages[1].viewport.north)
            assertTrue(plan.pages.all { it.viewport.east - it.viewport.west < 0.002 })
            val combinedFile = context.cacheDir.resolve("street-map-combined.png")
            val samples = mutableListOf<List<Int>>()
            val positions = listOf(0.0 to 0.0, 0.25 to 0.2, 0.5 to 0.5, 0.75 to 0.8, 0.99 to 0.99)
            combinedFile.outputStream().buffered().use { output ->
                StreetMapStackPng(output, plan.pages.map { it.imageSize() }).use { stack ->
                    for ((index, page) in plan.pages.withIndex()) {
                        val rendered = runBlocking(Dispatchers.Main) { renderStreetPage(context, page, archive, MapLayer.STREET) }
                        try {
                            assertTrue(rendered.hasBasemap)
                            assertEquals(page.imageSize().width, rendered.map.width)
                            assertEquals(page.imageSize().height, rendered.map.height)
                            // Full-bleed map: no white square frame around the page.
                            val corners = listOf(0 to 0, rendered.map.width - 1 to 0, 0 to rendered.map.height - 1, rendered.map.width - 1 to rendered.map.height - 1)
                            assertTrue(corners.any { (x, y) -> rendered.map.getPixel(x, y) != Color.WHITE })
                            context.cacheDir.resolve("street-map-page-${index + 1}.png").outputStream().use {
                                assertTrue(rendered.map.compress(Bitmap.CompressFormat.PNG, 100, it))
                            }
                            samples.add(positions.map { (x, y) -> rendered.map.getPixel((x * (rendered.map.width - 1)).toInt(), (y * (rendered.map.height - 1)).toInt()) })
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
                val pageSizes = plan.pages.map { it.imageSize() }
                val combinedWidth = pageSizes.maxOf { it.width }
                // Pages scale to the widest page's width, map against map, no gaps.
                val scaledHeights = pageSizes.map { (it.height.toDouble() * combinedWidth / it.width).roundToInt() }
                assertEquals(combinedWidth, combined.width)
                assertEquals(scaledHeights.sum(), combined.height)
                assertTrue(samples[0] != samples[1])
                var top = 0
                samples.forEachIndexed { index, sample ->
                    val size = pageSizes[index]
                    if (size.width == combinedWidth) {
                        assertEquals(
                            sample,
                            positions.map { (x, y) -> combined.getPixel((x * (size.width - 1)).toInt(), top + (y * (size.height - 1)).toInt()) },
                        )
                    }
                    top += scaledHeights[index]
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
