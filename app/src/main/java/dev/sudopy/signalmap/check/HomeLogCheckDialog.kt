package dev.sudopy.signalmap.check

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.text.BidiFormatter
import androidx.core.text.TextDirectionHeuristicsCompat
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.data.RADIO_STATION_LIMIT
import dev.sudopy.signalmap.data.RadioMeasurements
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.data.labels
import dev.sudopy.signalmap.data.parseRadioDecimal
import dev.sudopy.signalmap.data.parseRssi
import dev.sudopy.signalmap.data.radioStationName
import dev.sudopy.signalmap.ui.GlassAction
import dev.sudopy.signalmap.ui.GlassControlShape
import dev.sudopy.signalmap.ui.GlassDivider
import dev.sudopy.signalmap.ui.GlassField
import dev.sudopy.signalmap.ui.GlassIconButton
import dev.sudopy.signalmap.ui.GlassOutlinedAction
import dev.sudopy.signalmap.ui.GlassPanelShape
import dev.sudopy.signalmap.ui.GlassRowArrow
import dev.sudopy.signalmap.ui.GlassTextAction
import dev.sudopy.signalmap.ui.ResultBadge
import dev.sudopy.signalmap.ui.SignalMapAlpha
import dev.sudopy.signalmap.ui.glassRim
import dev.sudopy.signalmap.ui.signalHaptic
import dev.sudopy.signalmap.ui.style
import dev.sudopy.signalmap.ui.SignalMapDimensions as Dimens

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

