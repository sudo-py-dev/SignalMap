package dev.sudopy.signalmap

import java.time.Instant

enum class Result(val label: Int) { GOOD(R.string.good), WEAK(R.string.weak), NO_CONTACT(R.string.no_contact) }

data class GpsFix(val latitude: Double, val longitude: Double, val accuracyM: Float, val elapsedMs: Long)

data class Check(val id: Long, val surveyId: Long, val result: Result, val checkedAtMs: Long, val fix: GpsFix?)

internal fun usableFix(fix: GpsFix, tapMs: Long, nowMs: Long): Boolean =
    fix.latitude in -90.0..90.0 && fix.longitude in -180.0..180.0 &&
        fix.accuracyM > 0f && fix.accuracyM <= 30f &&
        fix.elapsedMs in (tapMs - 5_000)..minOf(nowMs, tapMs + 10_000)

internal fun writeCsv(checks: List<Check>, out: Appendable) {
    out.appendLine("survey_id,checked_at_utc,result,latitude,longitude,accuracy_m,gps_status")
    checks.forEach { check ->
        val fix = check.fix
        out.appendLine(listOf(check.surveyId, Instant.ofEpochMilli(check.checkedAtMs), check.result.name,
            fix?.latitude, fix?.longitude, fix?.accuracyM, if (fix == null) "no_fix" else "fixed")
            .joinToString(",") { it?.toString().orEmpty() })
    }
}
