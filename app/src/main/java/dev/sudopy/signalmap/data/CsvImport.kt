package dev.sudopy.signalmap.data

import java.io.Reader
import java.time.Instant

private const val MAX_CSV_RECORD_LENGTH = 1024
private const val MAX_CSV_CHARACTERS = 16 * 1024 * 1024
private const val MAX_CSV_CHECKS = 100_000

internal fun readCheckCsv(input: Reader, checkActive: () -> Unit = {}): List<Check> {
    val reader = java.io.PushbackReader(input.buffered())
    var characters = 0

    // SignalMap exports one record per line. Station names cannot contain line breaks.
    fun record(): String? {
        checkActive()
        val line = StringBuilder()
        while (true) {
            val value = reader.read()
            if (value == -1) return line.toString().takeIf(String::isNotEmpty)
            require(++characters <= MAX_CSV_CHARACTERS)
            if (value == '\n'.code) return line.toString()
            if (value == '\r'.code) {
                val next = reader.read()
                if (next == '\n'.code) {
                    require(++characters <= MAX_CSV_CHARACTERS)
                } else if (next != -1) {
                    reader.unread(next)
                }
                return line.toString()
            }
            require(line.length < MAX_CSV_RECORD_LENGTH)
            line.append(value.toChar())
        }
    }

    val columns = splitCsvRecord(requireNotNull(record()).removePrefix("\uFEFF"))
    val knownColumns = EXTENDED_CHECK_CSV_HEADER.split(',')
    require(columns.size in setOf(7, 9, 10, 12, 13) && columns == knownColumns.take(columns.size))
    return buildList {
        while (true) {
            val line = record() ?: break
            if (line.isEmpty()) continue
            require(size < MAX_CSV_CHECKS)
            val fields = splitCsvRecord(line)
            require(fields.size == columns.size)
            add(csvCheck(fields))
        }
    }
}

private fun splitCsvRecord(line: String): List<String> = buildList {
    var index = 0
    while (true) {
        if (line.getOrNull(index) == '"') {
            index++
            add(
                buildString {
                    while (true) {
                        require(index < line.length)
                        val character = line[index++]
                        if (character == '"') {
                            if (line.getOrNull(index) != '"') break
                            index++
                        }
                        append(character)
                    }
                },
            )
        } else {
            val end = line.indexOf(',', index).takeIf { it >= 0 } ?: line.length
            add(line.substring(index, end).also { require('"' !in it) })
            index = end
        }
        if (index == line.length) break
        require(line[index++] == ',')
    }
}

private fun csvCheck(fields: List<String>): Check {
    // SQLite round-trips negative zero as zero. Normalize before comparing imported checks.
    val latitude = fields[3].takeIf(String::isNotEmpty)?.let { it.toDouble() + 0.0 }
    val longitude = fields[4].takeIf(String::isNotEmpty)?.let { it.toDouble() + 0.0 }
    val accuracy = fields[5].takeIf(String::isNotEmpty)?.let { it.toFloat() + 0f }
    val source = fields[6]
    val fix = when (source) {
        "fixed", "map_point" -> {
            val lat = requireNotNull(latitude)
            val lon = requireNotNull(longitude)
            require(lat in -90.0..90.0 && lon in -180.0..180.0)
            if (source == "map_point") {
                require(accuracy == null)
                GpsFix(lat, lon, 0f, 0, pickedOnMap = true)
            } else {
                require(accuracy != null && accuracy.isFinite() && accuracy >= 0f)
                GpsFix(lat, lon, accuracy, 0)
            }
        }

        "no_fix" -> {
            require(latitude == null && longitude == null && accuracy == null)
            null
        }

        else -> throw IllegalArgumentException("Unknown location source")
    }
    val longRange = when (fields.getOrNull(7)) {
        "long" -> true
        "short" -> false
        null, "" -> if (fields.size > 10) null else !fields.getOrNull(9).isNullOrEmpty()
        else -> throw IllegalArgumentException("Unknown range mode")
    }
    val station = fields.getOrNull(12)?.takeIf(String::isNotEmpty)?.let { value ->
        val unescaped = if (value.startsWith('\'') && hasCsvFormulaPrefix(value.trimStart('\''))) value.drop(1) else value
        requireNotNull(radioStationName(unescaped)).also { require(it == unescaped) }
    }
    return Check(
        id = 0,
        surveyId = fields[0].toLong(),
        result = Result.valueOf(fields[2]),
        checkedAtMs = Instant.parse(fields[1]).toEpochMilli(),
        fix = fix,
        rssiDbm = fields.getOrNull(8)?.takeIf(String::isNotEmpty)?.toInt(),
        longRange = longRange,
        rawRssi = fields.getOrNull(9)?.takeIf(String::isNotEmpty)?.toInt(),
        snrDb = fields.getOrNull(10)?.takeIf(String::isNotEmpty)?.let { it.toDouble() + 0.0 },
        frequencyMhz = fields.getOrNull(11)?.takeIf(String::isNotEmpty)?.toDouble(),
        station = station,
    )
}
