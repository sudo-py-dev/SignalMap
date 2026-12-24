package dev.sudopy.signalmap.check

import dev.sudopy.signalmap.data.Check
import dev.sudopy.signalmap.data.RadioMeasurements
import dev.sudopy.signalmap.data.parseRadioDecimal
import dev.sudopy.signalmap.data.parseRssi
import dev.sudopy.signalmap.data.radioStationName

/** What was typed for the next check, kept exactly as typed until that check is saved. */
internal data class RadioDraft(
    val station: String = "",
    val rssi: String = "",
    val snr: String = "",
    val frequency: String = "",
) : java.io.Serializable {
    val isBlank: Boolean get() = listOf(station, rssi, snr, frequency).all(String::isBlank)
    val readings: RadioMeasurements get() = RadioMeasurements(
        parseRssi(rssi),
        parseRadioDecimal(snr),
        parseRadioDecimal(frequency)?.takeIf { it > 0 },
        radioStationName(station),
    )
    val stationWrong: Boolean get() = station.isNotBlank() && readings.station == null
    val rssiWrong: Boolean get() = rssi.isNotBlank() && readings.rssi == null
    val snrWrong: Boolean get() = snr.isNotBlank() && readings.snrDb == null
    val frequencyWrong: Boolean get() = frequency.isNotBlank() && readings.frequencyMhz == null
    val isWrong: Boolean get() = stationWrong || rssiWrong || snrWrong || frequencyWrong

    companion object {
        /** The details of a check that is taken back, so they need no second typing. */
        fun of(check: Check) = RadioDraft(
            check.station.orEmpty(),
            check.rawRssi?.toString().orEmpty(),
            check.snrDb?.toString().orEmpty(),
            check.frequencyMhz?.toString().orEmpty(),
        )
    }
}
