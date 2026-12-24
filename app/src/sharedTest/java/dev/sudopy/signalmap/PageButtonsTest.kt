package dev.sudopy.signalmap

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.sudopy.signalmap.export.PageButtons
import dev.sudopy.signalmap.ui.SignalMapTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PageButtonsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val page = mutableIntStateOf(0)
    private val count = mutableIntStateOf(2)
    private val enabled = mutableStateOf(true)

    private fun show() = rule.setContent {
        SignalMapTheme(dark = false) { PageButtons(page.intValue, count.intValue, enabled.value) { page.intValue = it } }
    }

    private val previous get() = rule.onNodeWithText(rule.activity.getString(R.string.image_street_previous))
    private val next get() = rule.onNodeWithText(rule.activity.getString(R.string.image_street_next))

    @Test fun buttonsMoveBetweenPagesAndStopAtBothEnds() {
        show()
        previous.assertIsNotEnabled()
        next.assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(1, page.intValue) }
        next.assertIsNotEnabled()
        previous.assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(0, page.intValue) }
    }

    @Test fun buttonsWaitWhileSavingAndAreGoneForOnePage() {
        show()
        rule.runOnIdle { enabled.value = false }
        next.assertIsNotEnabled()
        rule.runOnIdle { count.intValue = 1 }
        next.assertDoesNotExist()
        previous.assertDoesNotExist()
    }
}
