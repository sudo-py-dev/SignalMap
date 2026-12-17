package dev.sudopy.signalmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

class InteractiveHtmlTest {
    private val assets = File("src/main/assets")
    private val words = HtmlWords(
        title = "SignalMap survey",
        counts = "Synthetic survey points",
        static = "Static preview. Open the saved file in an HTML viewer that runs JavaScript to explore the map offline.",
        zoomIn = "Zoom in",
        zoomOut = "Zoom out",
        reset = "Reset",
        weak = "Weak areas",
        statuses = mapOf(Result.GOOD to "Good", Result.MEDIUM to "Medium", Result.WEAK to "Weak", Result.NO_CONTACT to "No contact"),
        language = "en",
        rtl = false,
    )

    @Test fun roadClippingAndTileOrder() {
        val bounds = HtmlBounds(0.0, 0.0, 5.0, 4.0)
        val clipped = clipHtmlRoad(listOf(HtmlPoint(-2.0, 1.0), HtmlPoint(2.0, 1.0), HtmlPoint(8.0, 1.0)), bounds)
        assertEquals(listOf(listOf(HtmlPoint(0.0, 1.0), HtmlPoint(2.0, 1.0), HtmlPoint(5.0, 1.0))), clipped)
        assertTrue(clipHtmlRoad(listOf(HtmlPoint(-2.0, -1.0), HtmlPoint(2.0, -1.0)), bounds).isEmpty())
        assertEquals(listOf(1L, 2L, 3L, 4L), listOf(htmlTileId(1, 0, 0), htmlTileId(1, 0, 1), htmlTileId(1, 1, 1), htmlTileId(1, 1, 0)))
    }

    @Test fun onlyIncludedSurveyContentIsSerializedAndStreetNamesAreEscaped() {
        val rows = listOf(row(1, 32.0777, 34.7732, Result.WEAK), row(2, 32.07775, 34.77322, Result.NO_CONTACT), row(3, 32.08, 34.777, Result.GOOD))
        val layers = HtmlLayers(statuses = setOf(Result.WEAK, Result.NO_CONTACT))
        val selection = requireNotNull(selectHtmlSurvey(rows, layers))
        assertEquals(2, selection.rows.size)
        val label = HtmlLabel(htmlPoint(32.07772, 34.77321), "123 <em>fake</em> @LEGEND@", true)
        val outside = HtmlLabel(htmlPoint(32.08, 34.777), "not-in-survey-area", false)
        val html = renderInteractiveHtml(template(), selection, emptyList(), listOf(label, outside), layers, words).decodeToString()
        assertTrue(html.contains("123 &lt;em&gt;fake&lt;/em&gt; @LEGEND@"))
        assertFalse(html.contains("not-in-survey-area"))
        assertFalse(html.contains("private station"))
        assertFalse(html.contains("34.7732"))
        assertTrue(html.contains("class=\"weak\""))
        assertEquals(2, Regex("class=\"pin\"").findAll(html).count())
        assertFalse(html.contains("#147352"))
        assertTrue(htmlAreas(rows, 3).size > 1)
    }

    @Test fun renderCiSampleFromVerifiedCoastPack() {
        val archive = System.getenv("SIGNALMAP_HTML_QA_PACK")?.let(::File) ?: return
        val output = File(requireNotNull(System.getenv("SIGNALMAP_HTML_QA_OUTPUT")))
        val rows = listOf(
            row(1, 32.07588, 34.77045, Result.GOOD),
            row(2, 32.07753, 34.77310, Result.WEAK),
            row(3, 32.07766, 34.77320, Result.NO_CONTACT),
            row(4, 32.08006, 34.77580, Result.MEDIUM),
        )
        val layers = HtmlLayers()
        val selection = requireNotNull(selectHtmlSurvey(rows, layers))
        val roads = readHtmlRoads(archive, selection.crop)
        assertTrue(roads.size > 30)
        val names = GZIPInputStream(File(assets, "osm/names.bin").inputStream()).bufferedReader().useLines { lines ->
            lines.map { line ->
                val fields = line.split('\t')
                MapName(fields[0].toInt(), fields[1].toDouble() / 1e6, fields[2].toDouble() / 1e6, fields[4].ifBlank { fields[3] }, "")
            }.toList()
        }
        val labels = htmlNames(names, selection.crop)
        assertTrue(labels.any { it.local })
        assertTrue(labels.any { !it.local })
        val bytes = renderInteractiveHtml(template(), selection, roads, labels, layers, words)
        assertTrue(bytes.size in 10_000..HTML_EXPORT_BYTES)
        output.mkdirs()
        File(output, "SignalMap-interactive-demo.html").writeBytes(bytes)
        File(output, "size.txt").writeText("Actual exported HTML: ${bytes.size} bytes. Synthetic survey data, real OSM street map.\n")
    }

    private fun template() = File(assets, "html/survey-map.html").readText()

    private fun row(id: Long, lat: Double, lon: Double, result: Result) = Check(
        id,
        1,
        result,
        17_766_554,
        GpsFix(lat, lon, 5f, 5),
        longRange = true,
        station = "private station",
    )
}
