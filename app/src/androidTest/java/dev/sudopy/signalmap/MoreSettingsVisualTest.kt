package dev.sudopy.signalmap

import android.app.LocaleManager
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import dev.sudopy.signalmap.project.label
import org.junit.Rule
import org.junit.Test

class MoreSettingsVisualTest {
    @get:Rule val rule = createEmptyComposeRule()

    @androidx.test.filters.SdkSuppress(minSdkVersion = 33)
    @Test
    fun capturesTheRealHebrewDropdownAndDarkThemeSelection() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val locales = instrumentation.targetContext.getSystemService(LocaleManager::class.java)
        val prior = locales.applicationLocales
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                fun label(id: Int): String {
                    var text = ""
                    scenario.onActivity { text = it.getString(id) }
                    return text
                }
                rule.waitUntil(15_000) { rule.onAllNodes(hasTestTag("log-check")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
                val later = label(R.string.location_later)
                if (rule.onAllNodes(hasText(later)).fetchSemanticsNodes().isNotEmpty()) rule.onNodeWithText(later).performClick()
                rule.onNodeWithContentDescription(label(R.string.more)).performClick()
                rule.onNodeWithText(label(R.string.settings)).performClick()
                rule.onNodeWithText(label(R.string.app_language)).performClick()
                rule.onNodeWithText(label(R.string.hebrew)).performClick()
                rule.waitUntil(15_000) {
                    rule.onAllNodes(hasText("הגדרות")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                }
                check(label(R.string.settings) == "הגדרות") { "Visual test must use Hebrew app resources" }
                scenario.onActivity { activity -> check(activity.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL) }
                rule.onNodeWithContentDescription(label(R.string.back)).performClick()
                rule.onNodeWithContentDescription(label(R.string.more)).performClick()
                rule.onNodeWithText(label(R.string.settings)).assertIsDisplayed()
                capture("more-he")
                rule.onNodeWithText(label(R.string.settings)).performClick()
                rule.onNode(hasText(label(R.string.dark)) and isSelectable()).performClick().assertIsSelected()
                rule.onNodeWithText(label(R.string.hebrew)).assertIsDisplayed()
                capture("settings-he-dark")
            }
        } finally {
            locales.applicationLocales = prior
        }
    }

    private fun capture(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        rule.waitForIdle()
        instrumentation.waitForIdleSync()
        SystemClock.sleep(550)
        val screenshot = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            instrumentation.targetContext.cacheDir.resolve("$name.png").outputStream().use {
                check(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            screenshot.recycle()
        }
    }
}
