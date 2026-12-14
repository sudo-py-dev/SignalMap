package dev.sudopy.signalmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CsvImportTest {
    @Test fun readsCurrentExportsWithBomCrLfAndQuotedStations() {
        val checks = listOf(
            Check(0, 1, Result.GOOD, 123, GpsFix(32.1, 34.7, 5f, 0), -105, true),
            Check(
                0, 1, Result.WEAK, 456, mapPoint(32.2, 34.8),
                longRange = null, rawRssi = 135, snrDb = -5.0, frequencyMhz = 450.125, station = "الجليل, \"צפון\"",
            ),
            Check(0, 2, Result.NO_CONTACT, 789, null, longRange = null, station = "=Golan"),
            Check(0, 2, Result.MEDIUM, 800, null, longRange = null, station = "'=Golan"),
        )
        val export = StringBuilder().also { writeCsvRows(checks.asSequence(), it) }
        val csv = "\uFEFF" + export.toString().trimEnd('\n').replace("\n", "\r\n")
        assertEquals(checks, readCheckCsv(csv.reader()))
    }

    @Test fun readsOlderExportsWithoutOptionalMeasurementColumns() {
        val header = CHECK_CSV_HEADER.split(',').take(9).joinToString(",")
        val csv = "$header\n1,1970-01-01T00:00:00Z,GOOD,32.1,34.7,5.0,fixed,long,-105"
        assertEquals(
            listOf(Check(0, 1, Result.GOOD, 0, GpsFix(32.1, 34.7, 5f, 0), -105, true)),
            readCheckCsv(csv.reader()),
        )
    }

    @Test fun rejectsInvalidRecordsEvenAfterValidOnes() {
        val valid = "1,1970-01-01T00:00:00Z,GOOD,,,,no_fix,short,,,,,"
        val badRecords = listOf(
            valid.replace("GOOD", "UNKNOWN"),
            valid.replace(",,,no_fix", "91.0,34.7,,map_point"),
            valid.replace(",,,no_fix", "NaN,34.7,,map_point"),
            valid.replace("short,,,,,", "short,,135,,,"),
            valid + "\"unclosed",
            valid + "a".repeat(1024),
        )
        badRecords.forEach { record ->
            assertThrows(record.take(100), IllegalArgumentException::class.java) {
                readCheckCsv("$CHECK_CSV_HEADER\n$valid\n$record".reader())
            }
        }
        assertThrows(IllegalArgumentException::class.java) { readCheckCsv("name,time,status\n".reader()) }
    }
}
