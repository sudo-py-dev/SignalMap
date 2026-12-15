package dev.sudopy.signalmap

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.sudopy.signalmap.SignalMapDimensions as Dimens

@Composable
internal fun GlassToolbar(
    title: @Composable () -> Unit,
    navigation: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .heightIn(min = Dimens.toolbarHeight)
            .padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceXs),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spaceM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        navigation?.invoke()
        Box(Modifier.weight(1f)) {
            ProvideTextStyle(MaterialTheme.typography.titleLarge, title)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS), verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

@Composable
internal fun ProjectPickerButton(label: String, ready: Boolean, enabled: Boolean, overContent: Boolean, onClick: () -> Unit) {
    val view = LocalView.current
    val actionLabel = stringResource(R.string.projects)
    val colors = MaterialTheme.colorScheme
    GlassPanel(shape = GlassActionShape, overContent = overContent) {
        Row(
            Modifier.testTag("project-picker").heightIn(min = Dimens.touchTarget)
                .clickable(enabled = enabled, role = Role.Button, onClickLabel = actionLabel) {
                    view.signalHaptic()
                    onClick()
                }.padding(horizontal = Dimens.spaceM, vertical = Dimens.spaceXs),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (ready) Icon(Icons.Outlined.Place, null, Modifier.size(Dimens.selectionIcon), colors.tertiary)
            Text(
                label,
                Modifier.weight(1f, fill = false),
                color = if (enabled) colors.onSurface else colors.onSurfaceVariant,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (ready) Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(Dimens.selectionIcon), colors.onSurfaceVariant)
        }
    }
}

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

@Composable
internal fun GlassAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val dark = colors.background.luminance() < 0.5f
    val fill = if (dark) SignalMapGlassFill.buttonDark else SignalMapGlassFill.buttonLight
    Button(
        onClick = onClick,
        interactionSource = source,
        modifier = modifier.heightIn(min = Dimens.primaryControl)
            .glassPress(source)
            .shadow(if (enabled) Dimens.elevationMid else 0.dp, GlassActionShape)
            .background(Brush.linearGradient(fill), GlassActionShape),
        enabled = enabled,
        shape = GlassActionShape,
        border = glassRim(),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = colors.onSurface,
            disabledContainerColor = colors.surface.copy(alpha = SignalMapAlpha.disabledSurface),
            disabledContentColor = colors.onSurface.copy(alpha = SignalMapAlpha.disabledContent),
        ),
        content = content,
    )
}

@Composable
internal fun GlassTextAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = Dimens.touchTarget),
        enabled = enabled,
        shape = GlassActionShape,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        content = content,
    )
}

@Composable
internal fun GlassField(
    value: String,
    onValueChange: (String) -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    supportingText: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val colors = MaterialTheme.colorScheme
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        label = label,
        supportingText = supportingText,
        isError = isError,
        singleLine = true,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        shape = GlassControlShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.surface.copy(alpha = SignalMapAlpha.fieldFocused),
            unfocusedContainerColor = colors.surface.copy(alpha = SignalMapAlpha.fieldIdle),
            errorContainerColor = colors.surface.copy(alpha = SignalMapAlpha.fieldIdle),
            focusedBorderColor = colors.tertiary,
            unfocusedBorderColor = colors.outline.copy(alpha = SignalMapAlpha.outline),
            errorBorderColor = colors.error,
            focusedLabelColor = colors.onSurface,
        ),
    )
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

@Composable
internal fun GlassChoiceItem(text: String, isSelected: Boolean, onClick: () -> Unit) {
    val view = LocalView.current
    DropdownMenuItem(
        text = { Text(text) },
        onClick = {
            if (!isSelected) view.signalHaptic()
            onClick()
        },
        modifier = Modifier.semantics { selected = isSelected },
        trailingIcon = { GlassChoiceMark(isSelected) },
    )
}

@Composable
internal fun GlassDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier, thickness = Dimens.border, color = MaterialTheme.colorScheme.outline.copy(alpha = SignalMapAlpha.divider))
}
