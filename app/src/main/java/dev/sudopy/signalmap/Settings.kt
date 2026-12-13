package dev.sudopy.signalmap

import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(
    theme: ThemeChoice,
    language: LanguageChoice,
    onBack: () -> Unit,
    onTheme: (ThemeChoice) -> Unit,
    onLanguage: (LanguageChoice) -> Unit,
) {
    var choice by remember { mutableStateOf(0) }
    BackHandler(onBack = onBack)
    Scaffold(containerColor = Color.Transparent, topBar = {
        TopAppBar(title = { Text(stringResource(R.string.settings)) }, navigationIcon = {
            GlassIconButton(onClick = onBack, modifier = Modifier.padding(start = Dimens.spaceL, end = Dimens.spaceS)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
            }
        }, colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent))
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
            SettingRow(Icons.Default.Palette, R.string.theme_title, theme.label) { choice = R.string.theme_title }
            Spacer(Modifier.height(Dimens.spaceS))
            Text(
                stringResource(R.string.language),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            SettingRow(Icons.Default.Language, R.string.app_language, language.label) { choice = R.string.app_language }
        }
    }
    if (choice != 0) {
        val chooseTheme = choice == R.string.theme_title
        val view = LocalView.current
        GlassDialog(onDismiss = { choice = 0 }, title = { Text(stringResource(choice)) }, text = {
            Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                if (chooseTheme) {
                    ThemeChoice.entries.forEach { item ->
                        ChoiceRow(item.label, item == theme) {
                            choice = 0
                            onTheme(item)
                        }
                    }
                } else {
                    LanguageChoice.entries.forEach { item ->
                        ChoiceRow(item.label, item == language) {
                            choice = 0
                            onLanguage(item)
                        }
                    }
                }
            }
        }, confirmButton = {
            TextButton(onClick = {
                view.signalHaptic()
                choice = 0
            }) { Text(stringResource(R.string.cancel)) }
        })
    }
}

@Composable private fun SettingRow(icon: ImageVector, title: Int, selected: Int, onClick: () -> Unit) {
    val view = LocalView.current
    GlassPanel(Modifier.fillMaxWidth()) {
        ListItem(
            modifier = Modifier.clickable(role = Role.Button, onClick = {
                view.signalHaptic()
                onClick()
            }),
            headlineContent = { Text(stringResource(title)) },
            supportingContent = { Text(stringResource(selected)) },
            leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
}

@Composable private fun ChoiceRow(label: Int, selected: Boolean, onClick: () -> Unit) {
    val view = LocalView.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.touchTarget)
            .selectable(selected, onClick = {
                if (!selected) view.signalHaptic()
                onClick()
            }, role = Role.RadioButton),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spaceM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(stringResource(label))
    }
}
