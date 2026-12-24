package dev.sudopy.signalmap

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.CheckStore
import dev.sudopy.signalmap.data.DEFAULT_PROJECT_ID
import dev.sudopy.signalmap.data.Result
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class ProjectFlowTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    @Test
    fun creatingAndSwitchingProjectsKeepsHistorySeparate() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = CheckStore.shared(context)
        val preferences = context.getSharedPreferences("survey_projects", 0)
        val previousSelection = preferences.getLong("selected", DEFAULT_PROJECT_ID)
        val wasStopped = preferences.getBoolean("stopped_$DEFAULT_PROJECT_ID", false)
        preferences.edit().putLong("selected", DEFAULT_PROJECT_ID).putBoolean("stopped_$DEFAULT_PROJECT_ID", false).commit()
        val name = "Field site ${UUID.randomUUID().toString().take(8)}"
        val fixture = store.save(Check(0, -1, Result.WEAK, 0, null, -117, true))
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                rule.waitUntil(10_000L) {
                    rule.onAllNodes(hasTestTag("log-GOOD") and isEnabled()).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                }
                val saved = context.getString(R.string.saved_checks)
                fun goBack() = rule.onNodeWithContentDescription(context.getString(R.string.back)).performClick()
                rule.onNodeWithContentDescription(saved).performClick()
                val reading = context.getString(R.string.rssi_value, -117)
                rule.onNodeWithText(reading, substring = true).assertExists()
                goBack()
                rule.onNodeWithTag("project-picker").performClick()
                rule.onNodeWithTag("project-new").performClick()
                rule.onNodeWithTag("project-name").performTextInput(name)
                rule.onNodeWithTag("project-create").performScrollTo().performClick()
                rule.waitUntil(10_000L) { rule.onAllNodes(hasTestTag("project-picker") and hasText(name)).fetchSemanticsNodes().isNotEmpty() }
                rule.onNodeWithContentDescription(saved).performClick()
                waitFor(context.getString(R.string.no_checks))
                rule.onNodeWithText(reading, substring = true).assertDoesNotExist()
                goBack()
                rule.onNodeWithTag("project-picker").performClick()
                rule.onNodeWithText(context.getString(R.string.project_active)).assertExists()
                rule.onNodeWithText(context.getString(R.string.default_project), substring = true).performClick()
                rule.onNodeWithTag("project-create").assertDoesNotExist()
                rule.waitUntil(10_000L) { rule.onAllNodes(hasTestTag("project-picker") and hasText(name)).fetchSemanticsNodes().isEmpty() }
                rule.onNodeWithContentDescription(saved).performClick()
                waitFor(reading)
            }
        } finally {
            store.writableDatabase.delete("checks", "id = ?", arrayOf(fixture.id.toString()))
            val newProject = store.projects().firstOrNull { it.name == name }
            store.writableDatabase.delete("projects", "name = ?", arrayOf(name))
            val editor = preferences.edit().putLong("selected", previousSelection).putBoolean("stopped_$DEFAULT_PROJECT_ID", wasStopped)
            newProject?.let { editor.remove("stopped_${it.id}") }
            editor.commit()
        }
    }

    private fun waitFor(text: String) {
        rule.waitUntil(10_000L) { rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }
}
