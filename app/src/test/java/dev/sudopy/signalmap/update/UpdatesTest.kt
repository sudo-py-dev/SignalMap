package dev.sudopy.signalmap.update

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

private const val LINK = "https://github.com/sudo-py-dev/SignalMap/releases/download/v0.3.1/SignalMap-v0.3.1.apk"

@RunWith(AndroidJUnit4::class)
class UpdatesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var clock = 1_800_000_000_000L
    private var asked = 0
    private var answer: () -> AppUpdate? = { AppUpdate("0.3.1", LINK) }

    private fun updates(installed: String = "0.3.0", supported: Boolean = true) = Updates(context, installed, supported, { clock }) {
        asked++
        answer()
    }

    private fun release(tag: String, vararg links: String) = """{"tag_name":"$tag","assets":[${links.joinToString { """{"browser_download_url":"$it"}""" }}]}"""

    @Test fun versionsAreComparedByNumber() {
        assertTrue(isNewer("0.3.10", "0.3.9"))
        assertTrue(isNewer("1.0", "0.9.9"))
        assertTrue(isNewer("0.3.0", "0.3.0-beta.1"))
        assertFalse(isNewer("0.3.0", "0.3.0"))
        assertFalse(isNewer("0.3.0", "0.3.0-test"))
        assertFalse(isNewer("0.2.3", "0.3.0"))
    }

    @Test fun onlyAnApkFromThisAppsReleasesIsOffered() {
        assertEquals(AppUpdate("0.3.1", LINK), readRelease(release("v0.3.1", "https://github.com/sudo-py-dev/SignalMap/releases/download/v0.3.1/SHA256SUMS.txt", LINK)))
        assertNull(readRelease(release("v0.3.1", "https://example.com/SignalMap-v0.3.1.apk")))
        assertNull(readRelease(release("map-data-israel-north-20261212", LINK)))
        assertNull(readRelease(release("v0.3.1")))
    }

    @Test fun gitHubIsAskedAtMostOnceADay() = runBlocking {
        updates().checkDaily()
        clock += 23 * 60 * 60 * 1000L
        updates().checkDaily()
        assertEquals(1, asked)
        clock += 2 * 60 * 60 * 1000L
        updates().checkDaily()
        assertEquals(2, asked)
    }

    @Test fun aFoundVersionIsRememberedUntilItIsInstalled() = runBlocking {
        updates().checkDaily()
        assertEquals("0.3.1", updates().offer?.version)
        assertNull(updates(installed = "0.3.1").newer)
    }

    @Test fun laterHidesOnlyThatVersion() = runBlocking {
        val updates = updates()
        updates.check()
        updates.later()
        assertNull(updates.offer)
        assertNull(updates().offer)
        assertEquals("0.3.1", updates().newer?.version)
        answer = { AppUpdate("0.3.2", LINK) }
        updates.check()
        assertEquals("0.3.2", updates.offer?.version)
    }

    @Test fun noInternetStaysQuietOnOpeningAndIsTriedAgain() = runBlocking {
        answer = { throw IOException("offline") }
        val updates = updates()
        updates.checkDaily()
        assertNull(updates.answer)
        updates.check()
        assertEquals(UpdateAnswer.NONE, updates.answer)
        answer = { null }
        updates.checkDaily()
        assertEquals(3, asked)
        updates.check()
        assertEquals(UpdateAnswer.NEWEST, updates.answer)
    }

    @Test fun turnedOffOrFromGooglePlayNothingIsAskedOrOffered() = runBlocking {
        val updates = updates()
        updates.check()
        updates.tellMe(false)
        assertNull(updates.offer)
        clock += 48 * 60 * 60 * 1000L
        updates().checkDaily()
        assertEquals(1, asked)
        updates.tellMe(true)
        updates(supported = false).checkDaily()
        assertEquals(1, asked)
        assertNull(updates(supported = false).offer)
    }
}
