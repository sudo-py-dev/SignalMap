package dev.sudopy.signalmap

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.text.BidiFormatter
import androidx.core.text.TextDirectionHeuristicsCompat
import dev.sudopy.signalmap.SignalMapDimensions as Dimens

private data class RadioFieldDraft(
    val station: String = "",
    val rssi: String = "",
    val snr: String = "",
    val frequency: String = "",
) : java.io.Serializable {
    fun readings(): RadioMeasurements = RadioMeasurements(
        parseRssi(rssi),
        parseRadioDecimal(snr),
        parseRadioDecimal(frequency)?.takeIf { it > 0 },
        radioStationName(station),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeLogCheckDialog(
    preciseLocation: Boolean,
    onDismiss: () -> Unit,
    onEnableLocation: () -> Unit,
    onLog: (Result, RadioMeasurements, Boolean?) -> Unit,
) {
    var showingDetails by rememberSaveable { mutableStateOf(false) }
    var applied by rememberSaveable { mutableStateOf(RadioFieldDraft()) }
    var draft by rememberSaveable { mutableStateOf(RadioFieldDraft()) }
    val readings = draft.readings()
    val invalidRssi = draft.rssi.isNotBlank() && readings.rssi == null
    val invalidSnr = draft.snr.isNotBlank() && readings.snrDb == null
    val invalidFrequency = draft.frequency.isNotBlank() && readings.frequencyMhz == null
    val invalidStation = draft.station.isNotBlank() && readings.station == null
    val invalid = invalidStation || invalidRssi || invalidSnr || invalidFrequency
    val view = LocalView.current

    val back = { if (showingDetails) showingDetails = false else onDismiss() }
    Dialog(
        onDismissRequest = back,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(Dimens.spaceL),
            contentAlignment = Alignment.Center,
        ) {
            val colors = MaterialTheme.colorScheme
            Surface(
                Modifier.widthIn(max = Dimens.dialogMaxWidth).fillMaxWidth().border(glassRim(), GlassPanelShape),
                shape = GlassPanelShape,
                color = colors.surfaceContainer,
                contentColor = colors.onSurface,
            ) {
                Column(Modifier.padding(Dimens.spaceL), verticalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
                    Text(
                        stringResource(if (showingDetails) R.string.radio_details else R.string.log_check),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    key(showingDetails) {
                        Column(
                            Modifier.fillMaxWidth().weight(1f, fill = false).testTag("home-log-check-dialog").verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(Dimens.spaceS),
                        ) {
                            if (showingDetails) {
                                val example = BidiFormatter.getInstance(LocalLayoutDirection.current == LayoutDirection.Rtl)
                                    .unicodeWrap("−115", TextDirectionHeuristicsCompat.LTR)
                                GlassField(
                                    value = draft.station,
                                    onValueChange = { draft = draft.copy(station = it.take(RADIO_STATION_LIMIT + 1)) },
                                    label = { Text(stringResource(R.string.radio_station_optional)) },
                                    supportingText = { if (invalidStation) Text(stringResource(R.string.radio_station_error, RADIO_STATION_LIMIT)) },
                                    isError = invalidStation,
                                    modifier = Modifier.fillMaxWidth().testTag("radio-station"),
                                )
                                GlassField(
                                    value = draft.rssi,
                                    onValueChange = { draft = draft.copy(rssi = boundedRadioInput(it)) },
                                    label = { Text(stringResource(R.string.rssi_optional)) },
                                    supportingText = {
                                        Text(stringResource(if (invalidRssi) R.string.dialog_rssi_error else R.string.dialog_rssi_help, example))
                                    },
                                    isError = invalidRssi,
                                    modifier = Modifier.fillMaxWidth().testTag("optional-rssi"),
                                )
                                GlassField(
                                    value = draft.snr,
                                    onValueChange = { draft = draft.copy(snr = boundedRadioInput(it)) },
                                    label = { Text(stringResource(R.string.radio_snr_optional)) },
                                    supportingText = { Text(stringResource(if (invalidSnr) R.string.radio_snr_error else R.string.radio_snr_help)) },
                                    isError = invalidSnr,
                                    modifier = Modifier.fillMaxWidth().testTag("radio-snr"),
                                )
                                GlassField(
                                    value = draft.frequency,
                                    onValueChange = { draft = draft.copy(frequency = boundedRadioInput(it)) },
                                    label = { Text(stringResource(R.string.radio_frequency_optional)) },
                                    supportingText = { if (invalidFrequency) Text(stringResource(R.string.radio_frequency_error)) },
                                    isError = invalidFrequency,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.fillMaxWidth().testTag("radio-frequency"),
                                )
                            } else {
                                if (!preciseLocation) {
                                    Text(stringResource(R.string.precise_note), style = MaterialTheme.typography.bodySmall)
                                    GlassTextAction(onClick = onEnableLocation) { Text(stringResource(R.string.enable_location)) }
                                }
                                Result.entries.forEach { result ->
                                    LogCheckRow(result) {
                                        view.signalHaptic()
                                        val radio = applied.readings()
                                        val legacyRange = if (radio.station != null || radio.snrDb != null || radio.frequencyMhz != null) null else radio.rssi != null
                                        onLog(result, radio, legacyRange)
                                    }
                                }
                            }
                        }
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS), verticalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
                        GlassTextAction(onClick = back) {
                            Text(stringResource(if (showingDetails) R.string.back else R.string.cancel))
                        }
                        if (showingDetails) {
                            GlassAction(
                                onClick = {
                                    applied = draft
                                    showingDetails = false
                                },
                                enabled = !invalid,
                                modifier = Modifier.testTag("radio-details-done"),
                            ) {
                                Text(stringResource(R.string.radio_details_done))
                            }
                        } else {
                            GlassAction(
                                onClick = {
                                    draft = applied
                                    showingDetails = true
                                },
                                modifier = Modifier.testTag("radio-extra-details"),
                            ) {
                                Text(stringResource(R.string.radio_details))
                            }
                        }
                    }
                }
            }
        }
    }
}

// Keep an oversized paste invalid instead of silently saving a truncated reading.
private fun boundedRadioInput(value: String): String = if (value.length <= 64) value else value.take(64) + "…"

@Composable
private fun LogCheckRow(result: Result, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.touchTarget).testTag(result.name)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Dimens.spaceM, vertical = Dimens.spaceXs),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spaceM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = GlassActionShape,
            color = colors.onSurface.copy(alpha = SignalMapAlpha.badge),
            contentColor = colors.onSurface,
        ) {
            Box(Modifier.size(Dimens.badge), contentAlignment = Alignment.Center) { Icon(result.logIcon, null, Modifier.size(Dimens.selectionIcon)) }
        }
        Text(stringResource(result.label))
    }
}

private val Result.logIcon: ImageVector
    get() = when (this) {
        Result.GOOD -> Icons.Rounded.Check
        Result.MEDIUM -> Icons.Rounded.Remove
        Result.WEAK -> Icons.Outlined.WarningAmber
        Result.NO_CONTACT -> Icons.Rounded.Close
    }
