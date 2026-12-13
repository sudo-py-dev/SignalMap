package dev.sudopy.signalmap

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ToolbarPolishTest {
    @Test
    fun settingsSwitchesGlassThemesInRtl() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        rule.setContent {
            var theme by remember { mutableStateOf(ThemeChoice.SYSTEM) }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                SignalMapTheme(dark = theme == ThemeChoice.DARK) {
                    SettingsScreen(theme, LanguageChoice.SYSTEM, null, {}, {}, {}, { theme = it }, {})
                }
            }
        }
        for (choice in listOf(ThemeChoice.LIGHT, ThemeChoice.DARK, ThemeChoice.SYSTEM)) {
            val option = rule.onNode(hasText(context.getString(choice.label)) and isSelectable())
            option.performClick().assertIsSelected()
            if (InstrumentationRegistry.getArguments().getString("captureTheme") == "true") {
                val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
                context.cacheDir.resolve("theme-${choice.name}.png").outputStream().use {
                    bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                }
            }
        }
    }

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun projectPickerCanBeOpenedInRtl() {
        val label = "פרויקט בדיקת קליטה בצפון"
        var opens = 0
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                SignalMapTheme(dark = true) {
                    GlassToolbar(title = { ProjectPickerButton(label, ready = true, enabled = true, overContent = true) { opens++ } })
                }
            }
        }
        rule.onNodeWithTag("project-picker").performClick()
        rule.runOnIdle { assertEquals(1, opens) }
    }

    @Test
    fun moreDisablesUnavailableActionsAndClosesBeforeOpeningSettings() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val events = mutableListOf<String>()
        rule.setContent {
            SignalMapTheme(dark = true) {
                var showing by remember { mutableStateOf(true) }
                Column {
                    if (showing) {
                        MoreSheet(
                            locationNeeded = true,
                            surveyCanEnd = false,
                            imageAvailable = false,
                            csvAvailable = false,
                            onDismiss = {
                                events += "close"
                                showing = false
                            },
                            onSettings = { events += "settings" },
                            onLocation = {},
                            onEndSurvey = {},
                            onImage = {},
                            onCsv = {},
                            onShare = {},
                        )
                    } else {
                        Text("Sheet closed")
                    }
                }
            }
        }
        rule.onNodeWithText(context.getString(R.string.end_survey)).assertIsNotEnabled()
        rule.onNodeWithText(context.getString(R.string.share_png)).assertIsNotEnabled()
        rule.onNodeWithText(context.getString(R.string.share_csv)).assertIsNotEnabled()
        rule.onNodeWithText(context.getString(R.string.settings)).performClick()
        rule.onNodeWithText("Sheet closed").assertExists()
        rule.runOnIdle { assertEquals(listOf("close", "settings"), events) }
    }
}
