package dev.sudopy.signalmap

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.URI
import java.security.MessageDigest

class OfflineMapPacksTest {
    @get:Rule val temporary = TemporaryFolder()
    private val fixture = "PMTiles".encodeToByteArray() + byteArrayOf(3) + ByteArray(119)

    @Test fun verifiedPackReplacesExistingBytesOnlyAfterCheck() {
        val pack = fixture.pack()
        val file = installOfflineMapPack(temporary.root, pack, fixture.inputStream())
        assertArrayEquals(fixture, file.readBytes())
        val corrupt = fixture.copyOf().apply { this[lastIndex] = 1 }
        assertTrue(runCatching { installOfflineMapPack(temporary.root, pack, corrupt.inputStream()) }.isFailure)
        assertArrayEquals(fixture, file.readBytes())
        assertFalse(temporary.root.listFiles().orEmpty().any { it.name.endsWith(".partial") })
    }

    @Test fun rejectsOversizedTruncatedOrWrongType() {
        val pack = fixture.pack()
        for (invalid in listOf(fixture + byteArrayOf(1), fixture.copyOf(70), ByteArray(fixture.size))) {
            assertTrue(runCatching { installOfflineMapPack(temporary.root, pack, invalid.inputStream()) }.isFailure)
        }
        assertFalse(File(temporary.root, "israel-north.pmtiles").exists())
    }

    @Test fun catalogHasOnlyVerifiedNorthernIsraelDownload() {
        val entry = PublishedMapPacks.single()
        assertEquals(NorthernIsraelPack, entry.pack)
        assertEquals(35_848_758L, entry.pack.sizeBytes)
        assertEquals("29b5f30b58bd033297640add858a1ddffa29487e3a5a18ea88179182d55600e9", entry.pack.sha256)
        assertEquals(
            "/sudo-py-dev/SignalMap/releases/download/map-data-israel-north-20261212/israel-north-20261212.pmtiles",
            entry.publicUrl.path,
        )
    }

    @Test fun rejectsUnofficialDownloadUrls() {
        val official = PublishedMapPacks.single().publicUrl.toString()
        for (url in listOf("$official?lat=32", official.replace("https:", "http:"), official.replace("github.com", "example.com"))) {
            assertTrue(runCatching { MapPackDownload(NorthernIsraelPack, URI.create(url)) }.isFailure)
        }
    }

    private fun ByteArray.pack(): OfflineMapPack = OfflineMapPack(
        "israel-north",
        size.toLong(),
        MessageDigest.getInstance("SHA-256").digest(this).joinToString("") { "%02x".format(it) },
    )
}
