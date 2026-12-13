package dev.sudopy.signalmap

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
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

    private fun ByteArray.pack(): OfflineMapPack = OfflineMapPack(
        "israel-north",
        size.toLong(),
        MessageDigest.getInstance("SHA-256").digest(this).joinToString("") { "%02x".format(it) },
    )
}
