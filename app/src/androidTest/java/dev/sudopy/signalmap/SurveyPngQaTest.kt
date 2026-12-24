package dev.sudopy.signalmap

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.test.platform.app.InstrumentationRegistry
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.data.mapPoint
import dev.sudopy.signalmap.export.ImageLayers
import dev.sudopy.signalmap.export.NearbySurveyStreet
import dev.sudopy.signalmap.export.SURVEY_IMAGE_HEIGHT
import dev.sudopy.signalmap.export.SURVEY_IMAGE_WIDTH
import dev.sudopy.signalmap.export.StreetPoint
import dev.sudopy.signalmap.export.StreetSegment
import dev.sudopy.signalmap.export.StreetWindow
import dev.sudopy.signalmap.export.SurveyRoadIndex
import dev.sudopy.signalmap.export.SurveyRoadName
import dev.sudopy.signalmap.export.layoutSurveyStreets
import dev.sudopy.signalmap.export.loadSurveyRoadIndex
import dev.sudopy.signalmap.export.renderSurveyExport
import dev.sudopy.signalmap.export.renderSurveyImage
import dev.sudopy.signalmap.export.sharePng
import dev.sudopy.signalmap.export.snapshotSurveyBasemap
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.offline.PublishedMapRegions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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

    @Test fun exportsMeasuredStreetsForSmallAndLargeCirclesAndSplitsOverflow() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val archive = requireNotNull(PublishedMapRegions.single { it.id == "israel-coast" }.installedFile(app.filesDir.resolve("offline-maps")))
        val atTelAviv = StreetWindow(StreetPoint(32.080, 34.778), 200.0)
        val realIndex = loadSurveyRoadIndex(app, listOf(atTelAviv))
        assertTrue(realIndex.distances(atTelAviv).keys.any { realIndex.name(it) != null })
        val layers = ImageLayers(grid = false, weakAreas = true, nearbyStreets = true, streetDistances = true)
        val inline = fixture(extraCircles = 0)
        for (language in listOf("en", "he", "ar")) {
            val context = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) })
            val map = requireNotNull(runBlocking(Dispatchers.Main) { snapshotSurveyBasemap(context, archive, MapLayer.STREET, inline.first) })
            val output = renderSurveyExport(context, inline.first, layers, map, inline.second)
            assertEquals(setOf("Cedar Lane", "North Clinic Road", "South Clinic Road"), output.streets.map { it.name }.toSet())
            assertEquals(listOf(1, 2), output.streets.groupBy { it.circle }.values.map { it.size }.sorted())
            assertTrue(output.streetPages.isEmpty())
            assertTrue(output.map.height > SURVEY_IMAGE_HEIGHT)
            exportPng(context, output.map, "weak-circles-$language").recycle()
            if (language == "en") {
                val hideGood = layers.copy(statuses = Result.entries.toSet() - Result.GOOD)
                val withoutGood = renderSurveyExport(context, inline.first, hideGood, map, inline.second)
                assertEquals(output.streets, withoutGood.streets)
                withoutGood.map.recycle()
                val noCoverage = renderSurveyExport(context, inline.first, layers)
                assertEquals(SURVEY_IMAGE_HEIGHT, noCoverage.map.height)
                assertEquals(R.string.image_street_map_required, noCoverage.streetNote)
                noCoverage.map.recycle()
                val withoutLow = renderSurveyExport(context, inline.first, layers.copy(statuses = setOf(Result.GOOD, Result.MEDIUM)), map, inline.second)
                assertTrue(withoutLow.streets.isEmpty())
                assertEquals(SURVEY_IMAGE_HEIGHT, withoutLow.map.height)
                withoutLow.map.recycle()
            }
            output.map.recycle()
            map.bitmap.recycle()
        }
        val overflow = fixture(extraCircles = 4)
        val context = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.ENGLISH) })
        val map = requireNotNull(runBlocking(Dispatchers.Main) { snapshotSurveyBasemap(context, archive, MapLayer.STREET, overflow.first) })
        val output = renderSurveyExport(context, overflow.first, layers, map, overflow.second)
        assertTrue(output.streets.size > 4)
        assertTrue(output.streetPages.isNotEmpty())
        assertEquals(SURVEY_IMAGE_HEIGHT, output.map.height)
        val normal = renderSurveyExport(context, overflow.first, layers.copy(nearbyStreets = false), map, overflow.second).map
        assertTrue(normal.sameAs(output.map))
        exportPng(context, output.map, "weak-circles-overflow-map").recycle()
        val list = output.streetPages.first().render()
        exportPng(context, list, "weak-circles-overflow-list").recycle()
        list.recycle()
        normal.recycle()
        output.map.recycle()
        map.bitmap.recycle()
    }

    @Test fun overflowDependsOnWrappedTextNotNumberOfStreets() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val short = List(4) { NearbySurveyStreet("Street $it", 15.0, 1) }
        val long = short.map { it.copy(name = it.name + " " + "Long example name ".repeat(12)) }
        assertTrue(layoutSurveyStreets(app, short, showDistances = true).inline != null)
        assertTrue(layoutSurveyStreets(app, long, showDistances = true).pages.isNotEmpty())
    }

    private fun fixture(extraCircles: Int): Pair<List<Check>, SurveyRoadIndex> {
        val rows = mutableListOf<Check>()
        val segmentNames = mutableMapOf<Long, SurveyRoadName>()
        val segments = mutableListOf<StreetSegment>()
        fun pin(latitude: Double, longitude: Double = 34.785, result: Result = Result.WEAK) {
            val id = rows.size.toLong() + 1
            rows += Check(id, 1, result, id, GpsFix(latitude, longitude, 8f, 0))
        }
        fun road(name: String, latitude: Double) {
            val id = segmentNames.size.toLong() + 1
            segmentNames[id] = SurveyRoadName(name)
            segments += StreetSegment(id, StreetPoint(latitude, 34.783), StreetPoint(latitude, 34.787))
        }
        pin(32.04985)
        pin(32.05015, result = Result.NO_CONTACT)
        pin(32.04985, longitude = 34.786, result = Result.GOOD)
        road("Good and weak test street", 32.04987)
        road("Cedar Lane", 32.05013)
        for (area in 0..extraCircles) {
            val center = 32.062 + area * 0.009
            for (offset in -4..4) pin(center + offset * 0.00021, result = if (offset == 4) Result.NO_CONTACT else Result.WEAK)
            road(if (area == 0) "North Clinic Road" else "North District Street $area", center + 0.00082)
            road(if (area == 0) "South Clinic Road" else "South District Street $area", center - 0.00082)
        }
        pin(32.053, longitude = 34.789, result = Result.MEDIUM)
        val index = SurveyRoadIndex(segmentNames)
        segments.forEach(index::add)
        return rows to index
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