private const val PAGE_SLIDE_MS = 280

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
    val context = LocalContext.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // Follow Android's "Remove animations" setting: switch pages without motion.
    val animate = remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }

    val openDetails = {
        draft = applied
        showingDetails = true
    }
    val closeDetails = { showingDetails = false }
    val back = { if (showingDetails) closeDetails() else onDismiss() }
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
                AnimatedContent(
                    targetState = showingDetails,
                    transitionSpec = { pageSlide(forward = targetState, rtl = rtl, animate = animate) },
                    label = "Log check page",
                ) { details ->
                    // Every page shares one inset, so the title, rows and buttons line up on the same edges.
                    Column(Modifier.padding(vertical = Dimens.spaceL), verticalArrangement = Arrangement.spacedBy(Dimens.spaceS)) {
                        DialogTitle(
                            text = stringResource(if (details) R.string.radio_details else R.string.log_check),
                            onBack = closeDetails.takeIf { details },
                        )
                        Column(
                            Modifier.fillMaxWidth().weight(1f, fill = false).testTag("home-log-check-dialog").verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(Dimens.spaceS),
                        ) {
                            if (details) {
                                DetailsFields(
                                    draft = draft,
                                    onDraft = { draft = it },
                                    invalidStation = invalidStation,
                                    invalidRssi = invalidRssi,
                                    invalidSnr = invalidSnr,
                                    invalidFrequency = invalidFrequency,
                                )
                            } else {
                                if (!preciseLocation) {
                                    Column(Modifier.padding(horizontal = Dimens.spaceL)) {
                                        Text(stringResource(R.string.precise_note), style = MaterialTheme.typography.bodySmall)
                                        GlassTextAction(onClick = onEnableLocation) { Text(stringResource(R.string.enable_location)) }
                                    }
                                }
                                Column {
                                    Result.entries.forEach { result ->
                                        LogCheckRow(result) {
                                            view.signalHaptic()
                                            val radio = applied.readings()
                                            val legacyRange = if (radio.station != null || radio.snrDb != null || radio.frequencyMhz != null) null else radio.rssi != null
                                            onLog(result, radio, legacyRange)
                                        }
                                    }
                                    GlassDivider(Modifier.padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceXs))
                                    AddDetailsRow(summary = applied.readings().labels(context).joinToString(" · "), onClick = openDetails)
                                }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = Dimens.spaceL).padding(top = Dimens.spaceS),
                            horizontalArrangement = Arrangement.spacedBy(Dimens.spaceS),
                        ) {
                            if (details) {
                                GlassOutlinedAction(onClick = closeDetails, modifier = Modifier.weight(1f)) {
                                    Text(stringResource(R.string.back))
                                }
                                GlassAction(
                                    onClick = {
                                        applied = draft
                                        closeDetails()
                                    },
                                    enabled = !invalid,
                                    modifier = Modifier.weight(1f).testTag("radio-details-done"),
                                ) {
                                    Text(stringResource(R.string.radio_details_done))
                                }
                            } else {
                                GlassOutlinedAction(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                                    Text(stringResource(R.string.cancel))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Slide pages sideways in reading order; the dialog height eases between the two pages. */
private fun AnimatedContentTransitionScope<Boolean>.pageSlide(forward: Boolean, rtl: Boolean, animate: Boolean): ContentTransform {
    if (!animate) return EnterTransition.None togetherWith ExitTransition.None using SizeTransform(clip = false) { _, _ -> tween(0) }
    // Forward pages come in from the end side: the right in LTR, the left in RTL.
    val sign = (if (forward) 1 else -1) * (if (rtl) -1 else 1)
    val slide = tween<androidx.compose.ui.unit.IntOffset>(PAGE_SLIDE_MS)
    return (slideInHorizontally(slide) { width -> sign * width } + fadeIn(tween(PAGE_SLIDE_MS))) togetherWith
        (slideOutHorizontally(slide) { width -> -sign * width } + fadeOut(tween(PAGE_SLIDE_MS / 2))) using
        SizeTransform(clip = true) { _, _ -> tween(PAGE_SLIDE_MS) }
}

@Composable
private fun DialogTitle(text: String, onBack: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.touchTarget)
            // The back button starts on the same edge as the fields and buttons below it.
            .padding(horizontal = Dimens.spaceL),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spaceM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            GlassIconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
            }
        }
        Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun DetailsFields(
    draft: RadioFieldDraft,
    onDraft: (RadioFieldDraft) -> Unit,
    invalidStation: Boolean,
    invalidRssi: Boolean,
    invalidSnr: Boolean,
    invalidFrequency: Boolean,
) {
    val example = BidiFormatter.getInstance(LocalLayoutDirection.current == LayoutDirection.Rtl)
        .unicodeWrap("−115", TextDirectionHeuristicsCompat.LTR)
    val field = Modifier.fillMaxWidth().padding(horizontal = Dimens.spaceL)
    // Help text only where it helps; no empty help slot under a field.
    GlassField(
        value = draft.station,
        onValueChange = { onDraft(draft.copy(station = it.take(RADIO_STATION_LIMIT + 1))) },
        label = { Text(stringResource(R.string.radio_station_optional)) },
        supportingText = if (invalidStation) {
            { Text(stringResource(R.string.radio_station_error, RADIO_STATION_LIMIT)) }
        } else {
            null
        },
        isError = invalidStation,
        modifier = field.testTag("radio-station"),
    )
    GlassField(
        value = draft.rssi,
        onValueChange = { onDraft(draft.copy(rssi = boundedRadioInput(it))) },
        label = { Text(stringResource(R.string.rssi_optional)) },
        supportingText = { Text(stringResource(if (invalidRssi) R.string.dialog_rssi_error else R.string.dialog_rssi_help, example)) },
        isError = invalidRssi,
        modifier = field.testTag("optional-rssi"),
    )
    GlassField(
        value = draft.snr,
        onValueChange = { onDraft(draft.copy(snr = boundedRadioInput(it))) },
        label = { Text(stringResource(R.string.radio_snr_optional)) },
        supportingText = { Text(stringResource(if (invalidSnr) R.string.radio_snr_error else R.string.radio_snr_help)) },
        isError = invalidSnr,
        modifier = field.testTag("radio-snr"),
    )
    GlassField(
        value = draft.frequency,
        onValueChange = { onDraft(draft.copy(frequency = boundedRadioInput(it))) },
        label = { Text(stringResource(R.string.radio_frequency_optional)) },
        supportingText = if (invalidFrequency) {
            { Text(stringResource(R.string.radio_frequency_error)) }
        } else {
            null
        },
        isError = invalidFrequency,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = field.testTag("radio-frequency"),
    )
}

// Keep an oversized paste invalid instead of silently saving a truncated reading.
private fun boundedRadioInput(value: String): String = if (value.length <= 64) value else value.take(64) + "…"

@Composable
private fun LogCheckRow(result: Result, onClick: () -> Unit) {
    DialogRow(Modifier.testTag(result.name).clickable(role = Role.Button, onClick = onClick)) {
        ResultBadge(result.style, size = Dimens.badge)
        Text(stringResource(result.label), Modifier.weight(1f))
    }
}

@Composable
private fun AddDetailsRow(summary: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    DialogRow(Modifier.testTag("radio-extra-details").clickable(role = Role.Button, onClick = onClick)) {
        Surface(shape = GlassControlShape, color = colors.onSurface.copy(alpha = SignalMapAlpha.badge), contentColor = colors.onSurfaceVariant) {
            Box(Modifier.size(Dimens.badge), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.EditNote, null) }
        }
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.radio_details))
            if (summary.isNotEmpty()) {
                Text(summary, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        GlassRowArrow(Icons.AutoMirrored.Outlined.KeyboardArrowRight)
    }
}

/** A full-width dialog row: the highlight spans the dialog, the content sits on the shared inset. */
@Composable
private fun DialogRow(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.touchTarget).then(modifier)
            .padding(horizontal = Dimens.spaceL, vertical = Dimens.spaceXs),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spaceM),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
