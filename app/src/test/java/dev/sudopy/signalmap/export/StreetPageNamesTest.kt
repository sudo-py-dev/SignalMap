package dev.sudopy.signalmap.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PointF
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.data.mapPoint
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.map.MapName
import dev.sudopy.signalmap.offline.PublishedMapRegions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StreetPageNamesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Config(qualifiers = "iw")
    @Test
    fun aRoadWithOnlyANumberShowsTheNumber() {
        val page = page(32.39885, 35.49571)
        assertEquals(setOf("כביש 90"), page.streetNames.map { it.text }.toSet())
    }

    @Test fun aLongStreetIsNamedInsideTheView() {
        val page = page(32.076486, 34.774582)
        val places = page.streetNames.filter { it.text == "Dizengoff" }
        assertTrue(places.isNotEmpty())
        assertTrue(places.all { it.latitude in page.viewport.south..page.viewport.north && it.longitude in page.viewport.west..page.viewport.east })
    }

    @Test fun aFieldWithoutStreetsShowsMoreOfTheMap() {
        val plan = plan(32.22497, 34.91065)
        val page = plan.withStreetNames(context).pages.single()
        assertTrue(page.streetNames.isNotEmpty())
        assertTrue(page.viewport.east - page.viewport.west > plan.pages.single().viewport.let { it.east - it.west })
    }

    @Test fun aNameIsPrintedEvenWhenChecksCoverEveryPlace() {
        val name = MapName(5, 0.0, 0.0, "Dizengoff", "")
        val corner = listOf(name to PointF(1f, 1f))
        val crowd = List(400) { PointF(it % 20 * 15f, it / 20 * 15f) }
        assertTrue(draw(corner, crowd).hasInk())
        assertTrue(!draw(emptyList(), crowd).hasInk())
    }

    private fun draw(names: List<Pair<MapName, PointF>>, pins: List<PointF>): Bitmap = createBitmap(300, 300).also {
        Canvas(it).drawSurveyMapNames(names, MapLayer.STREET, pins, 300f, 300f, detailedStreets = true)
    }

    private fun Bitmap.hasInk() = (0 until width).any { x -> (0 until height).any { y -> getPixel(x, y) != 0 } }

    private fun plan(latitude: Double, longitude: Double) = streetMapPlan(listOf(Check(1, 1, Result.WEAK, 0, mapPoint(latitude, longitude))), PublishedMapRegions)

    private fun page(latitude: Double, longitude: Double) = plan(latitude, longitude).withStreetNames(context).pages.single()
}
