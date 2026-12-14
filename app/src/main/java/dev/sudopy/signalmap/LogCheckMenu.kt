package dev.sudopy.signalmap

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.SettingsInputAntenna
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.text.BidiFormatter
import androidx.core.text.TextDirectionHeuristicsCompat
import dev.sudopy.signalmap.SignalMapDimensions as Dimens

@Composable
internal fun LogCheckMenu(
    preciseLocation: Boolean,
    onDismiss: () -> Unit,
    onEnableLocation: () -> Unit,
    onLog: (Result, Int?, Boolean) -> Unit,
) {
    var longRange by rememberSaveable { mutableStateOf(false) }
    var rssi by rememberSaveable { mutableStateOf("") }
    val parsed = parseRssi(rssi)
    val invalid = longRange && rssi.isNotBlank() && parsed == null
    val colors = MaterialTheme.colorScheme
    val view = LocalView.current

    GlassMenu(expanded = true, onDismiss = onDismiss) {
        Column(Modifier.width(256.dp).testTag("log-check-menu")) {
            Result.entries.forEach { result ->
                LogCheckRow(
                    icon = result.logIcon,
                    modifier = Modifier.testTag(result.name).clickable(enabled = !invalid, role = Role.Button) {
                        view.signalHaptic()
                        onLog(result, parsed.takeIf { longRange }, longRange)
                    },
                ) {
                    Text(
                        stringResource(result.label),
                        Modifier.weight(1f),
                        color = if (invalid) colors.onSurfaceVariant else colors.onSurface,
                    )
                }
            }
            GlassDivider(Modifier.padding(horizontal = Dimens.spaceM, vertical = Dimens.spaceXs))
            LogCheckRow(
                icon = Icons.Outlined.SettingsInputAntenna,
                modifier = Modifier.testTag("long-range").toggleable(
                    value = longRange,
                    role = Role.Switch,
                    onValueChange = {
                        view.signalToggle(it)
                        longRange = it
                    },
                ),
            ) {
                Text(stringResource(R.string.long_range), Modifier.weight(1f))
                GlassSwitchMark(longRange)
            }
            if (longRange) {
                val example = BidiFormatter.getInstance(LocalLayoutDirection.current == LayoutDirection.Rtl)
                    .unicodeWrap("−115", TextDirectionHeuristicsCompat.LTR)
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.spaceM, vertical = Dimens.spaceXs),
                    shape = GlassControlShape,
                    color = colors.onSurface.copy(alpha = 0.06f),
                ) {
                    GlassField(
                        value = rssi,
                        onValueChange = {
                            // Bound saved state without turning oversized input into a valid reading.
                            rssi = if (it.length <= 64) it else it.take(64) + "…"
                        },
                        label = { Text(stringResource(R.string.rssi_optional)) },
                        supportingText = { Text(stringResource(if (invalid) R.string.rssi_error else R.string.rssi_help, example)) },
                        isError = invalid,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.spaceS, vertical = Dimens.spaceXs)
                            .testTag("optional-rssi"),
                    )
                }
            }
            if (!preciseLocation) {
                LogCheckRow(
                    icon = Icons.Outlined.MyLocation,
                    modifier = Modifier.clickable(role = Role.Button) {
                        view.signalHaptic()
                        onEnableLocation()
                    },
                ) {
                    Text(stringResource(R.string.enable_location))
                }
            }
        }
    }
}

@Composable
private fun LogCheckRow(
    icon: ImageVector,
    modifier: Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.touchTarget).then(modifier)
            .padding(horizontal = Dimens.spaceM, vertical = Dimens.spaceXs),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spaceM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = GlassActionShape,
            color = colors.onSurface.copy(alpha = 0.10f),
            contentColor = colors.onSurface,
        ) {
            Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(20.dp)) }
        }
        content()
    }
}

private val Result.logIcon: ImageVector
    get() = when (this) {
        Result.GOOD -> Icons.Rounded.Check
        Result.MEDIUM -> Icons.Rounded.Remove
        Result.WEAK -> Icons.Outlined.WarningAmber
        Result.NO_CONTACT -> Icons.Rounded.Close
    }
