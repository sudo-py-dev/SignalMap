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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import dev.sudopy.signalmap.SignalMapDimensions as Dimens

internal enum class ThemeChoice(val label: Int) {
    SYSTEM(R.string.system),
    LIGHT(R.string.light),
    DARK(R.string.dark),
}

internal enum class LanguageChoice(val tag: String, val label: Int) {
    SYSTEM("", R.string.system),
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
) {
    BackHandler(onBack = onBack)
    Scaffold(containerColor = Color.Transparent, topBar = {
        GlassToolbar(title = { Text(stringResource(R.string.settings)) }, navigation = {
            GlassIconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
            }
        })
    }) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(Dimens.spaceL),
            verticalArrangement = Arrangement.spacedBy(Dimens.spaceM),
        ) {
            Text(
                stringResource(R.string.appearance),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            ThemePicker(theme, onTheme)
            SettingPicker(
                Icons.Outlined.Layers,
                R.string.osm_default_layer,
                defaultMapLayer,
                listOf(null) + MapLayer.entries,
                { it?.label ?: R.string.layer_follow_theme },
                onMapLayer,
            )
            Spacer(Modifier.height(Dimens.spaceS))
            Text(
                stringResource(R.string.language),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            SettingPicker(Icons.Outlined.Language, R.string.app_language, language, LanguageChoice.entries, LanguageChoice::label, onLanguage)
            GlassAction(onClick = onMapPacks, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.osm_download_area)) }
        }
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
                    Modifier.background(colors.surface.copy(alpha = 0.85f), GlassPanelShape)
                        .border(glassRim(), GlassPanelShape)
                } else {
                    Modifier
                }
                val feedback = when {
                    pressed -> colors.onSurface.copy(alpha = 0.12f)
                    focused -> colors.onSurface.copy(alpha = 0.10f)
                    hovered -> colors.onSurface.copy(alpha = 0.08f)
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
private fun <T> SettingPicker(icon: ImageVector, title: Int, selected: T, choices: List<T>, label: (T) -> Int, onSelect: (T) -> Unit) {
    val view = LocalView.current
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        GlassPanel(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = Dimens.primaryControl)
                    .clickable(role = Role.Button) {
                        view.signalHaptic()
                        open = true
                    }.padding(Dimens.spaceL),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spaceM),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, null)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(label(selected)),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(Dimens.selectionIcon))
            }
        }
        GlassMenu(expanded = open, onDismiss = { open = false }) {
            choices.forEach { item ->
                GlassChoiceItem(stringResource(label(item)), item == selected) {
                    open = false
                    onSelect(item)
                }
            }
        }
    }
}
