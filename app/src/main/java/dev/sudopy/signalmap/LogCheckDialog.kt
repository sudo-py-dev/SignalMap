package dev.sudopy.signalmap

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Layers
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
import androidx.compose.runtime.key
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

private enum class CheckStep { MODE, DETAILS, LOW_RESULT, LONG_RESULT }

@Composable
internal fun LogCheckDialog(
    onDismiss: () -> Unit,
    onLog: (List<CheckDraft>) -> Unit,
) {
    var step by rememberSaveable { mutableStateOf(CheckStep.MODE) }
    var both by rememberSaveable { mutableStateOf(false) }
    var lowResult by rememberSaveable { mutableStateOf<Result?>(null) }
    var station by rememberSaveable { mutableStateOf("") }
    var rssi by rememberSaveable { mutableStateOf("") }
    var more by rememberSaveable { mutableStateOf(false) }
    var snr by rememberSaveable { mutableStateOf("") }
    var frequency by rememberSaveable { mutableStateOf("") }
    val readings = RadioMeasurements(
        parseRssi(rssi),
        parseRadioDecimal(snr),
        parseRadioDecimal(frequency)?.takeIf { it > 0 },
        radioStationName(station),
    )
    val invalidRssi = rssi.isNotBlank() && readings.rssi == null
    val invalidSnr = snr.isNotBlank() && readings.snrDb == null
    val invalidFrequency = frequency.isNotBlank() && readings.frequencyMhz == null
    val invalidStation = station.isNotBlank() && readings.station == null
    val invalid = invalidStation || invalidRssi || invalidSnr || invalidFrequency
    val colors = MaterialTheme.colorScheme
    val view = LocalView.current

    val back = {
        when (step) {
            CheckStep.MODE -> onDismiss()
            CheckStep.DETAILS -> step = CheckStep.MODE
            CheckStep.LOW_RESULT -> step = if (both) CheckStep.DETAILS else CheckStep.MODE
            CheckStep.LONG_RESULT -> step = if (both) CheckStep.LOW_RESULT else CheckStep.DETAILS
        }
    }

    GlassDialog(
        onDismiss = back,
        title = {
            Text(stringResource(when (step) {
                CheckStep.MODE -> R.string.log_check
                CheckStep.DETAILS -> R.string.radio_details
                CheckStep.LOW_RESULT -> R.string.radio_low_result
                CheckStep.LONG_RESULT -> R.string.radio_long_result
            }))
        },
        text = {
            key(step) {
                Column(
                    Modifier.fillMaxWidth().testTag("log-check-dialog").verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spaceS),
                ) {
                    when (step) {
                        CheckStep.MODE -> {
                            CheckModeButton(R.string.radio_low, Icons.Outlined.GraphicEq, "low-frequency") {
                                both = false
                                step = CheckStep.LOW_RESULT
                            }
                            CheckModeButton(R.string.long_range, Icons.Outlined.SettingsInputAntenna, "long-range") {
                                both = false
                                step = CheckStep.DETAILS
                            }
                            CheckModeButton(R.string.radio_both, Icons.Outlined.Layers, "both-frequencies") {
                                both = true
                                lowResult = null
                                step = CheckStep.DETAILS
                            }
                        }
                        CheckStep.DETAILS -> {
                            val bidi = BidiFormatter.getInstance(LocalLayoutDirection.current == LayoutDirection.Rtl)
                            val example = bidi.unicodeWrap("−115", TextDirectionHeuristicsCompat.LTR)
                            GlassField(
                                value = station,
                                onValueChange = { station = it.take(RADIO_STATION_LIMIT + 1) },
                                label = { Text(stringResource(R.string.radio_station_optional)) },
                                supportingText = { if (invalidStation) Text(stringResource(R.string.radio_station_error, RADIO_STATION_LIMIT)) },
                                isError = invalidStation,
                                modifier = Modifier.fillMaxWidth().testTag("radio-station"),
                            )
                            GlassField(
                                value = rssi,
                                onValueChange = { rssi = boundedRadioInput(it) },
                                label = { Text(stringResource(R.string.rssi_optional)) },
                                supportingText = {
                                    Text(stringResource(if (invalidRssi) R.string.rssi_error else R.string.rssi_help, example))
                                },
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
                        CheckStep.LOW_RESULT, CheckStep.LONG_RESULT -> Result.entries.forEach { result ->
                            LogCheckRow(
                                icon = result.logIcon,
                                modifier = Modifier.testTag(result.name).clickable(role = Role.Button) {
                                    view.signalHaptic()
                                    when {
                                        step == CheckStep.LONG_RESULT -> {
                                            val low = lowResult.takeIf { both }?.let { CheckDraft(it) }
                                            onLog(listOfNotNull(low, CheckDraft(result, readings)))
                                        }
                                        both -> {
                                            lowResult = result
                                            step = CheckStep.LONG_RESULT
                                        }
                                        else -> onLog(listOf(CheckDraft(result)))
                                    }
                                },
                            ) {
                                Text(stringResource(result.label), color = colors.onSurface)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassTextAction(onClick = back) {
                    Text(stringResource(if (step == CheckStep.MODE) R.string.cancel else R.string.back))
                }
                if (step == CheckStep.DETAILS) {
                    GlassAction(
                        onClick = { step = if (both) CheckStep.LOW_RESULT else CheckStep.LONG_RESULT },
                        enabled = !invalid,
                        modifier = Modifier.testTag("radio-choose-result"),
                    ) {
                        Text(stringResource(R.string.radio_choose_result))
                    }
                }
            }
        },
    )
}

@Composable
private fun CheckModeButton(label: Int, icon: ImageVector, tag: String, onClick: () -> Unit) {
    val view = LocalView.current
    GlassAction(
        onClick = {
            view.signalHaptic()
            onClick()
        },
        modifier = Modifier.fillMaxWidth().testTag(tag),
    ) {
        Icon(icon, null, Modifier.size(20.dp))
        Spacer(Modifier.width(Dimens.spaceS))
        Text(stringResource(label), Modifier.weight(1f))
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
