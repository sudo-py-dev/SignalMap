package dev.sudopy.signalmap

import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** Pin the bytes in a reviewed catalog before making a pack available for download. */
internal data class OfflineMapPack(val id: String, val sizeBytes: Long, val sha256: String) {
    init {
        require(id.matches(Regex("[a-z0-9][a-z0-9-]{0,63}")))
        require(sizeBytes in 127L..MAX_PACK_BYTES)
        require(sha256.matches(Regex("[a-f0-9]{64}")))
    }

    companion object {
        const val MAX_PACK_BYTES = 512L * 1024L * 1024L
    }
}

/** Store no partial file as a usable map. Downloads and imported files share this verifier. */
internal fun installOfflineMapPack(
    directory: File,
    pack: OfflineMapPack,
    source: InputStream,
    checkActive: () -> Unit = {},
    progress: (Int) -> Unit = {},
): File {
    check(directory.isDirectory || directory.mkdirs()) { "Cannot open local map storage" }
    val pending = File.createTempFile("map-pack-", ".partial", directory)
    try {
        val digest = MessageDigest.getInstance("SHA-256")
        source.use { input ->
            pending.outputStream().use { output ->
                val header = ByteArray(8)
                DataInputStream(input).readFully(header)
                check(isPmTilesV3(header)) { "Invalid PMTiles header" }
                output.write(header)
                digest.update(header)
                val buffer = ByteArray(64 * 1024)
                var bytes = header.size.toLong()
                var reported = 0
                while (true) {
                    checkActive()
                    val read = input.read(buffer)
                    if (read == -1) break
                    bytes += read
                    check(bytes <= pack.sizeBytes) { "Map pack exceeds catalog size" }
                    output.write(buffer, 0, read)
                    digest.update(buffer, 0, read)
                    val percent = minOf(99, (bytes * 100 / pack.sizeBytes).toInt())
                    if (percent > reported) {
                        reported = percent
                        progress(percent)
                    }
                }
                check(bytes == pack.sizeBytes) { "Incomplete map pack" }
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        check(actual == pack.sha256) { "Map pack checksum does not match" }
        val target = publishOfflineMapPack(directory, pending, pack, checkActive)
        progress(100)
        return target
    } finally {
        pending.delete()
    }
}

internal fun hasValidOfflineMapBytes(file: File, pack: OfflineMapPack, checkActive: () -> Unit): Boolean {
    if (file.length() != pack.sizeBytes) return false
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val header = ByteArray(8)
        DataInputStream(input).readFully(header)
        if (!isPmTilesV3(header)) return false
        digest.update(header)
        val buffer = ByteArray(128 * 1024)
        while (true) {
            checkActive()
            val count = input.read(buffer)
            if (count == -1) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) } == pack.sha256
}

internal fun publishOfflineMapPack(directory: File, pending: File, pack: OfflineMapPack, checkActive: () -> Unit): File {
    val target = File(directory, "${pack.id}.pmtiles")
    checkActive()
    Files.move(pending.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    return target
}

internal fun isPmTilesV3(header: ByteArray): Boolean = header.copyOfRange(0, 7).contentEquals("PMTiles".encodeToByteArray()) && header[7] == 3.toByte()
