package dev.sudopy.signalmap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PointF
import androidx.test.platform.app.InstrumentationRegistry
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.map.LiveMapNameIndex
import dev.sudopy.signalmap.map.MapName
import dev.sudopy.signalmap.map.MapNames
import dev.sudopy.signalmap.map.drawMapNames
import dev.sudopy.signalmap.map.promotesLiveLabels
import dev.sudopy.signalmap.project.label
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.maplibre.android.geometry.LatLngBounds

class LiveMapLabelDrawingTest {
    @Test
    fun majorRoadAndVerifiedRouteRefAppearBeforeOrdinaryStreets() {
        val named = listOf(label(4, 180, 130, "Main Road"), label(5, 430, 230, "Local Road"))
        val refs = listOf(label(4, 360, 160, "8545"))
        render(named, refs, span = 0.100) { bitmap ->
            assertTrue(bitmap.hasInk(180, 130))
            assertTrue(bitmap.hasInk(360, 160))
            assertFalse(bitmap.hasInk(430, 230))
        }
        render(named, refs, span = 0.16) { bitmap ->
            assertFalse(bitmap.hasInk(180, 130))
            assertFalse(bitmap.hasInk(360, 160))
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bounds = LatLngBounds.from(32.993, 35.271, 32.979, 35.239)
        val live = runBlocking { MapNames.loadLive(context) }
        assertTrue(live.visible(LiveMapNameIndex.ROUTE_REFS, bounds).any { it.text == "8545" })
    }

    @Test
    fun nearbyWeakAndMediumLabelsAppearSoonerButDoNotCoverAnyPin() {
        val weak = PointF(150f, 125f)
        val medium = PointF(355f, 250f)
        val good = PointF(550f, 365f)
        val noContact = PointF(725f, 530f)
        val named = listOf(
            label(3, 150, 185, "Nearby Place"),
            label(5, 355, 309, "Nearby Street"),
            label(5, 355, 250, "Hits Medium"),
            label(5, 550, 365, "Hits Good"),
            label(5, 550, 425, "Good Only"),
            label(5, 725, 590, "No Contact Only"),
        )
        val checks = listOf(Result.WEAK to weak, Result.MEDIUM to medium, Result.GOOD to good, Result.NO_CONTACT to noContact)
        val candidates = checks.filter { it.first.promotesLiveLabels() }.map { it.second }
        assertEquals(listOf(weak, medium), candidates)
        render(named, span = 0.135, pins = checks.map { it.second }, priority = candidates) { bitmap ->
            assertTrue(bitmap.hasInk(150, 185))
            assertTrue(bitmap.hasInk(355, 309))
            assertFalse(bitmap.hasInk(355, 250))
            assertFalse(bitmap.hasInk(550, 365))
            assertFalse(bitmap.hasInk(550, 425))
            assertFalse(bitmap.hasInk(725, 590))
        }
    }

    @Test
    fun closerZoomsIncreaseLocalLabelBudget() {
        val ys = (1..9).map { it * 65 }
        val named = ys.mapIndexed { i, y -> label(5, 320, y, "Street $i") }
        for ((span, count) in listOf(0.062 to 3, 0.043 to 6, 0.024 to 9)) {
            render(named, span = span) { bitmap -> assertEquals(count, ys.count { bitmap.hasInk(320, it) }) }
        }
    }

    private fun label(rank: Int, x: Int, y: Int, text: String) = MapName(rank, y / 1_000.0, x / 100_000.0, text, text)

    private fun render(
        named: List<MapName>,
        refs: List<MapName> = emptyList(),
        span: Double,
        pins: List<PointF> = emptyList(),
        priority: List<PointF> = emptyList(),
        inspect: (Bitmap) -> Unit,
    ) {
        val image = Bitmap.createBitmap(850, 670, Bitmap.Config.ARGB_8888)
        try {
            Canvas(image).drawMapNames(
                LiveMapNameIndex(named, refs),
                LatLngBounds.from(1.0, span, 0.0, 0.0),
                false,
                1f,
                pins,
                priority,
                image.width.toFloat(),
                image.height.toFloat(),
            ) {
                PointF((it.longitude * 100_000).toFloat(), (it.latitude * 1_000).toFloat())
            }
            inspect(image)
        } finally {
            image.recycle()
        }
    }

    private fun Bitmap.hasInk(x: Int, y: Int): Boolean = (y - 12..y + 12).any { row ->
        (x - 30..x + 30).any { column -> Color.alpha(getPixel(column, row)) != 0 }
    }
}
