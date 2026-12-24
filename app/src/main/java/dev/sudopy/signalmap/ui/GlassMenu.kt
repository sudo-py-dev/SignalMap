package dev.sudopy.signalmap.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState

@Composable
internal fun GlassMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    MaterialTheme(
        // The popup owns the rounded surface; do not draw a separate border on its content.
        // Menus are solid so map lines never run behind their text.
        colorScheme = colors.copy(
            surface = colors.surfaceContainer,
            surfaceTint = Color.Transparent,
        ),
        shapes = MaterialTheme.shapes.copy(extraSmall = GlassControlShape),
    ) {
        DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, content = content)
    }
}

@Composable
internal fun GlassChoiceItem(text: String, isSelected: Boolean, leading: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val view = LocalView.current
    DropdownMenuItem(
        text = { Text(text) },
        onClick = {
            if (!isSelected) view.signalHaptic()
            onClick()
        },
        modifier = Modifier.semantics { selected = isSelected },
        leadingIcon = leading,
        trailingIcon = { GlassChoiceMark(isSelected) },
    )
}

/** An on/off setting inside a menu: the whole item toggles, and it shows the same switch as settings rows. */
@Composable
internal fun GlassToggleItem(text: String, icon: ImageVector, checked: Boolean, onChange: (Boolean) -> Unit) {
    val view = LocalView.current
    DropdownMenuItem(
        text = { Text(text) },
        onClick = {
            view.signalToggle(!checked)
            onChange(!checked)
        },
        modifier = Modifier.semantics {
            role = Role.Switch
            toggleableState = ToggleableState(checked)
            // Mirrors the switch state as selection so state checks read the same as on choice items.
            selected = checked
        },
        leadingIcon = { Icon(icon, contentDescription = null) },
        trailingIcon = { GlassSwitchMark(checked) },
    )
}

/** An action inside a menu, styled like the More menu items. */
@Composable
internal fun GlassMenuItem(text: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    val view = LocalView.current
    DropdownMenuItem(
        text = { Text(text) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        enabled = enabled,
        onClick = {
            view.signalHaptic()
            onClick()
        },
    )
}
