package dev.sudopy.signalmap

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.sudopy.signalmap.data.AppPreferences
import dev.sudopy.signalmap.data.SurveyPreferences
import dev.sudopy.signalmap.data.ThemeChoice
import dev.sudopy.signalmap.location.LocationAccess
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.settings.AboutScreen
import dev.sudopy.signalmap.settings.LanguageChoice
import dev.sudopy.signalmap.settings.SettingsScreen
import dev.sudopy.signalmap.ui.SignalMapTheme
import dev.sudopy.signalmap.update.Updates
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val saved = context.getSharedPreferences("appearance", 0)
    private val before = saved.all

    @After
    fun putChoicesBack() {
        saved.edit().clear().commit()
        val editor = saved.edit()
        before.forEach { (key, value) -> if (value is Boolean) editor.putBoolean(key, value) else editor.putString(key, value as String?) }
        editor.commit()
    }

    @Test
    fun everyLanguageCanBeChosen() {
        showSettings()
        rule.onNodeWithText(context.getString(R.string.app_language)).performClick()
        LanguageChoice.entries.forEach { rule.onNode(hasAnyAncestor(isPopup()) and hasText(context.getString(it.label))).assertExists() }
    }

    @Test
    fun themeIsChosenFromItsRowAndKept() {
        val preferences = showSettings()
        rule.onNodeWithText(context.getString(R.string.theme_title)).performClick()
        rule.onNodeWithText(context.getString(R.string.dark)).performClick()
        rule.runOnIdle {
            assertEquals(ThemeChoice.DARK, preferences.theme)
            assertEquals(ThemeChoice.DARK, AppPreferences(context).theme)
        }
    }

    @Test
    fun surveyAndImageOptionsActIndependentlyAndAreKept() {
        showSettings()
        rule.onNodeWithText(context.getString(R.string.settings_keep_awake)).performScrollTo().assertIsOff().performClick().assertIsOn()
        rule.onNodeWithText(context.getString(R.string.image_grid)).performScrollTo().assertIsOn().performClick().assertIsOff()
        rule.onNodeWithText(context.getString(R.string.image_rssi)).performScrollTo().assertIsOff().performClick().assertIsOn()
        rule.onNodeWithText(context.getString(R.string.settings_keep_awake)).performScrollTo().assertIsOn()
        rule.runOnIdle { assertEquals(SurveyPreferences(keepScreenOn = true, exportGrid = false, exportRssi = true), AppPreferences(context).survey) }
    }

    @Test
    fun mapGroupOffersEveryMapStyleAndTheOfflineMaps() {
        var opened = 0
        showSettings(onMaps = { opened++ })
        val style = context.getString(R.string.osm_default_layer)
        rule.onNodeWithText(style).performScrollTo().performClick()
        rule.onNodeWithText(context.getString(R.string.osm_layer_dark)).performClick()
        rule.runOnIdle { assertEquals(MapLayer.DARK, AppPreferences(context).mapLayer) }
        rule.onNodeWithText(style).performClick()
        rule.onNodeWithText(context.getString(R.string.layer_follow_theme)).performClick()
        rule.runOnIdle { assertEquals(null, AppPreferences(context).mapLayer) }
        rule.onNodeWithText(context.getString(R.string.osm_offline_maps)).performScrollTo().performClick()
        rule.runOnIdle { assertEquals(1, opened) }
    }

    @Test
    fun aboutOpensTheSourceAndThePrivacyPolicy() {
        val opened = mutableListOf<String>()
        rule.setContent {
            CompositionLocalProvider(LocalUriHandler provides links(opened::add)) {
                SignalMapTheme(dark = false) { AboutScreen(onLicense = {}, onBack = {}) }
            }
        }
        rule.onNodeWithText(context.getString(R.string.about_source)).performScrollTo().performClick()
        rule.onNodeWithText(context.getString(R.string.settings_privacy_policy)).performScrollTo().performClick()
        rule.runOnIdle {
            assertEquals(listOf("https://github.com/sudo-py-dev/SignalMap", "https://sudo-py-dev.github.io/SignalMap/privacy.html"), opened)
        }
    }

    @Test
    fun aPhoneWithoutABrowserShowsTheAddress() {
        rule.setContent {
            CompositionLocalProvider(LocalUriHandler provides links { throw IllegalArgumentException() }) {
                SignalMapTheme(dark = false) { AboutScreen(onLicense = {}, onBack = {}) }
            }
        }
        rule.onNodeWithText(context.getString(R.string.settings_privacy_policy)).performScrollTo().performClick()
        rule.onNodeWithText("https://sudo-py-dev.github.io/SignalMap/privacy.html", substring = true).assertExists()
    }

    private fun links(open: (String) -> Unit) = object : UriHandler {
        override fun openUri(uri: String) = open(uri)
    }

    private fun showSettings(onMaps: () -> Unit = {}): AppPreferences {
        saved.edit().clear().commit()
        val preferences = AppPreferences(context)
        rule.setContent {
            SignalMapTheme(dark = true) {
                SettingsScreen(preferences, Updates(context, supported = true) { null }, null, LocationAccess(context, preferences), onMaps = onMaps, onAbout = {}, onBack = {})
            }
        }
        return preferences
    }
}
