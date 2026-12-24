package dev.sudopy.signalmap

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import dev.sudopy.signalmap.data.Result
import org.junit.Rule
import org.junit.Test

class CheckSheetTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun optionalRadioFieldsValidateAndSurviveRecreation() {
        waitForSurvey()
        rule.onNodeWithTag("radio-details").performClick()
        rule.onNodeWithTag("radio-details-done").assertIsEnabled()
        rule.onNodeWithTag("radio-station").performScrollTo().performTextReplacement("Tel Aviv, Test")
        rule.onNodeWithTag("optional-rssi").performScrollTo().performTextReplacement("bad")
        rule.onNodeWithTag("radio-details-done").assertIsNotEnabled()
        rule.onNodeWithTag("optional-rssi").performScrollTo().performTextReplacement("١٧٢")
        rule.onNodeWithTag("radio-snr").performScrollTo().performTextReplacement("-2.5")
        rule.onNodeWithTag("radio-frequency").performScrollTo().performTextReplacement("433.92")
        rule.activityRule.scenario.recreate()
        waitForSurvey()
        rule.onNodeWithTag("radio-station").assertTextContains("Tel Aviv, Test")
        rule.onNodeWithTag("optional-rssi").assertTextContains("١٧٢")
        rule.onNodeWithTag("radio-snr").assertTextContains("-2.5")
        rule.onNodeWithTag("radio-frequency").assertTextContains("433.92")
        rule.onNodeWithTag("radio-details-done").assertIsEnabled().performClick()
        // The dock shows what will be saved with the check.
        rule.onNodeWithText("Tel Aviv, Test", substring = true).assertIsDisplayed()
    }

    @Test fun everyResultIsOneTapAwayOnTheMap() {
        waitForSurvey()
        Result.entries.forEach { rule.onNodeWithTag("log-${it.name}").assertIsDisplayed().assertIsEnabled() }
    }

    private fun waitForSurvey() {
        rule.waitUntil(10_000L) {
            rule.onAllNodes(hasTestTag("log-GOOD") and isEnabled()).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
    }
}
