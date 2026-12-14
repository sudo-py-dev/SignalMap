package dev.sudopy.signalmap

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FullScreenExportTest {
    @get:Rule val rule = createComposeRule()

    @Test fun denseSurveyKeepsBasemapVisibleBetweenNearbyResults() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val rows = List(48) { index ->
            val result = if (index % 2 == 0) Result.GOOD else Result.WEAK
            Check(index.toLong(), 1, result, 0, mapPoint(32.79, 35.47))
        }
        val mapColor = Color.rgb(224, 233, 218)
        val background = Bitmap.createBitmap(940, 795, Bitmap.Config.ARGB_8888).apply { eraseColor(mapColor) }
        val points = rows.associate { it.id to PointF(if (it.result == Result.GOOD) 440f else 476f, 380f) }
        val image = renderSurveyImage(context, rows, ImageLayers(grid = false), SurveyBasemap(background, points))
        fun pixel(x: Float, y: Float) = image.getPixel((40f + x * 1000f / 940f).toInt(), (143f + y * 1000f / 940f).toInt())

        assertEquals(Result.GOOD.style.ink.toArgb(), pixel(440f, 372f))
        assertEquals(Result.WEAK.style.ink.toArgb(), pixel(476f, 372f))
        assertEquals(mapColor, pixel(458f, 380f))
    }

    @Test fun inspectLayersAndZoomWithoutCroppingSavedImage() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val rows = listOf(Check(1, 1, Result.GOOD, 0, mapPoint(32.79, 35.47)))
        var exported: Bitmap? = null
        var shared: Bitmap? = null
        var dismissed = false
        rule.setContent {
            SignalMapTheme(false) {
                ImageExportScreen(rows, { dismissed = true }, onShare = { shared = it }) { exported = it }
            }
        }
        val label = context.getString(R.string.image_preview)
        fun waitForPreview() {
            rule.waitUntil(10000) { rule.onAllNodes(hasContentDescription(label)).fetchSemanticsNodes().isNotEmpty() }
        }
        waitForPreview()
        val preview = rule.onNodeWithContentDescription(label)
        val bounds = preview.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(bounds.width >= context.resources.displayMetrics.widthPixels * 0.9f)
        for (labelId in listOf(R.string.image_layers, R.string.image_save)) {
            val button = rule.onNodeWithText(context.getString(labelId)).assertIsDisplayed().fetchSemanticsNode()
            assertTrue("The entire export button must be visible", button.boundsInRoot.height >= button.size.height - 1)
        }
        rule.onNodeWithText(context.getString(R.string.image_layers)).assertIsDisplayed().performClick()
        rule.onNodeWithText(context.getString(R.string.medium)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(context.getString(R.string.image_grid)).performScrollTo().performClick()
        rule.onNodeWithText(label).assertIsDisplayed().performClick()
        waitForPreview()
        preview.performTouchInput {
            val spread = Offset(center.x * 0.2f, 0f)
            down(0, center - spread)
            down(1, center + spread)
            repeat(6) {
                val delta = spread / 2f
                updatePointerBy(0, -delta)
                updatePointerBy(1, delta)
                move()
            }
            up(1)
            up(0)
        }
        rule.onNodeWithContentDescription(context.getString(R.string.share_png)).assertIsEnabled().performClick()
        rule.onNodeWithText(context.getString(R.string.image_save)).assertIsEnabled().performClick()
        rule.runOnIdle {
            val image = requireNotNull(exported)
            assertTrue(image === shared)
            assertEquals(1080, image.width)
            assertEquals(1200, image.height)
            assertTrue(image.sameAs(renderSurveyImage(context, rows, ImageLayers(grid = false))))
        }
        rule.onNodeWithContentDescription(context.getString(R.string.back)).performClick()
        rule.runOnIdle { assertTrue(dismissed) }
    }
}
