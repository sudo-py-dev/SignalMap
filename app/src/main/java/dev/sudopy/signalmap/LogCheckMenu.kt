package dev.sudopy.signalmap

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.SettingsInputAntenna
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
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
import androidx.compose.ui.text.input.KeyboardType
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
    onLog: (Result, RadioMeasurements?) -> Unit,
) {
    var longRange by rememberSaveable { mutableStateOf(false) }
    var rssi by rememberSaveable { mutableStateOf("") }
    var more by rememberSaveable { mutableStateOf(false) }
    var snr by rememberSaveable { mutableStateOf("") }
    var frequency by rememberSaveable { mutableStateOf("") }
    val readings = RadioMeasurements(
        parseRssi(rssi),
        parseRadioDecimal(snr),
        parseRadioDecimal(frequency)?.takeIf { it > 0 },
    )
    val invalidRssi = rssi.isNotBlank() && readings.rssi == null
    val invalidSnr = snr.isNotBlank() && readings.snrDb == null
    val invalidFrequency = frequency.isNotBlank() && readings.frequencyMhz == null
    val invalid = longRange && (invalidRssi || invalidSnr || invalidFrequency)
    val colors = MaterialTheme.colorScheme
    val view = LocalView.current

    GlassMenu(expanded = true, onDismiss = onDismiss) {
        Column(Modifier.width(256.dp).testTag("log-check-menu")) {
            Result.entries.forEach { result ->
                LogCheckRow(
                    icon = result.logIcon,
                    modifier = Modifier.testTag(result.name).clickable(enabled = !invalid, role = Role.Button) {
                        view.signalHaptic()
                        onLog(result, readings.takeIf { longRange })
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
                val bidi = BidiFormatter.getInstance(LocalLayoutDirection.current == LayoutDirection.Rtl)
                val example = bidi.unicodeWrap("−115", TextDirectionHeuristicsCompat.LTR)
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.spaceM, vertical = Dimens.spaceXs),
                    shape = GlassControlShape,
                    color = colors.onSurface.copy(alpha = 0.06f),
                ) {
                    Column(
                        Modifier.padding(horizontal = Dimens.spaceS, vertical = Dimens.spaceXs),
                        verticalArrangement = Arrangement.spacedBy(Dimens.spaceXs),
                    ) {
                        GlassField(
                            value = rssi,
                            onValueChange = { rssi = boundedRadioInput(it) },
                            label = { Text(stringResource(R.string.rssi_optional)) },
                            supportingText = { Text(stringResource(if (invalidRssi) R.string.rssi_error else R.string.rssi_help, example)) },
                            isError = invalidRssi,
                            modifier = Modifier.fillMaxWidth().testTag("optional-rssi"),
                        )
                        GlassTextAction(
                            onClick = { more = !more },
                            enabled = !invalidSnr && !invalidFrequency,
                            modifier = Modifier.fillMaxWidth().testTag("more-radio-measurements"),
                        ) {
                            Text(stringResource(if (more) R.string.radio_less else R.string.radio_more), Modifier.weight(1f))
                            Icon(if (more) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null)
                        }
                        if (more) {
                            GlassField(
                                value = snr,
                                onValueChange = { snr = boundedRadioInput(it) },
                                label = { Text(stringResource(R.string.radio_snr_optional)) },
                                supportingText = {
                                    Text(stringResource(if (invalidSnr) R.string.radio_snr_error else R.string.radio_snr_help))
                                },
                                isError = invalidSnr,
                                modifier = Modifier.fillMaxWidth().testTag("radio-snr"),
                            )
                            GlassField(
                                value = frequency,
                                onValueChange = { frequency = boundedRadioInput(it) },
                                label = { Text(stringResource(R.string.radio_frequency_optional)) },
                                supportingText = { if (invalidFrequency) Text(stringResource(R.string.radio_frequency_error)) },
                                isError = invalidFrequency,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth().testTag("radio-frequency"),
                            )
                        }
                    }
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

// Keep an oversized paste invalid instead of silently saving a truncated reading.
private fun boundedRadioInput(value: String): String = if (value.length <= 64) value else value.take(64) + "…"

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
