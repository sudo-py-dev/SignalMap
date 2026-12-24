package dev.sudopy.signalmap

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.sudopy.signalmap.settings.ThemeChoice
import dev.sudopy.signalmap.settings.ThemePicker
import dev.sudopy.signalmap.ui.SignalMapTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemePickerFeedbackTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun rtlThemeTilesSelectOnReleaseWithoutRepeatingTheSameSelection() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val changes = mutableListOf<ThemeChoice>()
        rule.setContent {
            var theme by remember { mutableStateOf(ThemeChoice.SYSTEM) }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                SignalMapTheme(dark = theme == ThemeChoice.DARK) {
                    ThemePicker(theme) {
                        changes += it
                        theme = it
                    }
                }
            }
        }
        val dark = rule.onNodeWithText(context.getString(R.string.dark))
        dark.performTouchInput { down(center) }
        rule.runOnIdle { assertEquals(emptyList<ThemeChoice>(), changes) }
        dark.performTouchInput { up() }
        dark.assertIsSelected()
        dark.performTouchInput { click(center) }
        rule.runOnIdle { assertEquals(listOf(ThemeChoice.DARK), changes) }
    }
}
