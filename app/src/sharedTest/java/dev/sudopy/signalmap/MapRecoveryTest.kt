package dev.sudopy.signalmap

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.sudopy.signalmap.home.MapRecovery
import dev.sudopy.signalmap.ui.SignalMapTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MapRecoveryTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun unavailableMapOffersRetryAndSavedChecks() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val actions = mutableListOf<String>()
        rule.setContent {
            SignalMapTheme(dark = true) {
                MapRecovery(onRetry = { actions += "retry" }, onHistory = { actions += "history" })
            }
        }
        rule.onNodeWithText(context.getString(R.string.map_unavailable)).assertExists()
        rule.onNodeWithText(context.getString(R.string.map_retry)).performClick()
        rule.onNodeWithText(context.getString(R.string.saved_checks)).performClick()
        rule.runOnIdle { assertEquals(listOf("retry", "history"), actions) }
    }
}
