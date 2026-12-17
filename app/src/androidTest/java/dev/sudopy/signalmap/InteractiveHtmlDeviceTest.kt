package dev.sudopy.signalmap

import android.os.SystemClock
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

class InteractiveHtmlDeviceTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun opensHtmlPreviewAndSharesTheSelectedFile() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val store = CheckStore.shared(context)
        val fixtures = listOf(
            store.save(Check(0, -1, Result.GOOD, 1, mapPoint(32.07588, 34.77045))),
            store.save(Check(0, -1, Result.WEAK, 2, mapPoint(32.07753, 34.77310))),
            store.save(Check(0, -1, Result.NO_CONTACT, 3, mapPoint(32.07766, 34.77320))),
            store.save(Check(0, -1, Result.MEDIUM, 4, mapPoint(32.08006, 34.77580))),
        )
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                fun label(id: Int): String {
                    var value = ""
                    scenario.onActivity { value = it.getString(id) }
                    return value
                }
                val more = label(R.string.more)
                val later = label(R.string.location_later)
                rule.waitUntil(15_000L) {
                    rule.onAllNodes(hasText(later) or hasContentDescription(more)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                }
                if (rule.onAllNodes(hasText(later)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()) {
                    rule.onNodeWithText(later).performClick()
                }
                rule.onNodeWithContentDescription(more).performClick()
                rule.onNodeWithText(label(R.string.html_export)).assertIsEnabled().performClick()
                val save = label(R.string.html_save)
                val share = label(R.string.html_share)
                rule.waitUntil(25_000L) {
                    rule.onAllNodes(hasText(save) and isEnabled()).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                }
                rule.onNodeWithText(save).assertIsEnabled()
                rule.onNodeWithContentDescription(share).assertIsEnabled().performClick()
                val directory = File(context.cacheDir, "shared-exports")
                val end = SystemClock.elapsedRealtime() + 10_000L
                var exported: File? = null
                while (exported == null && SystemClock.elapsedRealtime() < end) {
                    exported = directory.listFiles()?.firstOrNull { it.extension == "html" && it.length() > 0 }
                    if (exported == null) SystemClock.sleep(100)
                }
                val document = requireNotNull(exported).readText()
                assertTrue(document.startsWith("<!doctype html>"))
                assertTrue(document.contains("class=\"roads\""))
                assertTrue(document.contains("class=\"minor\""))
                assertTrue(document.contains("class=\"weak\""))
            }
        } finally {
            fixtures.forEach { store.writableDatabase.delete("checks", "id = ?", arrayOf(it.id.toString())) }
        }
    }
}
