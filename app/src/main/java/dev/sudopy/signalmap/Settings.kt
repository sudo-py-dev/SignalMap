package dev.sudopy.signalmap

import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.sudopy.signalmap.SignalMapDimensions as Dimens

internal enum class ThemeChoice(val label: Int) {
    SYSTEM(R.string.system),
    LIGHT(R.string.light),
    DARK(R.string.dark),
}

internal enum class LanguageChoice(val tag: String, val label: Int) {
    SYSTEM("", R.string.language_automatic),
    ENGLISH("en", R.string.english),
    HEBREW("he", R.string.hebrew),
    ARABIC("ar", R.string.arabic),
    ;

    companion object {
        fun current() = when (AppCompatDelegate.getApplicationLocales()[0]?.language) {
            "en" -> ENGLISH
            "he", "iw" -> HEBREW
            "ar" -> ARABIC
            else -> SYSTEM
        }
    }
}

internal data class SurveyPreferences(
    val keepScreenOn: Boolean = false,
    val exportGrid: Boolean? = null,
    val exportRssi: Boolean = false,
) {
    fun imageLayers(hasMap: Boolean) = ImageLayers(grid = exportGrid ?: !hasMap, rssi = exportRssi)
}

@Composable
internal fun SettingsScreen(
    theme: ThemeChoice,
    language: LanguageChoice,
    defaultMapLayer: MapLayer?,
    onMapLayer: (MapLayer?) -> Unit,
    onMapPacks: () -> Unit,
    onBack: () -> Unit,
    onTheme: (ThemeChoice) -> Unit,
    onLanguage: (LanguageChoice) -> Unit,
    surveyPreferences: SurveyPreferences = SurveyPreferences(),
    hasOfflineMap: Boolean = false,
    onSurveyPreferences: (SurveyPreferences) -> Unit = {},
    onOpenLocationPermissions: () -> Unit = {},
) {
    BackHandler(onBack = onBack)
    Scaffold(containerColor = Color.Transparent, topBar = {
        GlassToolbar(title = { Text(stringResource(R.string.settings)) }, navigation = {
            GlassIconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
            }
        })
    }) { insets ->
        Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.testTag("settings-content").widthIn(max = Dimens.contentMaxWidth).fillMaxSize().verticalScroll(rememberScrollState()).padding(Dimens.spaceL),
                verticalArrangement = Arrangement.spacedBy(Dimens.spaceL),
            ) {
                SettingsSection(R.string.appearance) {
                    ThemePicker(theme, onTheme)
                    GlassPanel(Modifier.fillMaxWidth()) {
                        SettingPicker(
                            Icons.Outlined.Language,
                            R.string.app_language,
                            language,
                            LanguageChoice.entries,
                            LanguageChoice::label,
                            onLanguage,
                            hint = R.string.language_device_hint.takeIf { language == LanguageChoice.SYSTEM },
                        )
                    }
                }
                SettingsSection(R.string.settings_map) {
                    SettingsCard {
                        SettingPicker(
                            Icons.Outlined.Layers,
                            R.string.osm_default_layer,
                            defaultMapLayer,
                            listOf(null) + MapLayer.entries,
                            { it?.label ?: R.string.layer_follow_theme },
                            onMapLayer,
                        )
                        GlassDivider(Modifier.padding(horizontal = Dimens.spaceL))
                        SettingsLink(Icons.Outlined.Download, R.string.osm_download_area, onClick = onMapPacks)
                    }
                }
                SettingsSection(R.string.settings_survey) {
                    SettingsCard {
                        SettingsToggle(Icons.Outlined.PhoneAndroid, R.string.settings_keep_awake, surveyPreferences.keepScreenOn, R.string.settings_keep_awake_hint) {
                            onSurveyPreferences(surveyPreferences.copy(keepScreenOn = it))
                        }
                        GlassDivider(Modifier.padding(horizontal = Dimens.spaceL))
                        SettingsLink(Icons.Outlined.LocationOn, R.string.settings_location_permissions, R.string.settings_location_permissions_hint, onOpenLocationPermissions)
                    }
                }
                SettingsSection(R.string.settings_export_defaults) {
                    SettingsCard {
                        SettingsToggle(Icons.Outlined.GridOn, R.string.image_grid, surveyPreferences.imageLayers(hasOfflineMap).grid) {
                            onSurveyPreferences(surveyPreferences.copy(exportGrid = it))
                        }
                        GlassDivider(Modifier.padding(horizontal = Dimens.spaceL))
                        SettingsToggle(Icons.Outlined.SignalCellularAlt, R.string.image_rssi, surveyPreferences.exportRssi) {
                            onSurveyPreferences(surveyPreferences.copy(exportRssi = it))
                        }
                    }
                }
                SettingsSection(R.string.settings_about) {
                    SettingsCard {
                        SettingsRow(Icons.Outlined.Info, R.string.settings_version) {
                            Text(BuildConfig.VERSION_NAME, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(title: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
        Text(
            stringResource(title),
            Modifier.padding(horizontal = Dimens.spaceM).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        content()
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    GlassPanel(Modifier.fillMaxWidth()) { Column(content = content) }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: Int,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    hint: Int? = null,
    trailing: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.primaryControl).then(modifier)
            .padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceM),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spaceM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spaceXs)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (hint != null) Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}

@Composable
private fun SettingsLink(icon: ImageVector, title: Int, hint: Int? = null, onClick: () -> Unit) {
    val view = LocalView.current
    SettingsRow(
        icon,
        title,
        Modifier.clickable(role = Role.Button) {
            view.signalHaptic()
            onClick()
        },
        hint = hint,
    ) {
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
    }
}

@Composable
private fun SettingsToggle(icon: ImageVector, title: Int, checked: Boolean, hint: Int? = null, onChange: (Boolean) -> Unit) {
    val view = LocalView.current
    SettingsRow(
        icon,
        title,
        Modifier.toggleable(checked, role = Role.Switch) {
            view.signalToggle(it)
            onChange(it)
        },
        hint = hint,
    ) {
        GlassSwitchMark(checked)
    }
}

@Composable
internal fun ThemePicker(theme: ThemeChoice, onTheme: (ThemeChoice) -> Unit) {
    val view = LocalView.current
    val title = stringResource(R.string.theme_title)
    GlassPanel(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().selectableGroup().semantics { contentDescription = title }.height(IntrinsicSize.Min).padding(Dimens.spaceXs),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spaceXs),
        ) {
            ThemeChoice.entries.forEach { choice ->
                val selected = theme == choice
                val colors = MaterialTheme.colorScheme
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val hovered by interaction.collectIsHoveredAsState()
                val focused by interaction.collectIsFocusedAsState()
                val selection = if (selected) {
                    Modifier.background(colors.surface.copy(alpha = SignalMapAlpha.panel), GlassPanelShape)
                        .border(glassRim(), GlassPanelShape)
                } else {
                    Modifier
                }
                val feedback = when {
                    pressed -> colors.onSurface.copy(alpha = SignalMapAlpha.statePressed)
                    focused -> colors.onSurface.copy(alpha = SignalMapAlpha.stateFocused)
                    hovered -> colors.onSurface.copy(alpha = SignalMapAlpha.stateHovered)
                    else -> Color.Transparent
                }
                Box(Modifier.weight(1f).clip(GlassPanelShape).then(selection)) {
                    Column(
                        Modifier.fillMaxSize()
                            .background(feedback, GlassPanelShape)
                            .selectable(
                                selected = selected,
                                interactionSource = interaction,
                                indication = null,
                                role = Role.RadioButton,
                            ) {
                                if (!selected) {
                                    view.signalHaptic()
                                    onTheme(choice)
                                }
                            }.padding(horizontal = Dimens.spaceXs, vertical = Dimens.spaceL),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Dimens.spaceS),
                    ) {
                        val icon = when (choice) {
                            ThemeChoice.SYSTEM -> Icons.Outlined.BrightnessAuto
                            ThemeChoice.LIGHT -> Icons.Outlined.LightMode
                            ThemeChoice.DARK -> Icons.Outlined.DarkMode
                        }
                        Icon(icon, null, tint = if (selected) colors.tertiary else colors.onSurfaceVariant)
                        Text(
                            stringResource(choice.label),
                            modifier = Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                        )
                    }
                    if (selected) Icon(Icons.Outlined.CheckCircle, null, Modifier.align(Alignment.TopEnd).padding(Dimens.spaceS).size(Dimens.spaceL), tint = colors.tertiary)
                }
            }
        }
    }
}

@Composable
private fun <T> SettingPicker(
    icon: ImageVector,
    title: Int,
    selected: T,
    choices: List<T>,
    label: (T) -> Int,
    onSelect: (T) -> Unit,
    hint: Int? = null,
) {
    val view = LocalView.current
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        SettingsRow(
            icon,
            title,
            Modifier.clickable(role = Role.Button) {
                view.signalHaptic()
                open = true
            },
            subtitle = stringResource(label(selected)),
            hint = hint,
        ) {
            Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(Dimens.selectionIcon))
        }
        GlassMenu(expanded = open, onDismiss = { open = false }) {
            choices.forEach { item ->
                GlassChoiceItem(stringResource(label(item)), item == selected) {
                    open = false
                    if (item != selected) onSelect(item)
                }
            }
        }
    }
}
