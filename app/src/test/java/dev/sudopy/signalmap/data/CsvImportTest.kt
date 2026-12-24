package dev.sudopy.signalmap.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.nio.charset.CharacterCodingException
import java.util.concurrent.CancellationException

class CsvImportTest {
    @Test fun roundTripsCurrentExportsWithBomCrLfAndNoFinalNewline() {
        val checks = listOf(
            Check(0, 1, Result.GOOD, 123, GpsFix(32.1, 34.7, 5f, 0), -105, true),
            Check(0, 1, Result.WEAK, 456, mapPoint(32.2, 34.8), longRange = true, rawRssi = 135),
            Check(0, 2, Result.NO_CONTACT, 789, null),
        )
        val export = StringBuilder().also { writeCsvRows(checks.asSequence(), it) }
        assertEquals(checks, readCheckCsv(("\uFEFF" + export.toString().trimEnd('\n').replace("\n", "\r\n")).reader()))
    }

    @Test fun readsLegacySevenAndNineColumnExports() {
        val seven = CHECK_CSV_HEADER.split(',').take(7).joinToString(",")
        val legacy = "$seven\r1,1970-01-01T00:00:00Z,GOOD,0.0,-180.0,5.0,fixed\r\r2,1970-01-01T00:00:01Z,WEAK,,,,no_fix"
        assertEquals(listOf(Result.GOOD, Result.WEAK), readCheckCsv(legacy.reader()).map(Check::result))
        val nine = CHECK_CSV_HEADER.substringBeforeLast(',')
        val row = "$nine\n1,1970-01-01T00:00:00Z,GOOD,32.1,34.7,5.0,fixed,long,-105"
        assertEquals(-105, readCheckCsv(row.reader()).single().rssiDbm)
    }

    @Test fun rejectsMalformedRowsAndInvalidRadioFields() {
        val row = "1,1970-01-01T00:00:00Z,GOOD,,,,no_fix,short,,"
        assertEquals(emptyList<Check>(), readCheckCsv("$CHECK_CSV_HEADER\r\n\r\n".reader()))
        for (invalid in listOf(row.replace("GOOD", "UNKNOWN"), row.replace("no_fix", "map_point"), row + "135", row + "\"unclosed", row + "a".repeat(1024))) {
            assertThrows(IllegalArgumentException::class.java) { readCheckCsv("$CHECK_CSV_HEADER\n$row\n$invalid".reader()) }
        }
        val extended = EXTENDED_CHECK_CSV_HEADER
        val radioRow = row.replace("short", "")
        assertThrows(IllegalArgumentException::class.java) { readCheckCsv("$extended\n$radioRow,NaN,,".reader()) }
        assertThrows(IllegalArgumentException::class.java) { readCheckCsv("$extended\n$radioRow,,-1,".reader()) }
        assertEquals(1, readCheckCsv("$extended\n$row,,,".reader()).size)
        assertThrows(IllegalArgumentException::class.java) { readCheckCsv("name,time,status\n".reader()) }
    }

    @Test fun extendedExportsRoundTripQuotedAndSpreadsheetPrefixedStations() {
        val rows = listOf("A, \"B\"", "=station", "'=station", "תחנה").mapIndexed { index, station ->
            Check(0, 1, Result.GOOD, index.toLong(), null, longRange = null, rawRssi = -105, snrDb = -2.5, frequencyMhz = 433.92, station = station)
        }
        val output = StringBuilder().also { writeCsvRows(rows.asSequence(), it, extended = true) }
        assertEquals(EXTENDED_CHECK_CSV_HEADER, output.lineSequence().first())
        assertEquals(rows, readCheckCsv(output.toString().reader()))
    }

    @Test fun rejectsBadUtf8AndHonorsCancellation() {
        val bad = CHECK_CSV_HEADER.encodeToByteArray() + byteArrayOf(10, 0xc3.toByte(), 0x28)
        assertThrows(CharacterCodingException::class.java) {
            java.io.InputStreamReader(bad.inputStream(), Charsets.UTF_8.newDecoder()).use { readCheckCsv(it) }
        }
        var calls = 0
        assertThrows(CancellationException::class.java) {
            readCheckCsv("$CHECK_CSV_HEADER\n1,1970-01-01T00:00:00Z,GOOD,,,,no_fix,short,,".reader()) {
                if (++calls == 2) throw CancellationException()
            }
        }
    }
}
