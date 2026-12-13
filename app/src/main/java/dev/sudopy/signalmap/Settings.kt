package dev.sudopy.signalmap

import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

internal enum class ThemeChoice(val label: Int) {
    SYSTEM(R.string.system), LIGHT(R.string.light), DARK(R.string.dark),
}

internal enum class LanguageChoice(val tag: String, val label: Int) {
    SYSTEM("", R.string.system), ENGLISH("en", R.string.english), HEBREW("he", R.string.hebrew);

    companion object {
        fun current() = when (AppCompatDelegate.getApplicationLocales()[0]?.language) {
            "en" -> ENGLISH
            "he", "iw" -> HEBREW
            else -> SYSTEM
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun SettingsScreen(
    theme: ThemeChoice,
    language: LanguageChoice,
    onBack: () -> Unit,
    onTheme: (ThemeChoice) -> Unit,
    onLanguage: (LanguageChoice) -> Unit,
) {
    var choice by remember { mutableStateOf(0) }
    BackHandler(onBack = onBack)
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.settings)) }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
        })
    }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.appearance), style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary)
            SettingRow(Icons.Default.Palette, R.string.theme_title, theme.label) { choice = R.string.theme_title }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.language), style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary)
            SettingRow(Icons.Default.Language, R.string.app_language, language.label) { choice = R.string.app_language }
        }
    }
    if (choice != 0) {
        val chooseTheme = choice == R.string.theme_title
        AlertDialog(onDismissRequest = { choice = 0 }, title = { Text(stringResource(choice)) }, text = {
            Column(Modifier.selectableGroup()) {
                if (chooseTheme) ThemeChoice.entries.forEach { item ->
                    ChoiceRow(item.label, item == theme) { choice = 0; onTheme(item) }
                } else LanguageChoice.entries.forEach { item ->
                    ChoiceRow(item.label, item == language) { choice = 0; onLanguage(item) }
                }
            }
        }, confirmButton = { TextButton(onClick = { choice = 0 }) { Text(stringResource(R.string.cancel)) } })
    }
}

@Composable private fun SettingRow(icon: ImageVector, title: Int, selected: Int, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        ListItem(headlineContent = { Text(stringResource(title)) },
            supportingContent = { Text(stringResource(selected)) },
            leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant))
    }
}

@Composable private fun ChoiceRow(label: Int, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(selected, onClick = onClick, role = Role.RadioButton),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = null)
        Text(stringResource(label))
    }
}
