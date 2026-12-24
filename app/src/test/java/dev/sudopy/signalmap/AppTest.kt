package dev.sudopy.signalmap

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.sudopy.signalmap.check.SurveyModel
import dev.sudopy.signalmap.check.text
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.data.mapPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** What a person does in the app, from the first tap to the saved check. */
@RunWith(AndroidJUnit4::class)
class AppTest {
    @get:Rule val rule = createComposeRule()

    private fun open(app: TestApp, canPin: Boolean = false): SurveyModel {
        val survey = app.survey(canPin)
        rule.setContent { App(survey, app.fieldMap) }
        rule.waitForIdle()
        return survey
    }

    private fun tap(tag: String) = rule.onNodeWithTag(tag).performClick()

    private fun tapText(text: String) = rule.onNodeWithText(text).performClick()

    @Test fun oneTapSavesACheck() {
        val app = TestApp()
        open(app)
        tap("log-GOOD")
        rule.onNodeWithTag("notice").assertExists()
        assertEquals(Result.GOOD, app.store.load().single().result)
    }

    @Test fun aShakyDoubleTapSavesOneCheck() {
        val app = TestApp()
        open(app)
        tap("log-GOOD")
        tap("log-GOOD")
        rule.waitForIdle()
        assertEquals(1, app.store.load().size)
    }

    @Test fun locationIsAskedAtTheFirstCheckAndNotAtTheStart() {
        val app = TestApp(allowLocation = false)
        open(app)
        rule.onNode(isDialog()).assertDoesNotExist()
        tap("log-WEAK")
        rule.onNodeWithText(app.text(R.string.location_intro)).assertExists()
        assertTrue(app.store.load().isEmpty())
        tapText(app.text(R.string.location_save_without))
        rule.waitForIdle()
        assertEquals(Result.WEAK, app.store.load().single().result)
        rule.mainClock.advanceTimeBy(1_000)
        android.os.SystemClock.sleep(1_000)
        tap("log-GOOD")
        rule.onNode(isDialog()).assertDoesNotExist()
        assertEquals(2, app.store.load().size)
    }

    @Test fun typedDetailsSurviveBackAndGoIntoTheNextCheckOnly() {
        val app = TestApp()
        open(app)
        tap("radio-details")
        rule.onNodeWithTag("radio-station").performScrollTo().performTextReplacement("North, 2")
        rule.onNodeWithTag("optional-rssi").performScrollTo().performTextReplacement("-97")
        pressBack()
        rule.onNodeWithTag("radio-station").assertDoesNotExist()
        tap("radio-details")
        rule.onNodeWithTag("radio-station").assertTextContains("North, 2")
        tap("radio-details-done")
        tap("log-GOOD")
        rule.waitForIdle()
        val check = app.store.load().single()
        assertEquals("North, 2" to -97, check.station to check.rawRssi)
        tap("radio-details")
        rule.onNode(hasTestTag("radio-station") and hasSetTextAction()).assertTextContains("")
    }

    @Test fun aWrongReadingOpensTheDetailsInsteadOfBeingLost() {
        val app = TestApp()
        open(app)
        tap("radio-details")
        rule.onNodeWithTag("optional-rssi").performScrollTo().performTextReplacement("bad")
        rule.onNodeWithTag("radio-details-done").assertIsNotEnabled()
        pressBack()
        tap("log-GOOD")
        rule.onNodeWithTag("optional-rssi").assertTextContains("bad")
        assertTrue(app.store.load().isEmpty())
    }

    @Test fun undoGivesTheTypedDetailsBack() {
        val app = TestApp()
        open(app)
        tap("radio-details")
        rule.onNodeWithTag("radio-station").performScrollTo().performTextReplacement("North")
        tap("radio-details-done")
        tap("log-GOOD")
        tap("notice-action")
        rule.waitForIdle()
        assertTrue(app.store.load().isEmpty())
        tap("radio-details")
        rule.onNodeWithTag("radio-station").assertTextContains("North")
    }

    @Test fun typedDetailsAndThePickedSpotSurviveTurningThePhone() {
        val app = TestApp()
        val survey = app.survey(canPin = false)
        val restoration = StateRestorationTester(rule)
        restoration.setContent { App(survey, app.fieldMap) }
        rule.runOnIdle { app.map?.onPick?.invoke(32.1, 34.8) }
        tap("radio-details")
        rule.onNodeWithTag("radio-station").performScrollTo().performTextReplacement("North")
        restoration.emulateSavedInstanceStateRestore()
        rule.onNodeWithTag("radio-station").assertTextContains("North")
        tap("radio-details-done")
        rule.onNodeWithTag("picked-point").assertExists()
        tap("log-GOOD")
        rule.waitForIdle()
        assertTrue(requireNotNull(app.store.load().single().fix).pickedOnMap)
    }

    @Test fun aSavedCheckIsDeletedAtOnceAndUndoBringsItBack() {
        val app = TestApp()
        val saved = app.store.save(Check(0, 1, Result.WEAK, 100, mapPoint(32.1, 34.8)))
        open(app)
        rule.onNodeWithContentDescription(app.text(R.string.saved_checks)).performClick()
        tap("check-${saved.id}")
        tap("delete-check")
        rule.waitForIdle()
        assertTrue(app.store.load().isEmpty())
        tap("notice-action")
        rule.onNodeWithTag("check-${saved.id}").assertExists()
        assertEquals(listOf(saved), app.store.load())
    }

    @Test fun exportHasOneEntryAndPicturesNeedAPinnedCheck() {
        val app = TestApp()
        app.store.save(Check(0, 1, Result.WEAK, 100, null))
        open(app)
        rule.onNodeWithContentDescription(app.text(R.string.more)).performClick()
        tapText(app.text(R.string.export))
        rule.onNodeWithText(app.text(R.string.image_export)).assertIsNotEnabled()
        rule.onNodeWithText(app.text(R.string.export_spreadsheet)).assertIsEnabled().performClick()
        rule.onNodeWithText(app.text(R.string.export_csv)).assertExists()
        rule.onNodeWithText(app.text(R.string.share_csv)).assertExists()
    }

    @Test fun backFromAboutReturnsToSettingsAndThenToTheMap() {
        val app = TestApp()
        open(app)
        rule.onNodeWithContentDescription(app.text(R.string.more)).performClick()
        tapText(app.text(R.string.settings))
        rule.onNodeWithText(app.text(R.string.settings_about)).performScrollTo().performClick()
        rule.onNodeWithText(app.text(R.string.about_source)).assertExists()
        pressBack()
        rule.onAllNodesWithText(app.text(R.string.settings_map)).fetchSemanticsNodes().isNotEmpty().let(::assertTrue)
        pressBack()
        rule.onNodeWithTag("log-check").assertExists()
    }

    @Test fun anEndedSurveyShowsOneButtonToStartTheNext() {
        val app = TestApp()
        open(app)
        tap("log-GOOD")
        rule.onNodeWithContentDescription(app.text(R.string.more)).performClick()
        tapText(app.text(R.string.end_survey))
        rule.onNodeWithTag("log-check").assertDoesNotExist()
        rule.runOnIdle { app.map?.onPick?.invoke(32.1, 34.8) }
        rule.runOnIdle { assertNull(app.scene?.picked) }
        tap("start-survey")
        rule.onNodeWithTag("log-GOOD").assertIsEnabled()
    }

    @Test fun theLicenseInTheAppIsTheLicenseOfTheProject() {
        val app = TestApp()
        val shown = app.context.resources.openRawResource(R.raw.license).bufferedReader().readText()
        assertEquals(java.io.File("../LICENSE").readText(), shown)
    }
}
