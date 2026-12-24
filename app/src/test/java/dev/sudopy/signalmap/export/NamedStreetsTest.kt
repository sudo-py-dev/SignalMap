package dev.sudopy.signalmap.export

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Reads the street file that is in the app. */
@RunWith(RobolectricTestRunner::class)
class NamedStreetsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val telAviv = weakAreaStreetWindow(StreetPoint(32.076486, 34.774582))
    private val sea = weakAreaStreetWindow(StreetPoint(32.08, 34.6))

    @Test fun englishName() = assertEquals("Dizengoff", nearest())

    @Config(qualifiers = "iw")
    @Test
    fun hebrewName() = assertEquals("דיזנגוף", nearest())

    @Config(qualifiers = "ar")
    @Test
    fun arabicName() = assertEquals("ديزنغوف", nearest())

    @Test fun noStreetInTheSea() = assertNull(loadNamedStreets(context, sea.tiles().toSet()).nearest(sea))

    private fun nearest() = loadNamedStreets(context, telAviv.tiles().toSet()).nearest(telAviv)
}
