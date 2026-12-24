package dev.sudopy.signalmap

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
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
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.data.mapPoint
import dev.sudopy.signalmap.export.ImageExportScreen
import dev.sudopy.signalmap.export.ImageLayers
import dev.sudopy.signalmap.export.SURVEY_IMAGE_HEIGHT
import dev.sudopy.signalmap.export.SURVEY_IMAGE_WIDTH
import dev.sudopy.signalmap.export.renderSurveyExport
import dev.sudopy.signalmap.ui.SignalMapTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FullScreenExportTest {
    @get:Rule val rule = createComposeRule()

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
        val nearby = context.getString(R.string.image_nearby_streets)
        val distances = context.getString(R.string.image_street_distances)
        rule.onNodeWithText(distances).assertDoesNotExist()
        rule.onNodeWithText(nearby).performScrollTo().assertIsDisplayed().performClick()
        rule.onNodeWithText(distances).performScrollTo().assertIsDisplayed().performClick()
        rule.onNodeWithText(context.getString(R.string.image_show)).assertIsDisplayed().performClick()
        waitForPreview()
        rule.onNodeWithText(context.getString(R.string.image_street_map_required)).assertIsDisplayed()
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
            assertEquals(SURVEY_IMAGE_WIDTH, image.width)
            assertEquals(SURVEY_IMAGE_HEIGHT, image.height)
            assertTrue(image.sameAs(renderSurveyExport(context, rows, ImageLayers(grid = false)).map))
        }
        rule.onNodeWithContentDescription(context.getString(R.string.back)).performClick()
        rule.runOnIdle { assertTrue(dismissed) }
    }
}
