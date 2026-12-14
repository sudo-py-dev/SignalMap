package dev.sudopy.signalmap

import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class CheckTest {
    private val base = GpsFix(32.1, 34.7, 8f, 10_000L)

    @Test
    fun projectNamesAreTrimmedAndBounded() {
        assertEquals("North ridge", projectName("  North ridge  "))
        assertEquals("מזרח", projectName("מזרח"))
        assertNull(projectName("   "))
        assertNull(projectName("North\nRidge"))
        assertNull(projectName("a".repeat(PROJECT_NAME_LIMIT + 1)))
    }

    @Test fun rejectsInvalidStaleOrInaccurateFixes() {
        assertTrue(usableFix(base, 10_000, 10_000))
        assertFalse(usableFix(base.copy(elapsedMs = 4_999), 10_000, 10_000))
        assertFalse(usableFix(base.copy(elapsedMs = 10_001), 10_000, 10_000))
        assertFalse(usableFix(base.copy(elapsedMs = 20_001), 10_000, 20_002))
        assertFalse(usableFix(base.copy(accuracyM = 31f), 10_000, 10_000))
        assertFalse(usableFix(base.copy(latitude = Double.NaN), 10_000, 10_000))
    }

    @Test fun captureKeepsWaitingAfterUnusableFixes() = runBlocking {
        val stale = base.copy(elapsedMs = 4_999)
        val inaccurate = base.copy(accuracyM = 31f)
        assertEquals(base, flowOf(stale, inaccurate, base).firstUsableFix(10_000) { 10_000 })
        assertNull(flowOf(stale, inaccurate).firstUsableFix(10_000) { 10_000 })
    }

    @Test fun plotFiltersUnpinnedAndKeepsSingleFixCentered() {
        val points = projectChecks(listOf(Check(1, 1, Result.GOOD, 0, base), Check(2, 1, Result.WEAK, 0, null)))
        assertEquals(1, points.size)
        assertEquals(0.5f, points.single().x, 0.001f)
        assertEquals(0.5f, points.single().y, 0.001f)
    }

    @Test fun plotUsesShortCrossingAcrossTheDateLine() {
        val points = projectChecks(
            listOf(
                Check(1, 1, Result.GOOD, 0, base.copy(longitude = 179.9)),
                Check(2, 1, Result.WEAK, 0, base.copy(longitude = -179.9)),
            ),
        )
        assertTrue(points[0].x < points[1].x)
    }

    @Test fun rawRssiAcceptsSignedIntegersAndLeavesBlankUnknown() {
        assertEquals(-105, parseRssi(" −105 "))
        assertEquals(0, parseRssi("0"))
        assertNull(parseRssi(""))
        assertEquals(225, parseRssi("٢٢٥"))
        assertEquals(-201, parseRssi("-201"))
        assertNull(parseRssi("2147483648"))
        assertNull(parseRssi("-10.5"))
        assertNull(parseRssi("unknown"))
    }

    @Test fun mapPointsAreValidatedAndExportedWithoutAccuracy() {
        assertNull(mapPoint(91.0, 0.0))
        assertNull(mapPoint(0.0, Double.NaN))
        val point = requireNotNull(mapPoint(32.1, 34.7))
        assertTrue(point.pickedOnMap)
        val csv = StringBuilder().also { writeCsvRows(sequenceOf(Check(1, 1, Result.GOOD, 0, point)), it) }
        assertTrue(csv.toString().contains("GOOD,32.1,34.7,,map_point,short,"))
    }

    @Test fun radioMeasurementsAcceptSignedLocalizedDecimals() {
        assertEquals(-7.25, parseRadioDecimal(" −٧٫٢٥ "))
        assertEquals(450.125, parseRadioDecimal("450,125"))
        assertNull(parseRadioDecimal("1,234.5"))
        assertNull(parseRadioDecimal("1e3"))
        assertNull(parseRadioDecimal("NaN"))
        assertNull(parseRadioDecimal(""))
    }

    @Test fun exportDoesNotConfuseRadioOutcomeWithGpsOutcome() {
        val csv = StringBuilder()
        writeCsvRows(sequenceOf(Check(7, 1, Result.NO_CONTACT, 0, base, -105, true), Check(8, 1, Result.GOOD, 0, null), Check(9, 1, Result.WEAK, 0, null, longRange = true)), csv)
        assertTrue(csv.toString().contains("NO_CONTACT,32.1,34.7,8.0,fixed,long,-105,"))
        val raw = StringBuilder()
        writeCsvRows(sequenceOf(Check(1, 1, Result.GOOD, 0, null, longRange = true, rawRssi = 172)), raw)
        assertTrue(raw.lines().first().endsWith("rssi_dbm,rssi_raw,snr_db,frequency_mhz,station_name"))
        assertTrue(raw.lines()[1].endsWith("long,,172,,,"))
        assertTrue(csv.toString().contains("GOOD,,,,no_fix,short,"))
        assertTrue(csv.toString().contains("WEAK,,,,no_fix,long,"))
    }

    @Test fun stationNamesAreBoundedAndExportedAsText() {
        assertEquals("Golan", radioStationName(" Golan "))
        assertNull(radioStationName("Golan\nNorth"))
        assertNull(radioStationName("a".repeat(RADIO_STATION_LIMIT + 1)))
        val radio = Check(1, 1, Result.GOOD, 0, null, longRange = true, rawRssi = 50)
        val csv = StringBuilder().also {
            writeCsvRows(sequenceOf(radio.copy(station = "Golan, \"North\""), radio.copy(station = "=Golan")), it)
        }.lines()
        assertTrue(csv[1].endsWith("\"Golan, \"\"North\"\"\""))
        assertTrue(csv[2].endsWith("\"'=Golan\""))
    }
}
