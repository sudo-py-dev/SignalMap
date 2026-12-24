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
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.data.mapPoint
import dev.sudopy.signalmap.export.ImageLayers
import dev.sudopy.signalmap.export.SURVEY_IMAGE_HEIGHT
import dev.sudopy.signalmap.export.SURVEY_IMAGE_WIDTH
import dev.sudopy.signalmap.export.renderSurveyExport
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
            val bitmap = renderSurveyExport(context, rows, ImageLayers(grid = false), map)
            val decoded = exportPng(context, bitmap, "survey-${layer.id}")
            assertEquals(SURVEY_IMAGE_WIDTH, decoded.width)
            assertEquals(SURVEY_IMAGE_HEIGHT, decoded.height)
            decoded.recycle()
            bitmap.recycle()
            map.bitmap.recycle()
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
