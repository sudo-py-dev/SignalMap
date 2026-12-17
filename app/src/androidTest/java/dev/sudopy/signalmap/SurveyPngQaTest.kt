package dev.sudopy.signalmap

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class SurveyPngQaTest {
    @Test fun exportsKnownOfflineStreetAndDarkSurveys() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val context = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.ENGLISH) })
        val archive = requireNotNull(PublishedMapRegions.single { it.id == "israel-coast" }.installedFile(context.filesDir.resolve("offline-maps")))
        // Synthetic survey around central Tel Aviv; no saved user observations.
        val rows = listOf(
            Check(1, 1, Result.GOOD, 0, mapPoint(32.071, 34.764)),
            Check(2, 1, Result.WEAK, 0, mapPoint(32.080, 34.778)),
            Check(3, 1, Result.NO_CONTACT, 0, mapPoint(32.087, 34.796)),
        )
        for (layer in listOf(MapLayer.STREET, MapLayer.DARK)) {
            val map = requireNotNull(runBlocking(Dispatchers.Main) { snapshotSurveyBasemap(context, archive, layer, rows) })
            assertEquals(rows.size, map.points.size)
            val bitmap = renderSurveyImage(context, rows, ImageLayers(grid = false), map)
            val decoded = exportPng(context, bitmap, "survey-${layer.id}")
            assertEquals(SURVEY_IMAGE_WIDTH, decoded.width)
            assertEquals(SURVEY_IMAGE_HEIGHT, decoded.height)
            decoded.recycle()
            bitmap.recycle()
            map.bitmap.recycle()
        }
    }

    @Test fun exportsOptionalStreetFooterInEnglishHebrewAndArabic() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val archive = requireNotNull(PublishedMapRegions.single { it.id == "israel-coast" }.installedFile(app.filesDir.resolve("offline-maps")))
        val rows = listOf(
            Check(1, 1, Result.GOOD, 0, mapPoint(32.071, 34.764)),
            Check(2, 1, Result.WEAK, 0, mapPoint(32.080, 34.778)),
            Check(3, 1, Result.NO_CONTACT, 0, mapPoint(32.087, 34.796)),
            Check(4, 1, Result.MEDIUM, 0, mapPoint(32.084, 34.767)),
        )
        val standard = ImageLayers(grid = false)
        for (language in listOf("en", "he", "ar")) {
            val context = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) })
            val map = requireNotNull(runBlocking(Dispatchers.Main) { snapshotSurveyBasemap(context, archive, MapLayer.STREET, rows.filter { it.result in standard.statuses }) })
            val default = renderSurveyImage(context, rows, standard, map)
            val showStreets = standard.copy(nearbyStreets = true)
            val selected = nearbyStreetsForImage(rows, showStreets, map)
            assertTrue("Expected nearby indexed names in $language", selected.isNotEmpty())
            assertTrue(selected.size <= 6)
            val lowReceptionOnly = showStreets.copy(statuses = setOf(Result.WEAK, Result.NO_CONTACT))
            assertEquals(selected, nearbyStreetsForImage(rows, lowReceptionOnly, map))
            val strongerOnly = showStreets.copy(statuses = setOf(Result.GOOD, Result.MEDIUM))
            assertTrue(nearbyStreetsForImage(rows, strongerOnly, map).isEmpty())
            assertTrue(selected.zipWithNext().all { (first, second) -> first.distanceMeters <= second.distanceMeters })
            val extended = renderSurveyImage(context, rows, showStreets, map)
            val distances = renderSurveyImage(context, rows, showStreets.copy(streetDistances = true), map)
            assertEquals(SURVEY_IMAGE_HEIGHT, default.height)
            assertEquals(SURVEY_IMAGE_WIDTH, extended.width)
            assertTrue(extended.height > default.height)
            assertFalse(extended.sameAs(distances))
            for (bitmap in listOf(extended, distances)) {
                // All of the original map and legend pixels are unchanged.
                val mapAndLegend = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, 2320)
                val expected = Bitmap.createBitmap(default, 0, 0, default.width, 2320)
                assertTrue(mapAndLegend.sameAs(expected))
                mapAndLegend.recycle()
                expected.recycle()
            }
            exportPng(context, distances, "nearby-streets-$language").recycle()
            if (language == "en") {
                exportPng(context, default, "nearby-streets-off").recycle()
                exportPng(context, extended, "nearby-streets-names-only").recycle()
                val strongerMap = requireNotNull(runBlocking(Dispatchers.Main) {
                    snapshotSurveyBasemap(context, archive, MapLayer.STREET, rows.filter { it.result in strongerOnly.statuses })
                })
                val strongerImage = renderSurveyImage(context, rows, strongerOnly, strongerMap)
                assertEquals(SURVEY_IMAGE_HEIGHT, strongerImage.height)
                exportPng(context, strongerImage, "nearby-streets-good-medium-only").recycle()
                strongerImage.recycle()
                strongerMap.bitmap.recycle()
                val noCoverage = renderSurveyImage(context, rows, showStreets)
                val normalFallback = renderSurveyImage(context, rows, standard)
                assertTrue(noCoverage.sameAs(normalFallback))
                noCoverage.recycle()
                normalFallback.recycle()
            }
            listOf(default, extended, distances, map.bitmap).forEach { it.recycle() }
        }
    }

    private fun exportPng(context: Context, bitmap: Bitmap, name: String): Bitmap {
        val share = context.sharePng(bitmap)
        val uri = requireNotNull(IntentCompat.getParcelableExtra(share, Intent.EXTRA_STREAM, Uri::class.java))
        val output = context.cacheDir.resolve("$name.png")
        requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            output.outputStream().use { input.copyTo(it) }
        }
        return requireNotNull(BitmapFactory.decodeFile(output.path)).also { assertTrue(bitmap.sameAs(it)) }
    }
}
