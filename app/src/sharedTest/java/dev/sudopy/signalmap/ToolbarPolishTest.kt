package dev.sudopy.signalmap

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.sudopy.signalmap.home.MoreMenu
import dev.sudopy.signalmap.project.ProjectPickerButton
import dev.sudopy.signalmap.settings.LanguageChoice
import dev.sudopy.signalmap.settings.SettingsScreen
import dev.sudopy.signalmap.settings.ThemeChoice
import dev.sudopy.signalmap.ui.GlassToolbar
import dev.sudopy.signalmap.ui.SignalMapTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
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
    fun moreDropdownOpensInRtlAndHidesUnavailableActions() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var settingsOpens = 0
        var imports = 0
        val settings = context.getString(R.string.settings)
        val importCsv = context.getString(R.string.import_csv)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                SignalMapTheme(dark = true) {
                    MoreMenu(
                        enabled = true,
                        overContent = true,
                        locationNeeded = true,
                        surveyCanEnd = false,
                        imageAvailable = false,
                        csvAvailable = false,
                        onSettings = { settingsOpens++ },
                        onLocation = {},
                        onEndSurvey = {},
                        onImage = {},
                        onStreetPages = {},
                        onCsv = {},
                        onShare = {},
                        onImportCsv = { imports++ },
                    )
                }
            }
        }
        rule.onNodeWithText(settings).assertDoesNotExist()
        rule.onNodeWithText(importCsv).assertDoesNotExist()
        rule.onNodeWithContentDescription(context.getString(R.string.more)).performClick()
        rule.onNodeWithText(context.getString(R.string.enable_location)).assertExists()
        rule.onNodeWithText(context.getString(R.string.end_survey)).assertDoesNotExist()
        rule.onNodeWithText(context.getString(R.string.share_png)).assertDoesNotExist()
        rule.onNodeWithText(context.getString(R.string.share_csv)).assertDoesNotExist()
        rule.onNodeWithText(importCsv).performClick()
        rule.onNodeWithText(importCsv).assertDoesNotExist()
        rule.onNodeWithContentDescription(context.getString(R.string.more)).performClick()
        rule.onNodeWithText(settings).performClick()
        rule.onNodeWithText(settings).assertDoesNotExist()
        rule.runOnIdle { assertEquals(1, settingsOpens) }
        rule.runOnIdle { assertEquals(1, imports) }
    }
}
