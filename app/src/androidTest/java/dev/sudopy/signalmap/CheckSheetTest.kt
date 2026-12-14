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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.Espresso.pressBack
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

    @Test fun shortRangeIsDefaultAndLongRangeDoesNotRequireRssi() {
        waitForSurvey()
        val later = rule.onNodeWithText(rule.activity.getString(R.string.location_later))
        if (later.fetchSemanticsNodeOrNullForTest() != null) later.performClick()
        rule.waitUntil(10_000L) { rule.onAllNodes(hasTestTag("log-check") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("log-check").assertIsDisplayed().performClick()
        rule.onNodeWithTag("optional-rssi").assertDoesNotExist()
        rule.onNodeWithTag("GOOD").assertIsEnabled()
        rule.onNodeWithTag("MEDIUM").performScrollTo().assertIsDisplayed().assertIsEnabled()
        rule.onNodeWithTag("long-range").performClick()
        rule.onNodeWithTag("optional-rssi").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("GOOD").assertIsEnabled()
        rule.onNodeWithTag("optional-rssi").performTextInput("bogus")
        rule.onNodeWithTag("GOOD").assertIsNotEnabled()
        val field = rule.onNodeWithTag("optional-rssi")
        field.performTextReplacement("00000105x")
        rule.onNodeWithTag("GOOD").assertIsNotEnabled()
        field.performTextReplacement("−115")
        rule.onNodeWithTag("GOOD").assertIsEnabled()
        field.performTextReplacement("١٧٢")
        rule.activityRule.scenario.recreate()
        waitForSurvey()
        rule.onNodeWithTag("optional-rssi").assertTextContains("١٧٢")
        rule.onNodeWithTag("GOOD").assertIsEnabled()
        rule.onNodeWithTag("radio-snr").assertDoesNotExist()
        rule.onNodeWithTag("more-radio-measurements").performScrollTo().performClick()
        rule.onNodeWithTag("radio-snr").performScrollTo().performTextInput("−٧٫٢٥")
        val frequency = rule.onNodeWithTag("radio-frequency").performScrollTo()
        frequency.performTextReplacement("0")
        rule.onNodeWithTag("GOOD").assertIsNotEnabled()
        frequency.performTextReplacement("450,125")
        rule.onNodeWithTag("GOOD").assertIsEnabled()
    }

    @Test fun logCheckShowsLastOutcomeAndBackReturnsToSurvey() {
        waitForSurvey()
        val later = rule.onNodeWithText(rule.activity.getString(R.string.location_later))
        if (later.fetchSemanticsNodeOrNullForTest() != null) later.performClick()
        rule.waitUntil(10_000L) { rule.onAllNodes(hasTestTag("log-check") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("log-check").assertIsDisplayed().performClick()
        rule.onNodeWithTag("log-check-menu").assertIsDisplayed()
        rule.onNodeWithTag("NO_CONTACT").performScrollTo().assertIsDisplayed().assertIsEnabled()
        pressBack()
        rule.onNodeWithTag("log-check-menu").assertDoesNotExist()
        rule.onNodeWithTag("log-check").assertIsDisplayed().assertIsEnabled()
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.search_map)).performClick()
        rule.onNodeWithText(rule.activity.getString(R.string.search_map)).assertIsDisplayed()
        rule.onNodeWithTag("log-check-menu").assertDoesNotExist()
    }

    private fun waitForSurvey() {
        rule.waitUntil(10_000L) {
            rule.onAllNodes(hasTestTag("log-check")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
    }
}
