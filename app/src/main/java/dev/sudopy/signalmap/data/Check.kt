package dev.sudopy.signalmap.data

import dev.sudopy.signalmap.R
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import java.text.NumberFormat
import java.time.Instant

enum class Result(val label: Int) {
    GOOD(R.string.good),
    MEDIUM(R.string.medium),
    WEAK(R.string.weak),
    NO_CONTACT(R.string.no_contact),
}

/** A check location. [pickedOnMap] marks a point the user tapped instead of a GPS reading; it has no accuracy. */
data class GpsFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyM: Float,
    val elapsedMs: Long,
    val pickedOnMap: Boolean = false,
    val speedMps: Float? = null,
    val course: Float? = null,
)

internal fun mapPoint(latitude: Double, longitude: Double): GpsFix? = GpsFix(latitude, longitude, 0f, 0, pickedOnMap = true)
    .takeIf { latitude in -90.0..90.0 && longitude in -180.0..180.0 }

data class Check(
    val id: Long,
    val surveyId: Long,
    val result: Result,
    val checkedAtMs: Long,
    val fix: GpsFix?,
    val rssiDbm: Int? = null,
    val longRange: Boolean? = false,
    val rawRssi: Int? = null,
    val snrDb: Double? = null,
    val frequencyMhz: Double? = null,
    val station: String? = null,
) {
    init {
        require(rawRssi == null || (longRange != false && rssiDbm == null))
        require(snrDb == null || (longRange != false && snrDb.isFinite()))
        require(frequencyMhz == null || (longRange != false && frequencyMhz.isFinite() && frequencyMhz > 0))
        require(station == null || (longRange != false && station == radioStationName(station)))
    }
}

internal data class RadioMeasurements(
    val rssi: Int?,
    val snrDb: Double?,
    val frequencyMhz: Double?,
    val station: String?,
)

/** What the user entered on the details page, in the same words the saved check will show. */
internal fun RadioMeasurements.labels(context: android.content.Context): List<String> {
    val numbers = NumberFormat.getNumberInstance(context.resources.configuration.locales[0]).apply {
        isGroupingUsed = false
        maximumFractionDigits = 15
    }
    return listOfNotNull(
        station?.let { context.getString(R.string.radio_station_value, it) },
        rssi?.let { context.getString(R.string.raw_rssi_value, it) },
        snrDb?.let { context.getString(R.string.radio_snr_value, numbers.format(it)) },
        frequencyMhz?.let { context.getString(R.string.radio_frequency_value, numbers.format(it)) },
    )
}

internal const val RADIO_STATION_LIMIT = 60

internal fun radioStationName(raw: String): String? = raw.trim().takeIf { name ->
    name.isNotEmpty() && name.length <= RADIO_STATION_LIMIT && name.none(Char::isISOControl)
}

internal fun usableFix(fix: GpsFix, tapMs: Long, nowMs: Long): Boolean = fix.latitude in -90.0..90.0 && fix.longitude in -180.0..180.0 &&
    fix.accuracyM > 0f && fix.accuracyM <= 30f &&
    fix.elapsedMs in (tapMs - 5_000)..minOf(nowMs, tapMs + 10_000)

internal suspend fun Flow<GpsFix>.firstUsableFix(tap: Long, now: () -> Long): GpsFix? = firstOrNull { usableFix(it, tap, now()) }

internal const val CHECK_CSV_HEADER = "survey_id,checked_at_utc,result,latitude,longitude,accuracy_m,gps_status,range_mode,rssi_dbm,rssi_raw"
internal const val EXTENDED_CHECK_CSV_HEADER = "$CHECK_CSV_HEADER,snr_db,frequency_mhz,station_name"

internal fun writeCsvRows(checks: Sequence<Check>, out: Appendable, extended: Boolean = false) {
    out.appendLine(if (extended) EXTENDED_CHECK_CSV_HEADER else CHECK_CSV_HEADER)
    checks.forEach { check ->
        val fix = check.fix
        check(extended || (check.snrDb == null && check.frequencyMhz == null && check.station == null))
        out.appendLine(
            listOf(
                check.surveyId, Instant.ofEpochMilli(check.checkedAtMs), check.result.name,
                fix?.latitude, fix?.longitude, fix?.accuracyM?.takeUnless { fix.pickedOnMap },
                when {
                    fix == null -> "no_fix"
                    fix.pickedOnMap -> "map_point"
                    else -> "fixed"
                },
                when (check.longRange) {
                    true -> "long"
                    false -> "short"
                    null -> null
                },
                check.rssiDbm, check.rawRssi,
            ).let { legacy ->
                if (extended) legacy + listOf(check.snrDb, check.frequencyMhz, check.station?.let(::csvStation)) else legacy
            }.joinToString(",") { it?.toString().orEmpty() },
        )
    }
}

private fun csvStation(station: String): String {
    val text = if (hasCsvFormulaPrefix(station.trimStart('\''))) "'$station" else station
    return "\"${text.replace("\"", "\"\"")}\""
}

internal fun hasCsvFormulaPrefix(value: String): Boolean = value.firstOrNull { !it.isWhitespace() && it.category != CharCategory.FORMAT }?.let { it in "=+-@＝＋－＠" } == true

internal fun Check.signalLabel(context: android.content.Context): String? = rawRssi?.let { context.getString(R.string.raw_rssi_value, it) }
    ?: rssiDbm?.let { context.getString(R.string.rssi_value, it) }

internal fun Check.measurementLabels(context: android.content.Context): List<String> {
    val numbers = NumberFormat.getNumberInstance(context.resources.configuration.locales[0]).apply {
        isGroupingUsed = false
        maximumFractionDigits = 15
    }
    return listOfNotNull(
        station?.let { context.getString(R.string.radio_station_value, it) },
        signalLabel(context),
        snrDb?.let { context.getString(R.string.radio_snr_value, numbers.format(it)) },
        frequencyMhz?.let { context.getString(R.string.radio_frequency_value, numbers.format(it)) },
    )
}

internal fun parseRssi(raw: String): Int? {
    val value = raw.trim().replace('−', '-')
    return value.toIntOrNull()
}

private val radioDecimal = Regex("[+-]?(?:[0-9]+(?:\\.[0-9]+)?|\\.[0-9]+)")

internal fun parseRadioDecimal(raw: String): Double? {
    val value = buildString {
        raw.trim().forEach { char ->
            append(
                when (char) {
                    '−' -> '-'
                    ',', '٫' -> '.'
                    else -> char.digitToIntOrNull()?.digitToChar() ?: char
                },
            )
        }
    }
    return value.takeIf(radioDecimal::matches)?.toDoubleOrNull()?.takeIf(Double::isFinite)
}
