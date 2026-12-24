package dev.sudopy.signalmap

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.settings.LanguageChoice
import dev.sudopy.signalmap.settings.SettingsScreen
import dev.sudopy.signalmap.settings.SurveyPreferences
import dev.sudopy.signalmap.settings.ThemeChoice
import dev.sudopy.signalmap.ui.SignalMapTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun languageOffersAutomaticAndManualChoices() {
        showSettings()
        val languageRow = hasText(context.getString(R.string.app_language))
        val automatic = hasText(context.getString(R.string.language_automatic))
        val hebrew = hasText(context.getString(R.string.hebrew))
        val popupItem = hasAnyAncestor(isPopup())
        rule.onNode(languageRow and automatic).assertExists().performClick()
        rule.onNode(popupItem and hebrew).performClick()
        rule.onNode(languageRow and hebrew).assertExists().performClick()
        rule.onNode(popupItem and automatic).performClick()
        rule.onNode(languageRow and automatic).assertExists()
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

    @Test
    fun privacyPolicyOpensThePublicPage() {
        var opened: String? = null
        val uriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                opened = uri
            }
        }
        showSettings(uriHandler = uriHandler)
        rule.onNodeWithText(context.getString(R.string.settings_privacy_policy)).performScrollTo().performClick()
        rule.runOnIdle { assertEquals("https://sudo-py-dev.github.io/SignalMap/privacy.html", opened) }
    }

    private fun showSettings(
        onMapPacks: () -> Unit = {},
        onOpenLocationPermissions: () -> Unit = {},
        uriHandler: UriHandler? = null,
    ) {
        rule.setContent {
            var language by remember { mutableStateOf(LanguageChoice.SYSTEM) }
            var mapLayer by remember { mutableStateOf<MapLayer?>(null) }
            var preferences by remember { mutableStateOf(SurveyPreferences()) }
            CompositionLocalProvider(LocalUriHandler provides (uriHandler ?: LocalUriHandler.current)) {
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
}
