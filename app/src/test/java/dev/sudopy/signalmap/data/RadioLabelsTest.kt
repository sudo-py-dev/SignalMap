package dev.sudopy.signalmap.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RadioLabelsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val typed = RadioMeasurements(rssi = -115, snrDb = -4.25, frequencyMhz = 1446.00625, station = "North, 2")
    private val saved = Check(1, 1, Result.GOOD, 0, null, longRange = true, rawRssi = -115, snrDb = -4.25, frequencyMhz = 1446.00625, station = "North, 2")

    @Test fun typedDetailsReadTheSameAsTheSavedCheck() {
        val words = listOf("Station: North, 2", "RSSI: -115", "SNR -4.25 dB", "1446.00625 MHz")
        assertEquals(words, typed.labels(context))
        assertEquals(words, saved.measurementLabels(context))
    }

    @Test
    @Config(qualifiers = "iw")
    fun hebrewReadsTheSameInBothPlaces() {
        assertEquals(4, typed.labels(context).size)
        assertEquals(typed.labels(context), saved.measurementLabels(context))
    }

    @Test
    @Config(qualifiers = "ar-rEG")
    fun arabicUsesItsOwnDigitsInBothPlaces() {
        assertEquals("١٤٤٦٫٠٠٦٢٥", Regex("[٠-٩٫]+").find(typed.labels(context).last())?.value)
        assertEquals(typed.labels(context), saved.measurementLabels(context))
    }

    @Test fun onlyAnOldSavedCheckShowsDbm() {
        val old = Check(1, 1, Result.GOOD, 0, null, rssiDbm = -105, longRange = true, snrDb = 7.0)
        assertEquals(listOf("RSSI: -105 dBm", "SNR 7 dB"), old.measurementLabels(context))
    }

    @Test fun emptyDetailsShowNothing() {
        assertEquals(emptyList<String>(), RadioMeasurements(null, null, null, null).labels(context))
        assertEquals(emptyList<String>(), Check(1, 1, Result.GOOD, 0, null).measurementLabels(context))
    }
}
