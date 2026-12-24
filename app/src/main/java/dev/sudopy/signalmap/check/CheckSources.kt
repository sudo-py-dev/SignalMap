package dev.sudopy.signalmap.check

import android.content.ContentResolver
import android.net.Uri
import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.GpsFix
import dev.sudopy.signalmap.data.RadioMeasurements
import dev.sudopy.signalmap.data.Result
import dev.sudopy.signalmap.data.readCheckCsv
import java.io.InputStreamReader

/** Reads the checks of a file the person picked. Text that is not real UTF-8 is refused, not guessed. */
internal fun ContentResolver.readChecks(file: Uri): List<Check> {
    require(file.scheme == ContentResolver.SCHEME_CONTENT)
    val stream = requireNotNull(openInputStream(file))
    return InputStreamReader(stream, Charsets.UTF_8.newDecoder()).use { readCheckCsv(it) }
}

internal fun RadioMeasurements.toCheck(survey: Long, result: Result, at: Long, fix: GpsFix?) = Check(
    id = 0,
    surveyId = survey,
    result = result,
    checkedAtMs = at,
    fix = fix,
    // Older exports know a range for each check. New readings other than RSSI have none.
    longRange = if (station != null || snrDb != null || frequencyMhz != null) null else rssi != null,
    rawRssi = rssi,
    snrDb = snrDb,
    frequencyMhz = frequencyMhz,
    station = station,
)
