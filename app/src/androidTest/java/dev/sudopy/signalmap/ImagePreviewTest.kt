package dev.sudopy.signalmap

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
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
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.project.label
import org.junit.Rule
import org.junit.Test

class ImagePreviewTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    @Test
    fun opensPreviewAfterLoadingSavedPins() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = CheckStore.shared(context)
        val fixture = store.save(Check(0, -1, Result.GOOD, 0, GpsFix(0.001, 0.002, 9f, 0)))
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                rule.waitUntil(10_000L) {
                    rule.onAllNodes(hasTestTag("log-check") and isEnabled()).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                }
                fun label(id: Int): String {
                    var value = ""
                    scenario.onActivity { value = it.getString(id) }
                    return value
                }
                val later = label(R.string.location_later)
                if (rule.onAllNodes(hasText(later)).fetchSemanticsNodes().isNotEmpty()) {
                    rule.onNodeWithText(later).performClick()
                }
                rule.onNodeWithContentDescription(label(R.string.more)).performClick()
                rule.onNodeWithText(label(R.string.image_export)).assertIsEnabled().performClick()
                val preview = label(R.string.image_preview)
                rule.waitUntil(10_000L) {
                    rule.onAllNodes(hasContentDescription(preview)).fetchSemanticsNodes().isNotEmpty()
                }
            }
        } finally {
            store.writableDatabase.delete("checks", "id = ?", arrayOf(fixture.id.toString()))
        }
    }
}
