package dev.sudopy.signalmap.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.core.os.LocaleListCompat
import dev.sudopy.signalmap.BuildConfig
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.data.AppPreferences
import dev.sudopy.signalmap.data.ThemeChoice
import dev.sudopy.signalmap.export.imageLayers
import dev.sudopy.signalmap.location.LocationAccess
import dev.sudopy.signalmap.map.MapLayer
import dev.sudopy.signalmap.offline.MapRegion
import dev.sudopy.signalmap.ui.GlassGroup
import dev.sudopy.signalmap.ui.GlassLinkRow
import dev.sudopy.signalmap.ui.GlassToggleRow
import dev.sudopy.signalmap.update.UpdateSettings
import dev.sudopy.signalmap.update.Updates

private const val FEEDBACK_URL = "https://github.com/sudo-py-dev/SignalMap/issues"

@Composable
internal fun SettingsScreen(
    preferences: AppPreferences,
    updates: Updates,
    region: MapRegion?,
    access: LocationAccess,
    onMaps: () -> Unit,
    onAbout: () -> Unit,
    onBack: () -> Unit,
) = SettingsPage(R.string.settings, onBack) {
    GlassGroup(R.string.appearance) {
        SettingPicker(Icons.Outlined.Contrast, R.string.theme_title, preferences.theme, ThemeChoice.entries, ThemeChoice::label, preferences::chooseTheme)
        SettingsLine()
        SettingPicker(Icons.Outlined.Language, R.string.app_language, LanguageChoice.current(), LanguageChoice.entries, LanguageChoice::label) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(it.tag))
        }
    }
    GlassGroup(R.string.settings_map) {
        SettingPicker(
            Icons.Outlined.Layers,
            R.string.osm_default_layer,
            preferences.mapLayer,
            listOf(null) + MapLayer.entries,
            { it?.label ?: R.string.layer_follow_theme },
            preferences::chooseMapLayer,
        )
        SettingsLine()
        GlassLinkRow(Icons.Outlined.Download, stringResource(R.string.osm_offline_maps), stringResource(region?.label ?: R.string.osm_map_overview_short), onClick = onMaps)
    }
    val survey = preferences.survey
    GlassGroup(R.string.settings_survey) {
        GlassToggleRow(Icons.Outlined.PhoneAndroid, stringResource(R.string.settings_keep_awake), survey.keepScreenOn, stringResource(R.string.settings_keep_awake_hint)) {
            preferences.saveSurvey(survey.copy(keepScreenOn = it))
        }
        SettingsLine()
        GlassLinkRow(
            Icons.Outlined.LocationOn,
            stringResource(R.string.settings_location_permissions),
            stringResource(if (access.allowed) R.string.location_state_on else R.string.location_state_off),
            trailingIcon = Icons.AutoMirrored.Outlined.OpenInNew,
            onClick = access::openAppSettings,
        )
    }
    GlassGroup(R.string.settings_export_defaults) {
        GlassToggleRow(Icons.Outlined.GridOn, stringResource(R.string.image_grid), survey.imageLayers(region != null).grid) {
            preferences.saveSurvey(survey.copy(exportGrid = it))
        }
        SettingsLine()
        GlassToggleRow(Icons.Outlined.SignalCellularAlt, stringResource(R.string.image_rssi), survey.exportRssi) {
            preferences.saveSurvey(survey.copy(exportRssi = it))
        }
    }
    UpdateSettings(updates)
    val open = rememberLinkOpener()
    GlassGroup(R.string.settings_support) {
        GlassLinkRow(Icons.Outlined.Feedback, stringResource(R.string.settings_feedback), trailingIcon = Icons.AutoMirrored.Outlined.OpenInNew) { open(FEEDBACK_URL) }
        SettingsLine()
        GlassLinkRow(Icons.Outlined.Info, stringResource(R.string.settings_about), BuildConfig.VERSION_NAME, onClick = onAbout)
    }
}
