package dev.sudopy.signalmap

import android.content.Intent
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.test.platform.app.InstrumentationRegistry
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
            val share = context.sharePng(bitmap)
            val uri = requireNotNull(IntentCompat.getParcelableExtra(share, Intent.EXTRA_STREAM, Uri::class.java))
            val output = context.cacheDir.resolve("survey-${layer.id}.png")
            requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                output.outputStream().use { input.copyTo(it) }
            }
            val decoded = requireNotNull(BitmapFactory.decodeFile(output.path))
            assertEquals(SURVEY_IMAGE_WIDTH, decoded.width)
            assertEquals(SURVEY_IMAGE_HEIGHT, decoded.height)
            assertTrue(bitmap.sameAs(decoded))
        }
    }
}
