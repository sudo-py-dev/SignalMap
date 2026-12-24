package dev.sudopy.signalmap.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp

@Composable
internal fun GlassRowCard(selected: Boolean = false, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    GlassPanel(
        modifier = Modifier.fillMaxWidth().then(
            if (selected) Modifier.background(colors.primaryContainer, GlassPanelShape) else Modifier,
        ),
        content = content,
    )
}

@Composable
internal fun GlassSheetRow(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.primaryControl).then(modifier)
            .padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceM),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spaceM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val colors = MaterialTheme.colorScheme
        Icon(icon, null, tint = if (highlighted) colors.tertiary else colors.onSurfaceVariant)
        content()
    }
}

/** One list row for settings and option panels: optional icon, title, optional detail lines, trailing control. */
@Composable
internal fun GlassListRow(
    icon: ImageVector?,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    hint: String? = null,
    trailing: @Composable () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.primaryControl).then(modifier)
            .padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceM),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spaceM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, tint = colors.onSurfaceVariant)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spaceXs)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        trailing()
    }
}

/** A list row that opens or does something; the whole row is the target. */
@Composable
internal fun GlassLinkRow(
    icon: ImageVector?,
    title: String,
    hint: String? = null,
    enabled: Boolean = true,
    trailingIcon: ImageVector? = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
    onClick: () -> Unit,
) {
    val view = LocalView.current
    GlassListRow(
        icon,
        title,
        Modifier.clickable(enabled = enabled, role = Role.Button) {
            view.signalHaptic()
            onClick()
        }.alpha(if (enabled) 1f else SignalMapAlpha.disabledRow),
        subtitle = hint,
    ) { if (trailingIcon != null) GlassRowArrow(trailingIcon) }
}

/** The one trailing arrow used by rows that open or expand something. */
@Composable
internal fun GlassRowArrow(icon: ImageVector) {
    Icon(icon, null, Modifier.size(Dimens.rowArrow), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A whole-row switch. The row is the touch target and carries the switch role. */
@Composable
internal fun GlassToggleRow(icon: ImageVector?, title: String, checked: Boolean, hint: String? = null, onChange: (Boolean) -> Unit) {
    val view = LocalView.current
    GlassListRow(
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
internal fun GlassSwitchMark(checked: Boolean) {
    val colors = MaterialTheme.colorScheme
    val tint = SignalMapGlassFill.success
    val travel = Dimens.switchWidth - Dimens.switchThumb - Dimens.spaceXs - Dimens.spaceXs
    val offset by animateDpAsState(if (checked) travel else 0.dp, label = "switch thumb")
    Box(
        Modifier.size(Dimens.switchWidth, Dimens.switchHeight)
            .background(if (checked) tint else colors.onSurface.copy(alpha = SignalMapAlpha.switchTrack), CircleShape)
            .border(glassRim(), CircleShape)
            .padding(horizontal = Dimens.spaceXs),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.offset(x = offset).size(Dimens.switchThumb)
                .shadow(Dimens.elevationLow, CircleShape).background(SignalMapGlassFill.thumb, CircleShape),
        )
    }
}

@Composable
internal fun GlassChoiceMark(isSelected: Boolean) {
    Box(Modifier.size(Dimens.selectionIcon), contentAlignment = Alignment.Center) {
        if (isSelected) Icon(Icons.Outlined.Check, contentDescription = null)
    }
}
