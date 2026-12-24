package dev.sudopy.signalmap.offline

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

class OfflineMapResumeTest {
    @get:Rule val temporary = TemporaryFolder()
    private val bytes = "PMTiles".encodeToByteArray() + byteArrayOf(3) + ByteArray(1016) { (it % 253).toByte() }
    private val tag = "\"asset-v1\""
    private val pack = OfflineMapPack("israel-coast", bytes.size.toLong(), MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) })

    @Test fun cleanResponseVerifiesSplitHeaderAndDigestBeforePublishing() {
        val progress = mutableListOf<Int>()
        val file = resumeMapPack(temporary.root, pack, progress = { progress += it }) { offset, validator ->
            assertEquals(0L, offset)
            assertNull(validator)
            response(200, bytes, maximumRead = 3)
        }
        assertArrayEquals(bytes, file.readBytes())
        assertEquals(100, progress.last())
        assertFalse(temporary.root.walk().any { it.extension in setOf("part", "etag") })
    }

    @Test fun cleanResponseRejectsInvalidHeaderEvenWhenDigestMatches() {
        val invalid = bytes.copyOf().apply { this[7] = 2 }
        val wrongVersion = pack.copy(sha256 = MessageDigest.getInstance("SHA-256").digest(invalid).joinToString("") { "%02x".format(it) })
        val result = runCatching { resumeMapPack(temporary.root, wrongVersion) { _, _ -> response(200, invalid) } }
        assertTrue(result.isFailure)
        assertFalse(temporary.root.resolve("israel-coast.pmtiles").exists())
        assertFalse(temporary.root.walk().any { it.extension in setOf("part", "etag") })
    }

    @Test fun continuesWithOnlyMissingBytesAndReportsResumeProgress() {
        interrupted()
        val progress = mutableListOf<Int>()
        val file = resumeMapPack(temporary.root, pack, progress = { progress += it }) { offset, validator ->
            assertEquals(512L, offset)
            assertEquals(tag, validator)
            response(206, bytes.copyOfRange(512, bytes.size), range = "bytes 512-1023/1024")
        }
        assertArrayEquals(bytes, file.readBytes())
        assertEquals(listOf(50, 99, 100), progress)
        assertFalse(temporary.root.walk().any { it.extension in setOf("part", "etag") })
    }

    @Test fun ignoresStalePartialWhenServerReturnsWholeAsset() {
        interrupted()
        val file = resumeMapPack(temporary.root, pack) { offset, _ ->
            assertEquals(512L, offset)
            response(200, bytes, etag = "\"different\"")
        }
        assertArrayEquals(bytes, file.readBytes())
    }

    @Test fun mismatchedValidatorWrongRangeAndExpiredRangeNeverAppend() {
        val bad = listOf(
            response(206, bytes.copyOfRange(512, bytes.size), etag = "\"different\"", range = "bytes 512-1023/1024"),
            response(206, bytes.copyOfRange(512, bytes.size), range = "bytes 511-1022/1024"),
            response(416, byteArrayOf()),
        )
        for (result in bad) {
            interrupted()
            val requests = mutableListOf<Long>()
            val file = resumeMapPack(temporary.root, pack) { offset, _ ->
                requests += offset
                if (offset > 0) result else response(200, bytes)
            }
            assertEquals(listOf(512L, 0L), requests)
            assertArrayEquals(bytes, file.readBytes())
            assertTrue(file.delete())
        }
    }

    @Test fun correctlyRangedCorruptionDoesNotReplaceInstalledBytes() {
        interrupted()
        val existing = temporary.root.resolve("israel-coast.pmtiles").apply { writeBytes(bytes) }
        val result = runCatching {
            resumeMapPack(temporary.root, pack) { offset, _ ->
                if (offset > 0) response(206, ByteArray(512), range = "bytes 512-1023/1024") else response(200, ByteArray(1024))
            }
        }
        assertTrue(result.isFailure)
        assertArrayEquals(bytes, existing.readBytes())
        assertFalse(temporary.root.walk().any { it.extension == "part" })
    }

    @Test fun changedCatalogDoesNotResumeOldDigest() {
        interrupted()
        val revisedBytes = bytes.copyOf().apply { this[lastIndex] = 99 }
        val revised = pack.copy(sha256 = MessageDigest.getInstance("SHA-256").digest(revisedBytes).joinToString("") { "%02x".format(it) })
        val file = resumeMapPack(temporary.root, revised) { offset, validator ->
            assertEquals(0L, offset)
            assertNull(validator)
            response(200, revisedBytes)
        }
        assertArrayEquals(revisedBytes, file.readBytes())
        assertFalse(temporary.root.walk().any { it.extension in setOf("part", "etag") })
    }

    private fun interrupted() {
        val result = runCatching { resumeMapPack(temporary.root, pack) { _, _ -> response(200, bytes.copyOf(512), declared = 1024) } }
        assertTrue(result.isFailure)
        assertFalse(temporary.root.resolve("israel-coast.pmtiles").exists())
    }

    private fun response(code: Int, body: ByteArray, range: String? = null, etag: String = tag, declared: Long = body.size.toLong(), maximumRead: Int = Int.MAX_VALUE) = object : HttpURLConnection(URI.create("https://example.invalid/").toURL()) {
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun getResponseCode() = code
        override fun getInputStream(): java.io.InputStream {
            if (code == 416) throw IOException("Range invalid")
            return object : java.io.ByteArrayInputStream(body) {
                override fun read(buffer: ByteArray, offset: Int, length: Int): Int = super.read(buffer, offset, minOf(length, maximumRead))
            }
        }
        override fun getContentLengthLong() = declared
        override fun getHeaderField(name: String?) = when (name) {
            "ETag" -> etag
            "Content-Range" -> range
            else -> null
        }
    }
}
