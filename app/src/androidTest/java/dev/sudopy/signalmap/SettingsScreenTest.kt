package dev.sudopy.signalmap

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SettingsScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun languageOffersAutomaticAndManualChoices() {
        showSettings()
        rule.onNodeWithText(context.getString(R.string.language_automatic)).assertExists()
        rule.onNodeWithText(context.getString(R.string.app_language)).performClick()
        rule.onNodeWithText(context.getString(R.string.hebrew)).performClick()
        rule.onNodeWithText(context.getString(R.string.hebrew)).assertExists()
        rule.onNodeWithText(context.getString(R.string.app_language)).performClick()
        rule.onNodeWithText(context.getString(R.string.language_automatic)).performClick()
        // "Same as phone" says it in one line; there is no separate hint any more.
        rule.onNodeWithText(context.getString(R.string.language_automatic)).assertExists()
    }

    @Test
    fun surveyAndExportOptionsActIndependently() {
        var permissionOpens = 0
        showSettings(onOpenLocationPermissions = { permissionOpens++ })
        val awake = rule.onNodeWithText(context.getString(R.string.settings_keep_awake)).performScrollTo()
        awake.assertIsOff().performClick().assertIsOn()
        rule.onNodeWithText(context.getString(R.string.settings_location_permissions)).performScrollTo().performClick()
        val grid = rule.onNodeWithText(context.getString(R.string.image_grid)).performScrollTo()
        grid.assertIsOn().performClick().assertIsOff()
        val rssi = rule.onNodeWithText(context.getString(R.string.image_rssi)).performScrollTo()
        rssi.assertIsOff().performClick().assertIsOn()
        rule.onNodeWithText(context.getString(R.string.settings_keep_awake)).performScrollTo().assertIsOn()
        rule.runOnIdle { assertEquals(1, permissionOpens) }
    }

    @Test
    fun mapCardOffersTheExistingLayersAndPackPicker() {
        var packOpens = 0
        showSettings(onMapPacks = { packOpens++ })
        rule.onNodeWithText(context.getString(R.string.osm_default_layer)).performScrollTo().performClick()
        rule.onNodeWithText(context.getString(R.string.osm_layer_dark)).performClick()
        rule.onNodeWithText(context.getString(R.string.osm_layer_dark)).assertExists()
        rule.onNodeWithText(context.getString(R.string.osm_default_layer)).performClick()
        rule.onNodeWithText(context.getString(R.string.layer_follow_theme)).performClick()
        rule.onNodeWithText(context.getString(R.string.layer_follow_theme)).assertExists()
        rule.onNodeWithText(context.getString(R.string.osm_offline_maps)).performScrollTo().performClick()
        rule.runOnIdle { assertEquals(1, packOpens) }
    }

    private fun showSettings(onMapPacks: () -> Unit = {}, onOpenLocationPermissions: () -> Unit = {}) {
        rule.setContent {
            var language by remember { mutableStateOf(LanguageChoice.SYSTEM) }
            var mapLayer by remember { mutableStateOf<MapLayer?>(null) }
            var preferences by remember { mutableStateOf(SurveyPreferences()) }
            SignalMapTheme(dark = true) {
                SettingsScreen(
                    theme = ThemeChoice.SYSTEM,
                    language = language,
                    surveyPreferences = preferences,
                    defaultMapLayer = mapLayer,
                    onBack = {},
                    onTheme = {},
                    onLanguage = { language = it },
                    onSurveyPreferences = { preferences = it },
                    onMapLayer = { mapLayer = it },
                    onMapPacks = onMapPacks,
                    onOpenLocationPermissions = onOpenLocationPermissions,
                )
            }
        }
    }
}
