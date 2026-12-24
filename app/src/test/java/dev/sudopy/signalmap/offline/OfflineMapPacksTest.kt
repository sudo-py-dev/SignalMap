package dev.sudopy.signalmap.offline

import dev.sudopy.signalmap.data.GpsFix
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

class OfflineMapPacksTest {
    @get:Rule val temporary = TemporaryFolder()
    private val fixture = "PMTiles".encodeToByteArray() + byteArrayOf(3) + ByteArray(119)

    @Test fun verifiedPackReplacesExistingBytesOnlyAfterCheck() {
        val pack = fixture.pack()
        val progress = mutableListOf<Int>()
        val file = install(pack, fixture) { progress.add(it) }
        assertEquals(listOf(0, 99, 100), progress)
        assertArrayEquals(fixture, file.readBytes())
        val corrupt = fixture.copyOf().apply { this[lastIndex] = 1 }
        progress.clear()
        assertTrue(runCatching { install(pack, corrupt) { progress.add(it) } }.isFailure)
        assertFalse(100 in progress)
        assertArrayEquals(fixture, file.readBytes())
        assertFalse(temporary.root.walk().any { it.extension in setOf("part", "etag") })
    }

    @Test fun interruptedWriteDoesNotReplaceExistingPack() {
        val pack = fixture.pack()
        val original = install(pack, fixture)
        var checks = 0
        val outcome = runCatching {
            install(pack, fixture, checkActive = {
                if (++checks == 3) throw java.util.concurrent.CancellationException()
            })
        }
        assertTrue(outcome.exceptionOrNull() is java.util.concurrent.CancellationException)
        assertArrayEquals(fixture, original.readBytes())
        assertEquals(listOf("israel-north.pmtiles"), temporary.root.listFiles().orEmpty().filter { it.isFile }.map { it.name })
    }

    @Test fun rejectsOversizedTruncatedOrWrongType() {
        val pack = fixture.pack()
        for (invalid in listOf(fixture + byteArrayOf(1), fixture.copyOf(70), ByteArray(fixture.size))) {
            assertTrue(runCatching { install(pack, invalid) }.isFailure)
        }
        assertFalse(File(temporary.root, "israel-north.pmtiles").exists())
    }

    @Test fun catalogKeepsTheVerifiedNorthernIsraelDownload() {
        val entry = PublishedMapRegions.single { it.id == "israel-north" }.download
        assertEquals(35_848_758L, entry.pack.sizeBytes)
        assertEquals("29b5f30b58bd033297640add858a1ddffa29487e3a5a18ea88179182d55600e9", entry.pack.sha256)
        assertEquals(
            "/sudo-py-dev/SignalMap/releases/download/map-data-israel-north-20261212/israel-north-20261212.pmtiles",
            entry.publicUrl.path,
        )
    }

    @Test fun rejectsUnofficialDownloadUrls() {
        val official = PublishedMapRegions.single { it.id == "israel-north" }.download.publicUrl.toString()
        for (url in listOf("$official?lat=32", official.replace("https:", "http:"), official.replace("github.com", "example.com"))) {
            assertTrue(runCatching { MapPackDownload(PublishedMapRegions.first().download.pack, URI.create(url)) }.isFailure)
        }
    }

    @Test fun catalogCoversReferenceLocationsAndHasUsableCenters() {
        assertEquals(6, PublishedMapRegions.map { it.id }.distinct().size)
        assertTrue(PublishedMapRegions.all { it.bounds.includes(it.centerLatitude, it.centerLongitude) })
        val points = listOf(32.79 to 35.0, 32.08 to 34.78, 32.61 to 35.29, 31.77 to 35.21, 31.25 to 34.79, 30.61 to 34.80, 29.56 to 34.95)
        assertTrue(points.all { (lat, lon) -> PublishedMapRegions.any { it.bounds.includes(lat, lon) } })
    }

    @Test fun restoreUsesInstalledSelectionOrMostRecentlyInstalledPack() {
        val north = PublishedMapRegions.single { it.id == "israel-north" }
        val coast = PublishedMapRegions.single { it.id == "israel-coast" }
        val directory = temporary.root
        File(directory, "${north.id}.partial").writeBytes(fixture)
        assertNull(restoreOfflineRegion(directory, north.id))
        val coastFile = File(directory, "${coast.id}.pmtiles")
        RandomAccessFile(coastFile, "rw").use { it.setLength(coast.download.pack.sizeBytes) }
        assertEquals(coastFile, restoreOfflineRegion(directory, north.id))
        val northFile = File(directory, "${north.id}.pmtiles")
        RandomAccessFile(northFile, "rw").use { it.setLength(north.download.pack.sizeBytes) }
        assertTrue(northFile.setLastModified(1_000L))
        assertTrue(coastFile.setLastModified(2_000L))
        assertEquals(coastFile, restoreOfflineRegion(directory, null))
        assertEquals(coastFile, restoreOfflineRegion(directory, "unknown-region"))
        assertEquals(northFile, restoreOfflineRegion(directory, north.id))
        assertEquals(coastFile, restoreOfflineRegion(directory, coast.id))
    }

    @Test fun regionSuggestionKeepsCoveringSelectionAndResolvesOverlap() {
        val now = 55_000L
        fun at(lat: Double, lon: Double) = GpsFix(lat, lon, 10f, now)
        val tiberias = at(32.79396, 35.53152)
        assertEquals("israel-north", suggestedOfflineRegion(tiberias, null, now)?.id)
        assertNull(suggestedOfflineRegion(tiberias, PublishedMapRegions.first(), now))
        assertEquals("israel-valleys", suggestedOfflineRegion(at(32.41, 35.3), null, now)?.id)
        assertNull(suggestedOfflineRegion(at(50.0, 11.0), null, now))
        assertNull(suggestedOfflineRegion(tiberias, null, now + 30_001))
        assertNull(suggestedOfflineRegion(null, null, now))
    }

    private fun install(pack: OfflineMapPack, body: ByteArray, checkActive: () -> Unit = {}, progress: (Int) -> Unit = {}): File = resumeMapPack(temporary.root, pack, checkActive, progress) { _, _ ->
        object : HttpURLConnection(URI.create("https://example.invalid/").toURL()) {
            override fun connect() = Unit
            override fun disconnect() = Unit
            override fun usingProxy() = false
            override fun getResponseCode() = HTTP_OK
            override fun getInputStream() = body.inputStream()
            override fun getContentLengthLong() = -1L
            override fun getHeaderField(name: String?): String? = null
        }
    }

    private fun ByteArray.pack(): OfflineMapPack = OfflineMapPack(
        "israel-north",
        size.toLong(),
        MessageDigest.getInstance("SHA-256").digest(this).joinToString("") { "%02x".format(it) },
    )
}
