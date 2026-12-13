package dev.sudopy.signalmap

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test

class CheckSheetTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun shortRangeIsDefaultAndLongRangeDoesNotRequireRssi() {
        rule.waitUntil(10_000L) { rule.onAllNodes(hasTestTag("log-check") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("log-check").assertIsDisplayed().performClick()
        rule.onNodeWithTag("optional-rssi").assertDoesNotExist()
        rule.onNodeWithTag("GOOD").assertIsEnabled()
        rule.onNodeWithTag("long-range").performClick()
        rule.onNodeWithTag("optional-rssi").assertIsDisplayed()
        rule.onNodeWithTag("GOOD").assertIsEnabled()
        rule.onNodeWithTag("optional-rssi").performTextInput("bogus")
        rule.onNodeWithTag("GOOD").assertIsNotEnabled()
    }
}
