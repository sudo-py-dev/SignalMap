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

    @Test fun rssiAcceptsSignedDbmAndLeavesBlankUnknown() {
        assertEquals(-105, parseRssi(" −105 "))
        assertEquals(0, parseRssi("0"))
        assertNull(parseRssi(""))
        assertNull(parseRssi("-201"))
        assertNull(parseRssi("-10.5"))
        assertNull(parseRssi("unknown"))
    }

    @Test fun exportDoesNotConfuseRadioOutcomeWithGpsOutcome() {
        val csv = StringBuilder()
        writeCsv(listOf(Check(7, 1, Result.NO_CONTACT, 0, base, -105, true), Check(8, 1, Result.GOOD, 0, null), Check(9, 1, Result.WEAK, 0, null, longRange = true)), csv)
        assertTrue(csv.toString().contains("NO_CONTACT,32.1,34.7,8.0,fixed,long,-105"))
        assertTrue(csv.toString().contains("GOOD,,,,no_fix,short,"))
        assertTrue(csv.toString().contains("WEAK,,,,no_fix,long,"))
    }
}
