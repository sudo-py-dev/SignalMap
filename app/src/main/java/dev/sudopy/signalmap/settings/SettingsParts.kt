package dev.sudopy.signalmap.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.project.label
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.GlassAction
import dev.sudopy.signalmap.ui.GlassBackToolbar
import dev.sudopy.signalmap.ui.GlassChoiceItem
import dev.sudopy.signalmap.ui.GlassDialog
import dev.sudopy.signalmap.ui.GlassDivider
import dev.sudopy.signalmap.ui.GlassListRow
import dev.sudopy.signalmap.ui.GlassMenu
import dev.sudopy.signalmap.ui.GlassPanel
import dev.sudopy.signalmap.ui.GlassRowArrow
import dev.sudopy.signalmap.ui.signalHaptic
import dev.sudopy.signalmap.ui.topScrollFade

/** A scrolling page of settings with a back arrow. */
@Composable
internal fun SettingsPage(title: Int, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onBack)
    val scroll = rememberScrollState()
    Scaffold(containerColor = Color.Transparent, topBar = { GlassBackToolbar(stringResource(title), onBack) }) { insets ->
        Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.testTag("settings-content").widthIn(max = Dimens.contentMaxWidth).fillMaxSize()
                    .topScrollFade { scroll.value }.verticalScroll(scroll).padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceS),
                verticalArrangement = Arrangement.spacedBy(Dimens.spaceL),
                content = content,
            )
        }
    }
}

@Composable
internal fun SettingsGroup(title: Int?, content: @Composable ColumnScope.() -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
    if (title != null) {
        Text(
            stringResource(title),
            Modifier.padding(horizontal = Dimens.spaceL).semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.tertiary,
        )
    }
    GlassPanel(Modifier.fillMaxWidth()) { Column(content = content) }
}

@Composable
internal fun SettingsLine() = GlassDivider(Modifier.padding(horizontal = Dimens.spaceL))

/** A row that shows the current choice and opens the others in a menu. */
@Composable
internal fun <T> SettingPicker(icon: ImageVector, title: Int, selected: T, choices: List<T>, label: (T) -> Int, onSelect: (T) -> Unit) {
    val view = LocalView.current
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        GlassListRow(
            icon,
            stringResource(title),
            Modifier.clickable(role = Role.Button) {
                view.signalHaptic()
                open = true
            },
            subtitle = stringResource(label(selected)),
        ) { GlassRowArrow(Icons.Outlined.KeyboardArrowDown) }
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

/** Opens a web page. A phone without a browser gets the address to read or copy instead. */
@Composable
internal fun rememberLinkOpener(): (String) -> Unit {
    val links = LocalUriHandler.current
    var unopened by rememberSaveable { mutableStateOf<String?>(null) }
    unopened?.let { address ->
        GlassDialog(
            onDismiss = { unopened = null },
            title = { Text(stringResource(R.string.link_not_opened)) },
            text = { SelectionContainer { Text(stringResource(R.string.settings_privacy_open_error, address)) } },
            confirmButton = { GlassAction(onClick = { unopened = null }) { Text(stringResource(android.R.string.ok)) } },
        )
    }
    return { address ->
        try {
            links.openUri(address)
        } catch (_: IllegalArgumentException) {
            unopened = address
        }
    }
}
