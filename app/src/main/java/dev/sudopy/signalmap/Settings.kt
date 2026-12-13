package dev.sudopy.signalmap

import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
    defaultMapLayer: MapLayer,
    onMapLayer: (MapLayer) -> Unit,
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
            SettingPicker(Icons.Outlined.Palette, R.string.theme_title, theme, ThemeChoice.entries, ThemeChoice::label, onTheme)
            Spacer(Modifier.height(Dimens.spaceS))
            Text(
                stringResource(R.string.language),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            SettingPicker(Icons.Outlined.Language, R.string.app_language, language, LanguageChoice.entries, LanguageChoice::label, onLanguage)
            SettingPicker(Icons.Outlined.Palette, R.string.osm_default_layer, defaultMapLayer, MapLayer.entries, MapLayer::label, onMapLayer)
            TextButton(onClick = onMapPacks) { Text(stringResource(R.string.osm_download_area)) }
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
