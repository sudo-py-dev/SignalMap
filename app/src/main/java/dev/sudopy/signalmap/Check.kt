package dev.sudopy.signalmap

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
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
    val longRange: Boolean = false,
    val rawRssi: Int? = null,
) {
    init {
        require(rawRssi == null || (longRange && rssiDbm == null))
    }
}

internal fun usableFix(fix: GpsFix, tapMs: Long, nowMs: Long): Boolean = fix.latitude in -90.0..90.0 && fix.longitude in -180.0..180.0 &&
    fix.accuracyM > 0f && fix.accuracyM <= 30f &&
    fix.elapsedMs in (tapMs - 5_000)..minOf(nowMs, tapMs + 10_000)

internal suspend fun Flow<GpsFix>.firstUsableFix(tap: Long, now: () -> Long): GpsFix? = firstOrNull { usableFix(it, tap, now()) }

internal const val CHECK_CSV_HEADER = "survey_id,checked_at_utc,result,latitude,longitude,accuracy_m,gps_status,range_mode,rssi_dbm,rssi_raw"

internal fun writeCsvRows(checks: Sequence<Check>, out: Appendable) {
    out.appendLine(CHECK_CSV_HEADER)
    checks.forEach { check ->
        val fix = check.fix
        out.appendLine(
            listOf(
                check.surveyId, Instant.ofEpochMilli(check.checkedAtMs), check.result.name,
                fix?.latitude, fix?.longitude, fix?.accuracyM?.takeUnless { fix.pickedOnMap },
                when {
                    fix == null -> "no_fix"
                    fix.pickedOnMap -> "map_point"
                    else -> "fixed"
                },
                if (check.longRange) "long" else "short", check.rssiDbm, check.rawRssi,
            )
                .joinToString(",") { it?.toString().orEmpty() },
        )
    }
}

internal fun Check.signalLabel(context: android.content.Context): String? = rawRssi?.let { context.getString(R.string.raw_rssi_value, it) }
    ?: rssiDbm?.let { context.getString(R.string.rssi_value, it) }

internal fun parseRssi(raw: String): Int? {
    val value = raw.trim().replace('−', '-')
    return value.toIntOrNull()
}
