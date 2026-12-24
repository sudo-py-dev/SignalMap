package dev.sudopy.signalmap.check

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.text.BidiFormatter
import androidx.core.text.TextDirectionHeuristicsCompat
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.data.RADIO_STATION_LIMIT
import dev.sudopy.signalmap.ui.Dimens
import dev.sudopy.signalmap.ui.GlassAction
import dev.sudopy.signalmap.ui.GlassField
import dev.sudopy.signalmap.ui.GlassSheet
import dev.sudopy.signalmap.ui.GlassSheetTitle

/** Closing this sheet in any way keeps what was typed. */
@Composable
internal fun RadioDetailsSheet(draft: RadioDraft, onDraft: (RadioDraft) -> Unit, onDismiss: () -> Unit) {
    GlassSheet(onDismiss = onDismiss, expandOnOpen = true, respectHorizontalInsets = true) {
        GlassSheetTitle(stringResource(R.string.radio_details_title), onClose = onDismiss)
        Column(
            Modifier.fillMaxWidth().imePadding().testTag("radio-details-sheet").verticalScroll(rememberScrollState())
                .padding(start = Dimens.spaceXl, end = Dimens.spaceXl, bottom = Dimens.spaceXl),
            verticalArrangement = Arrangement.spacedBy(Dimens.spaceS),
        ) {
            RadioFields(draft, onDraft)
            GlassAction(onClick = onDismiss, enabled = !draft.isWrong, modifier = Modifier.fillMaxWidth().testTag("radio-details-done")) {
                Text(stringResource(R.string.radio_details_done))
            }
        }
    }
}

@Composable
private fun RadioFields(draft: RadioDraft, onDraft: (RadioDraft) -> Unit) {
    val example = BidiFormatter.getInstance(LocalLayoutDirection.current == LayoutDirection.Rtl)
        .unicodeWrap("−115", TextDirectionHeuristicsCompat.LTR)
    RadioField(
        draft.station,
        { onDraft(draft.copy(station = it.take(RADIO_STATION_LIMIT + 1))) },
        stringResource(R.string.radio_station_optional),
        stringResource(R.string.radio_station_error, RADIO_STATION_LIMIT).takeIf { draft.stationWrong },
        draft.stationWrong,
        "radio-station",
    )
    RadioField(
        draft.rssi,
        { onDraft(draft.copy(rssi = boundedRadioInput(it))) },
        stringResource(R.string.rssi_optional),
        stringResource(if (draft.rssiWrong) R.string.dialog_rssi_error else R.string.dialog_rssi_help, example),
        draft.rssiWrong,
        "optional-rssi",
    )
    RadioField(
        draft.snr,
        { onDraft(draft.copy(snr = boundedRadioInput(it))) },
        stringResource(R.string.radio_snr_optional),
        stringResource(if (draft.snrWrong) R.string.radio_snr_error else R.string.radio_snr_help),
        draft.snrWrong,
        "radio-snr",
    )
    RadioField(
        draft.frequency,
        { onDraft(draft.copy(frequency = boundedRadioInput(it))) },
        stringResource(R.string.radio_frequency_optional),
        stringResource(R.string.radio_frequency_error).takeIf { draft.frequencyWrong },
        draft.frequencyWrong,
        "radio-frequency",
        KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
    )
}

@Composable
private fun RadioField(
    value: String,
    onValue: (String) -> Unit,
    label: String,
    help: String?,
    wrong: Boolean,
    tag: String,
    keyboard: KeyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
) = GlassField(
    value = value,
    onValueChange = onValue,
    label = { Text(label) },
    supportingText = help?.let { { Text(it) } },
    isError = wrong,
    keyboardOptions = keyboard,
    modifier = Modifier.fillMaxWidth().testTag(tag),
)

// Keep an oversized paste invalid instead of silently saving a truncated reading.
private fun boundedRadioInput(value: String): String = if (value.length <= 64) value else value.take(64) + "…"
