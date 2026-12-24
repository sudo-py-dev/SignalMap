package dev.sudopy.signalmap

import android.content.ContentValues
import android.net.Uri
import android.os.SystemClock
import android.provider.MediaStore
import android.view.accessibility.AccessibilityNodeInfo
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
import dev.sudopy.signalmap.data.CHECK_CSV_HEADER
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.CheckStore
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.data.mapPoint
import dev.sudopy.signalmap.map.close
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CsvPickerTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val automation get() = instrumentation.uiAutomation

    @Test fun importsThroughSystemPickerAndLeavesChecksUnchangedOnRepeatCancelAndError() {
        check(context.packageName.endsWith(".glassqa"))
        val store = CheckStore.shared(context)
        assertTrue(store.load().isEmpty())
        val project = store.createProject("CSV picker QA")
        assertTrue(context.getSharedPreferences("survey_projects", 0).edit().putLong("selected", project.id).commit())
        val pinned = "82,2026-12-01T10:00:00Z,GOOD,32.7,35.2,,map_point,long,,142"
        val noFix = "82,2026-12-01T10:01:00Z,WEAK,,,,no_fix,short,,"
        val malformed = "82,2026-12-01T10:03:00Z,UNKNOWN,,,,no_fix,short,,"
        val validName = "signalmap-qa-valid.csv"
        val invalidName = "signalmap-qa-invalid.csv"
        val valid = fixture(validName, "$CHECK_CSV_HEADER\n$pinned\n$noFix\n")
        val invalid = fixture(invalidName, "$CHECK_CSV_HEADER\n${pinned.replace(",GOOD,", ",MEDIUM,")}\n$malformed\n")
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                val later = context.getString(R.string.location_later)
                val more = context.getString(R.string.more)
                rule.waitUntil(15000) {
                    rule.onAllNodes(hasText(later) or hasContentDescription(more)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                }
                if (rule.onAllNodes(hasText(later)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()) {
                    rule.onNodeWithText(later).performClick()
                }
                rule.waitUntil(15000) {
                    rule.onAllNodes(hasTestTag("project-picker") and isEnabled()).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                }
                fun openPicker() {
                    rule.onNodeWithContentDescription(more).performClick()
                    rule.onNodeWithText(context.getString(R.string.import_csv)).performClick()
                    await("system document picker") { automation.rootInActiveWindow?.packageName?.toString()?.endsWith(".documentsui") == true }
                }
                fun awaitNotice(id: Int) {
                    val label = context.getString(id)
                    rule.waitUntil(12000) {
                        rule.onAllNodes(hasText(label)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                    }
                }
                openPicker()
                pickDocument(validName)
                awaitNotice(R.string.csv_imported)
                val imported = store.load(project.id)
                assertEquals(listOf(Result.GOOD, Result.WEAK), imported.map(Check::result))
                assertEquals(mapPoint(32.7, 35.2), imported.first().fix)
                assertEquals(142, imported.first().rawRssi)
                assertEquals(null, imported.last().fix)
                assertTrue(store.load().isEmpty())

                openPicker()
                pickDocument(validName)
                awaitNotice(R.string.csv_import_empty)
                assertEquals(imported, store.load(project.id))

                openPicker()
                automation.executeShellCommand("input keyevent KEYCODE_BACK").close()
                await("SignalMap activity after cancel") { automation.rootInActiveWindow?.packageName?.toString() == context.packageName }
                assertEquals(imported, store.load(project.id))

                openPicker()
                pickDocument(invalidName)
                awaitNotice(R.string.csv_import_failed)
                assertEquals(imported, store.load(project.id))
            }
        } finally {
            context.contentResolver.delete(valid, null, null)
            context.contentResolver.delete(invalid, null, null)
        }
    }

    private fun fixture(name: String, body: String): Uri {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "text/csv")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/")
        }
        val resolver = context.contentResolver
        val uri = requireNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values))
        requireNotNull(resolver.openOutputStream(uri)).bufferedWriter().use { it.write(body) }
        return uri
    }

    private fun pickDocument(name: String) {
        if (clickText(name)) return
        if (clickText("Show roots", description = true)) {
            await("Downloads root") { clickText("Downloads") }
        }
        await("picker document $name") { clickText(name) }
    }

    private fun clickText(text: String, description: Boolean = false): Boolean {
        val root = automation.rootInActiveWindow ?: return false
        val nodes = if (description) descendants(root).filter { it.contentDescription?.toString() == text }.toList() else root.findAccessibilityNodeInfosByText(text)
        for (node in nodes) {
            if ((if (description) node.contentDescription else node.text)?.toString() != text) continue
            var current: AccessibilityNodeInfo? = node
            while (current != null) {
                if (current.isClickable && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                current = current.parent
            }
        }
        return false
    }

    private fun descendants(node: AccessibilityNodeInfo): Sequence<AccessibilityNodeInfo> = sequence {
        yield(node)
        for (i in 0 until node.childCount) node.getChild(i)?.let { yieldAll(descendants(it)) }
    }

    private fun await(label: String, predicate: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 10000
        while (SystemClock.elapsedRealtime() < deadline) {
            if (predicate()) return
            SystemClock.sleep(100)
        }
        error("Timed out waiting for $label")
    }
}
