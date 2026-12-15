package dev.sudopy.signalmap

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import org.junit.Rule
import org.junit.Test

class CheckSheetTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun shippedMenuHasNoDemoMode() {
        waitForSurvey()
        rule.onNodeWithText(rule.activity.getString(R.string.location_later)).fetchSemanticsNodeOrNullForTest()?.let {
            rule.onNodeWithText(rule.activity.getString(R.string.location_later)).performClick()
        }
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.more)).performClick()
        rule.onNodeWithText("View demo").assertDoesNotExist()
        rule.onNodeWithText("Sample checks").assertDoesNotExist()
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.fetchSemanticsNodeOrNullForTest() = try {
        fetchSemanticsNode()
    } catch (_: AssertionError) {
        null
    }

    @Test fun optionalRadioFieldsValidateAndSurviveRecreation() {
        openLogCheck()
        rule.onNodeWithTag("GOOD").assertIsEnabled()
        rule.onNodeWithTag("radio-extra-details").performClick()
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
        rule.onNodeWithTag("GOOD").assertIsEnabled()
        // The details row shows what will be saved with the check.
        rule.onNodeWithTag("radio-extra-details").assertTextContains("Tel Aviv, Test", substring = true)
    }

    @Test fun logCheckShowsLastOutcomeAndBackReturnsToSurvey() {
        openLogCheck()
        rule.onNodeWithTag("home-log-check-dialog").assertIsDisplayed()
        rule.onNodeWithTag("NO_CONTACT").performScrollTo().assertIsDisplayed().assertIsEnabled()
        rule.onNodeWithText(rule.activity.getString(R.string.cancel)).assertIsDisplayed().performClick()
        rule.onNodeWithTag("home-log-check-dialog").assertDoesNotExist()
        rule.onNodeWithTag("log-check").assertIsDisplayed().assertIsEnabled()
    }

    private fun openLogCheck() {
        waitForSurvey()
        val later = rule.onNodeWithText(rule.activity.getString(R.string.location_later))
        if (later.fetchSemanticsNodeOrNullForTest() != null) later.performClick()
        rule.waitUntil(10_000L) { rule.onAllNodes(hasTestTag("log-check") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("log-check").assertIsDisplayed().performClick()
    }

    private fun waitForSurvey() {
        rule.waitUntil(10_000L) {
            rule.onAllNodes(hasTestTag("log-check")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
    }
}
