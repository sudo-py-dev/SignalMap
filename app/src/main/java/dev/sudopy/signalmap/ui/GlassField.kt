package dev.sudopy.signalmap.ui

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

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
