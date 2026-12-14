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
import org.junit.Assert.assertEquals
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

    @Test fun radioDetailsAreSeparateAndOptional() {
        waitForSurvey()
        val later = rule.onNodeWithText(rule.activity.getString(R.string.location_later))
        if (later.fetchSemanticsNodeOrNullForTest() != null) later.performClick()
        rule.waitUntil(10_000L) { rule.onAllNodes(hasTestTag("log-check") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("log-check").assertIsDisplayed().performClick()
        rule.onNodeWithTag("optional-rssi").assertDoesNotExist()
        rule.onNodeWithTag("radio-station").assertDoesNotExist()
        Result.entries.forEach { result ->
            rule.onNodeWithTag(result.name).performScrollTo().assertIsDisplayed().assertIsEnabled()
        }
        listOf("low-frequency", "long-range", "both-frequencies").forEach { tag ->
            rule.onNodeWithTag(tag).assertDoesNotExist()
        }
        rule.onNodeWithTag("radio-extra-details").performClick()
        val next = rule.onNodeWithTag("radio-details-done")
        rule.onNodeWithTag("optional-rssi").performScrollTo().assertIsDisplayed()
        next.assertIsEnabled()
        rule.onNodeWithTag("radio-station").performTextInput("Golan")
        rule.onNodeWithTag("optional-rssi").performTextInput("bogus")
        next.assertIsNotEnabled()
        val field = rule.onNodeWithTag("optional-rssi")
        field.performTextReplacement("00000105x")
        next.assertIsNotEnabled()
        field.performTextReplacement("−115")
        next.assertIsEnabled()
        field.performTextReplacement("١٧٢")
        rule.activityRule.scenario.recreate()
        waitForSurvey()
        rule.onNodeWithTag("optional-rssi").assertTextContains("١٧٢")
        rule.onNodeWithTag("radio-station").assertTextContains("Golan")
        next.assertIsEnabled()
        rule.onNodeWithTag("radio-snr").performScrollTo().performTextInput("−٧٫٢٥")
        val frequency = rule.onNodeWithTag("radio-frequency").performScrollTo()
        frequency.performTextReplacement("0")
        next.assertIsNotEnabled()
        frequency.performTextReplacement("450,125")
        next.assertIsEnabled().performClick()
        rule.onNodeWithTag("GOOD").assertIsDisplayed()
        rule.onNodeWithTag("radio-station").assertDoesNotExist()
        rule.onNodeWithTag("radio-extra-details").performClick()
        rule.onNodeWithTag("radio-station").assertTextContains("Golan")
    }

    @Test fun logCheckShowsLastOutcomeAndBackReturnsToSurvey() {
        waitForSurvey()
        val later = rule.onNodeWithText(rule.activity.getString(R.string.location_later))
        if (later.fetchSemanticsNodeOrNullForTest() != null) later.performClick()
        rule.waitUntil(10_000L) { rule.onAllNodes(hasTestTag("log-check") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        val add = rule.onNodeWithTag("log-check").assertIsDisplayed()
        val search = rule.onNodeWithContentDescription(rule.activity.getString(R.string.search_map)).assertIsDisplayed()
        val addBounds = add.fetchSemanticsNode().boundsInRoot
        val searchBounds = search.fetchSemanticsNode().boundsInRoot
        val mapLayer = rule.onNodeWithTag("map-layer").fetchSemanticsNode().boundsInRoot
        val overflow = rule.onNodeWithContentDescription(rule.activity.getString(R.string.more))
            .fetchSemanticsNode().boundsInRoot
        val recenter = rule.onNodeWithTag("follow-me").fetchSemanticsNode().boundsInRoot
        assertEquals(addBounds.center.y, searchBounds.center.y, 0.5f)
        assertEquals(addBounds.center.x, mapLayer.center.x, 0.5f)
        assertEquals(overflow.center.x, mapLayer.center.x, 0.5f)
        if (recenter.center.y > mapLayer.center.y) {
            assertEquals(recenter.center.x, mapLayer.center.x, 0.5f)
        }
        add.performClick()
        rule.onNodeWithTag("log-check-dialog").assertIsDisplayed()
        rule.onNodeWithTag("NO_CONTACT").performScrollTo().assertIsDisplayed().assertIsEnabled()
        pressBack()
        rule.onNodeWithTag("log-check-dialog").assertDoesNotExist()
        rule.onNodeWithTag("log-check").assertIsDisplayed().assertIsEnabled()
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.search_map)).performClick()
        rule.onNodeWithTag("map-search-input").assertIsDisplayed()
        rule.onNodeWithTag("log-check-dialog").assertDoesNotExist()
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithTag("map-search-input").assertDoesNotExist()
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.search_map)).assertIsDisplayed()
    }

    private fun waitForSurvey() {
        rule.waitUntil(10_000L) {
            rule.onAllNodes(hasTestTag("log-check")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
    }
}
