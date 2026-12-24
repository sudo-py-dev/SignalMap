package dev.sudopy.signalmap.check

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.sudopy.signalmap.R
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.measurementLabels
import java.text.DateFormat
import java.util.Date

@Composable
internal fun Check.dateText(length: Int): String {
    val locale = LocalConfiguration.current.locales[0]
    return DateFormat.getDateTimeInstance(length, DateFormat.SHORT, locale).format(Date(checkedAtMs))
}

/** One line for lists: the time, then the readings. */
@Composable
internal fun Check.summary(): String = listOfNotNull(
    dateText(DateFormat.MEDIUM),
    measurementLabels(LocalContext.current).oneLine().ifEmpty { null },
    if (fix == null) stringResource(R.string.no_gps_pin) else null,
).joinToString(" · ")

/** Each reading keeps its own direction, so "-110" is not turned into "110-" in Hebrew and Arabic. */
internal fun List<String>.oneLine(): String = joinToString(" · ") { "\u2068$it\u2069" }

@Composable
internal fun Check.placeText(): String = when {
    fix == null -> stringResource(R.string.no_gps_pin)
    fix.pickedOnMap -> stringResource(R.string.point_location_picked, fix.latitude, fix.longitude)
    else -> stringResource(R.string.point_location, fix.latitude, fix.longitude, fix.accuracyM)
}

@Composable
internal fun Notice.text(): String = if (result == null) stringResource(message) else stringResource(message, stringResource(result.label))
