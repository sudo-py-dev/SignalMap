package dev.sudopy.signalmap

import org.junit.Assert.*
import org.junit.Test

class CheckTest {
    private val base = GpsFix(32.1, 34.7, 8f, 10_000L)

    @Test fun rejectsInvalidStaleOrInaccurateFixes() {
        assertTrue(usableFix(base, 10_000, 10_000))
        assertFalse(usableFix(base.copy(elapsedMs = 4_999), 10_000, 10_000))
        assertFalse(usableFix(base.copy(elapsedMs = 10_001), 10_000, 10_000))
        assertFalse(usableFix(base.copy(elapsedMs = 20_001), 10_000, 20_002))
        assertFalse(usableFix(base.copy(accuracyM = 31f), 10_000, 10_000))
        assertFalse(usableFix(base.copy(latitude = Double.NaN), 10_000, 10_000))
    }

    @Test fun exportDoesNotConfuseRadioOutcomeWithGpsOutcome() {
        val csv = StringBuilder()
        writeCsv(listOf(Check(7, 1, Result.NO_CONTACT, 0, base), Check(8, 1, Result.GOOD, 0, null)), csv)
        assertTrue(csv.toString().contains("NO_CONTACT,32.1,34.7,8.0,fixed"))
        assertTrue(csv.toString().contains("GOOD,,,,no_fix"))
    }
}
