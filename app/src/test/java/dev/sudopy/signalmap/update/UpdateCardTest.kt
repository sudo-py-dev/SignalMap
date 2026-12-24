package dev.sudopy.signalmap.update

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.sudopy.signalmap.App
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.TestApp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UpdateCardTest {
    @get:Rule val rule = createComposeRule()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val opened = mutableListOf<String>()

    private fun openApp() {
        val app = TestApp()
        val updates = Updates(context, "0.3.0", supported = true) { AppUpdate("0.3.1", "https://example.com/app.apk") }
        runBlocking { updates.check() }
        val survey = app.survey(false)
        val browser = object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }
        rule.setContent { CompositionLocalProvider(LocalUriHandler provides browser) { App(survey, app.fieldMap, updates) } }
        rule.waitForIdle()
    }

    @Test fun downloadOpensTheLinkOfTheNewVersion() {
        openApp()
        rule.onNodeWithText(context.getString(R.string.update_ready, "0.3.1")).assertExists()
        rule.onNodeWithText(context.getString(R.string.update_download)).performClick()
        rule.runOnIdle { assertEquals(listOf("https://example.com/app.apk"), opened) }
    }

    @Test fun laterTakesTheCardAway() {
        openApp()
        rule.onNodeWithText(context.getString(R.string.update_later)).performClick()
        rule.onNodeWithTag("update").assertDoesNotExist()
    }

    @Test fun theCardLeavesWhenASurveyBegins() {
        openApp()
        rule.onNodeWithTag("log-GOOD").performClick()
        rule.onNodeWithTag("update").assertDoesNotExist()
    }
}
