package dev.sudopy.signalmap

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import java.time.Instant

enum class Result(val label: Int) { GOOD(R.string.good), WEAK(R.string.weak), NO_CONTACT(R.string.no_contact) }

data class GpsFix(val latitude: Double, val longitude: Double, val accuracyM: Float, val elapsedMs: Long)

data class Check(val id: Long, val surveyId: Long, val result: Result, val checkedAtMs: Long, val fix: GpsFix?, val rssiDbm: Int? = null, val longRange: Boolean = false)

internal fun usableFix(fix: GpsFix, tapMs: Long, nowMs: Long): Boolean = fix.latitude in -90.0..90.0 && fix.longitude in -180.0..180.0 &&
    fix.accuracyM > 0f && fix.accuracyM <= 30f &&
    fix.elapsedMs in (tapMs - 5_000)..minOf(nowMs, tapMs + 10_000)

internal suspend fun Flow<GpsFix>.firstUsableFix(tap: Long, now: () -> Long): GpsFix? = firstOrNull { usableFix(it, tap, now()) }

internal fun writeCsvRows(checks: Sequence<Check>, out: Appendable) {
    out.appendLine("survey_id,checked_at_utc,result,latitude,longitude,accuracy_m,gps_status,range_mode,rssi_dbm")
    checks.forEach { check ->
        val fix = check.fix
        out.appendLine(
            listOf(
                check.surveyId, Instant.ofEpochMilli(check.checkedAtMs), check.result.name,
                fix?.latitude, fix?.longitude, fix?.accuracyM, if (fix == null) "no_fix" else "fixed", if (check.longRange) "long" else "short", check.rssiDbm,
            )
                .joinToString(",") { it?.toString().orEmpty() },
        )
    }
}

internal fun parseRssi(raw: String): Int? {
    val value = raw.trim().replace('−', '-')
    return value.toIntOrNull()?.takeIf { it in -200..0 }
}
